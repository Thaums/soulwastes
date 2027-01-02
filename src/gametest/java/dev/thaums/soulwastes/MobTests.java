package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.*;

public class MobTests {
    @GameTest public void ripperFeedsOnNaturalLostSoul(GameTestHelper h) {
        var at=Vec3.atBottomCenterOf(h.absolutePos(BlockPos.ZERO).above(242));
        var r=h.spawn(WastesMobs.RIPPER,1,1,1);
        r.snapTo(at);
        r.setNoAi(false);
        var soul=h.spawn(WastesMobs.SOUL,1,1,1);
        soul.snapTo(at.add(0,1,1));
        r.prey=soul;
        r.customServerAiStep(h.getLevel());
        h.assertTrue(soul.isRemoved() && r.hasAttached(WastesMobs.FEEDING),
                "A naturally spawned Lost Soul bypassed the feeding effect");
        r.discard();
        h.succeed();
    }

    @GameTest public void ripperAppearanceOnReload(GameTestHelper h) {
        var level = h.getLevel();
        var ripper = WastesMobs.RIPPER.create(level, EntitySpawnReason.NATURAL);
        h.assertTrue(!ripper.isGuard(), "Natural Ripper started as a guard");
        var old = new net.minecraft.nbt.CompoundTag();
        for (float t : new float[]{0f, 0.5f, 1f}) {
            old.putFloat("SpoulBlend", t);
            ripper.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), old));
            h.assertTrue(!ripper.isGuard(), "Old palette changed the Ripper's role");
        }
        var post = arena(h);
        for (boolean guard : new boolean[]{false, true}) {
            if (guard) ripper.guard(post, java.util.List.of(post));
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            ripper.saveWithoutId(out);
            var saved = out.buildResult();
            h.assertTrue(!saved.contains("SpoulBlend"), "Obsolete palette was saved");
            var loaded = WastesMobs.RIPPER.create(level, EntitySpawnReason.LOAD);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
            h.assertTrue(loaded.isGuard() == guard, "Ripper changed appearance on reload");
        }
        h.succeed();
    }

    @GameTest public void possessedRipperKeepsAppearance(GameTestHelper h) {
        var player = SpiritTests.player(h, 1.5);
        var ripper = h.spawn(WastesMobs.RIPPER, 3, 2, 1);
        Spirits.separate(player, false);
        for (boolean guard : new boolean[]{false, true}) {
            if (guard) ripper.guard(ripper.blockPosition(), java.util.List.of(ripper.blockPosition()));
            ripper.setAttached(EMPTY, true);
            Spirits.enter(player, ripper);
            var look = player.getAttachedOrThrow(LOOK);
            h.assertTrue(look.getBooleanOr(Ripper.GUARD_LOOK, false) == guard, "Incorrect possessed Ripper appearance");
            h.assertTrue(!look.contains("Patrol") && !look.contains("SpoulBlend"), "Unexpected appearance data");
            Spirits.exitHost(player);
            h.assertTrue(ripper.isGuard() == guard, "Released Ripper changed appearance");
        }
        Spirits.disconnect(player);
        h.succeed();
    }

    @GameTest public void wildRipperAbandonsStrike(GameTestHelper h) {
        var level=h.getLevel();
        var player=SpiritTests.player(h,1.5);
        var r=h.spawn(WastesMobs.RIPPER,2,2,2);
        r.setNoAi(false);
        var start=Vec3.atCenterOf(arena(h).above(170));
        r.snapTo(start);
        player.snapTo(start.add(-2,0,0));
        r.tickCount=5;
        for (int i=1;i<Ripper.RIP_TICKS;i++) r.customServerAiStep(level);
        h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.WINDUP,"Expected a strike");
        h.assertTrue(r.hurtServer(level,player.damageSources().playerAttack(player),2),"Player hit rejected");
        r.setDeltaMovement(Vec3.ZERO); // Require powered escape even without knockback.
        for (int i=0;i<Ripper.FLEE_TICKS;i++) {
            if (i==2) RipperAlarm.ring(level,r.blockPosition().west(9));
            r.customServerAiStep(level);
            h.assertTrue(r.prey==null && !r.investigating() && form(player)==NORMAL,"Reengaged during retreat");
            if (i<15) r.move(MoverType.SELF,r.getDeltaMovement());
            if (i==15) {
                h.assertTrue(r.getX()>start.x+4,"Wild Ripper failed to open distance");
                player.snapTo(r.position().add(-2,0,0));
            }
        }
        for (int i=1;i<Ripper.RIP_TICKS;i++) r.customServerAiStep(level);
        h.assertTrue(r.prey==player && form(player)==NORMAL && r.getAttached(WastesMobs.POSE)==Ripper.WINDUP,
                "Wild Ripper did not resume hunting with a fresh windup");
        r.discard();
        h.succeed();
    }

    @GameTest public void wildRipperEscapesArcherAtWall(GameTestHelper h) {
        var level=h.getLevel();
        var origin=arena(h).above(179);
        var player=SpiritTests.player(h,1.5);
        var r=h.spawn(WastesMobs.RIPPER,2,2,2);
        r.setNoAi(false);
        var start=Vec3.atBottomCenterOf(origin);
        r.snapTo(start);
        player.snapTo(start.add(-7,0,0));
        for (var pos : BlockPos.betweenClosed(origin.offset(2,-2,-3),origin.offset(2,6,3)))
            level.setBlockAndUpdate(pos,Blocks.NETHER_BRICKS.defaultBlockState());
        // Leave the side passages open, but no route above or below the wall.
        for (int y:new int[]{-1,3})
            for (var pos:BlockPos.betweenClosed(origin.offset(-1,y,-4),origin.offset(1,y,4)))
                level.setBlockAndUpdate(pos,Blocks.NETHER_BRICKS.defaultBlockState());
        r.hear(origin.west(7),RipperAlarm.Kind.BELL,new RipperAlarm.Group());
        var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.TRIGGERED);
        arrow.snapTo(start.add(.4,1,0));
        h.assertTrue(r.hurtServer(level,player.damageSources().arrow(arrow,player),2),"Arrow failed");
        h.assertTrue(!r.listening() && !r.investigating(),"Ripper kept searching for bell");
        r.closeBell();
        for (int i=0;i<Ripper.STUN_TICKS;i++) {
            h.assertTrue(r.vulnerable(),"Retreat cancelled the bell stun");
            r.customServerAiStep(level);
        }
        r.setDeltaMovement(Vec3.ZERO);
        for (int i=0;i<15;i++) {
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
        }
        h.assertTrue(Math.abs(r.getZ()-start.z)>3 && r.getX()>=start.x-.1,"Flew into the wall or towards the archer: "+r.position().subtract(start));
        r.discard();
        h.succeed();
    }

    @GameTest public void wildRipperEscapesDeadEnd(GameTestHelper h) {
        var level=h.getLevel();
        var pos=arena(h).above(214);
        var r=h.spawn(WastesMobs.RIPPER,2,2,2);
        r.setNoAi(false);
        var start=Vec3.atBottomCenterOf(pos);
        r.snapTo(start);
        var p=SpiritTests.player(h,1);
        p.snapTo(start.add(0,0,-10));
        // A three-wide dead end. Only the corridor behind the Ripper is open.
        for (var b:BlockPos.betweenClosed(pos.offset(-2,-1,-6),pos.offset(2,3,2))) {
            var d=b.subtract(pos);
            if (Math.abs(d.getX())==2 || d.getZ()==2 || d.getY()==-1 || d.getY()==3)
                level.setBlock(b,Blocks.NETHER_BRICKS.defaultBlockState(),2);
        }
        h.assertTrue(r.hurtServer(level,p.damageSources().playerAttack(p),2),"No damage");
        r.setDeltaMovement(Vec3.ZERO);
        for (int i=0;i<18;i++) {
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
        }
        h.assertTrue(r.getZ()<start.z-4 && r.prey==null,"Never doubled back out of corner "+r.position().subtract(start));
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void guardsAndRagingHuntersStandTheirGround(GameTestHelper h) {
        var level=h.getLevel();
        var player=SpiritTests.player(h,1.5);
        var post=arena(h).above(196);
        player.snapTo(Vec3.atCenterOf(post.east(2)));
        for (int kind=0;kind<3;kind++) {
            var r=h.spawn(WastesMobs.RIPPER,2,2,2);
            r.setNoAi(false);
            r.snapTo(Vec3.atCenterOf(post));
            if (kind==0) r.guard(post,java.util.List.of(post));
            if (kind==1) r.guard(post,java.util.List.of(post,post.north(10)));
            if (kind==2) Spirits.separate(player,false);
            r.tickCount=5;
            r.customServerAiStep(level);
            int pose=kind==2 ? Ripper.RAGE : Ripper.WINDUP;
            h.assertTrue(r.prey==player && r.getAttached(WastesMobs.POSE)==pose,"Missing initial target "+kind);
            h.assertTrue(r.hurtServer(level,player.damageSources().playerAttack(player),2),"Hit failed");
            r.tickCount++;
            r.customServerAiStep(level);
            h.assertTrue(r.prey==player && r.getAttached(WastesMobs.POSE)==pose,"Fled despite role or rage "+kind);
            r.discard();
        }
        h.succeed();
    }

    @GameTest public void bellInterruptsRipper(GameTestHelper h) {
        var level=h.getLevel();
        var player=SpiritTests.player(h,1.5);
        var post=arena(h).above(187);
        var guard=h.spawn(WastesMobs.RIPPER,2,2,2);
        guard.setNoAi(false);
        guard.guard(post,java.util.List.of(post,post.north(10)));
        guard.snapTo(Vec3.atCenterOf(post));
        player.snapTo(guard.position().add(2,0,0));
        guard.tickCount=5;
        for (int i=0;i<23;i++) guard.customServerAiStep(level);
        h.assertTrue(guard.getAttached(WastesMobs.POSE)==Ripper.WINDUP,"Expected an imminent rip");
        RipperAlarm.ring(level,post.west(7));
        h.assertTrue(!guard.vulnerable() && guard.investigating(),"Distant bell stunned a guard");
        var bell=post.west(6);
        level.setBlockAndUpdate(bell.below(),SoulBlocks.CHISELED.defaultBlockState());
        level.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
        ((net.minecraft.world.level.block.BellBlock)Blocks.BELL).attemptToRing(level,bell,Direction.NORTH);
        guard.setDeltaMovement(Vec3.ZERO);
        for (int i=0;i<Ripper.STUN_TICKS;i++) {
            if (i==30) RipperAlarm.ring(level,bell);
            h.assertTrue(guard.vulnerable() && guard.getAttached(WastesMobs.POSE)==Ripper.STUNNED,
                    "Stun interrupted at "+i);
            guard.customServerAiStep(level);
        }
        h.assertTrue(!guard.vulnerable() && guard.investigating() && form(player)==NORMAL,
                "Ring extended stun, lost the alarm or failed to interrupt strike");
        RipperAlarm.ring(level,bell);
        h.assertTrue(!guard.vulnerable(),"Repeated bell bypassed protection");
        for (int i=0;i<23;i++) guard.customServerAiStep(level);
        h.assertTrue(form(player)==NORMAL && guard.getAttached(WastesMobs.POSE)==Ripper.WINDUP,
                "Interrupted windup kept its progress or did not restart");
        player.snapTo(guard.position().add(0,-40,0));
        guard.tickCount=1;
        for (int i=Ripper.STUN_TICKS+23;i<Ripper.BELL_COOLDOWN;i++) guard.customServerAiStep(level);
        RipperAlarm.ring(level,bell);
        h.assertTrue(guard.vulnerable(),"Guard never became stunnable again");
        guard.discard();
        h.succeed();
    }

    @GameTest public void possessRipperAfterBell(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var post=arena(h).above(158);
        p.snapTo(Vec3.atBottomCenterOf(post.west(2)));
        for (boolean guard:new boolean[]{false,true}) {
            var r=h.spawn(WastesMobs.RIPPER,2,2,2);
            r.setNoAi(false);
            r.snapTo(Vec3.atBottomCenterOf(post));
            if (guard) r.guard(post,java.util.List.of(post));
            var scythe=new ItemStack(guard ? Regalia.SCYTHE : SCYTHE);
            p.setItemInHand(InteractionHand.MAIN_HAND,scythe);
            for (int i=0;i<(guard ? 3 : 4);i++) scythe.hurtEnemy(r,p);
            var hit=p.damageSources().playerAttack(p);
            r.hurtServer(level,hit,2);
            h.assertTrue(r.getHealth()<r.getMaxHealth() && SoulScythe.charged(p)
                    && !r.hasAttached(EMPTY) && !LooseSouls.rip(r,p),"Premature extraction or lost charge");
            r.setHealth(r.getMaxHealth());
            r.damageCooldownTime=0;
            RipperAlarm.ring(level,post.east(3));
            r.hurtServer(level,hit,2);
            h.assertTrue(!SoulScythe.charged(p) && r.hasAttached(EMPTY) && r.isNoAi()
                    && !r.investigating() && r.getHealth()==r.getMaxHealth(),"Full-health capture failed");
            h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.STUNNED && !r.vulnerable(),"Empty hunter woke up");
            var loose=level.getEntitiesOfClass(Ripper.class,r.getBoundingBox().inflate(1),e->form(e)==LOOSE).getFirst();
            h.assertTrue(Regalia.Robe.worn(r)==Regalia.Robe.RIPPER && Regalia.Robe.worn(loose)==Regalia.Robe.NONE,
                    "The cloak must stay on the Ripper's body");
            if (guard) {
                h.assertTrue(loose.isGuard() && loose.patrol==null,"Detached guard grew wild fungi or inherited its route");
                loose.hurtServer(level,hit,2);
                h.assertTrue(loose.isRemoved(),"Failed to destroy guard's loose soul");
            }
            Spirits.separate(p,false);
            Spirits.enter(p,r);
            h.assertTrue(form(p)==EQUIPPED && hands(p) && p.getAttached(HOST)==WastesMobs.RIPPER &&
                    p.getAbilities().mayfly && p.getAbilities().flying,"Lost Ripper flight");
            for (int i=0;i<160;i++) LooseSouls.tick();
            if (guard) {
                h.assertTrue(form(p)==EQUIPPED,"Slain soul ejected its pilot");
                Spirits.exitHost(p);
            }
            h.assertTrue(form(p)==FREE && r.isGuard()==guard && r.hasAttached(EMPTY)==guard
                    && r.isNoAi()==guard && !r.vulnerable(),"Incorrect soul return or host state");
            r.tick();
            h.assertTrue((r.getAttachedOrElse(WastesMobs.POSE,0)==Ripper.STUNNED)==guard,
                    "Vacancy pose failed after ejection or return");
            r.discard();
            var body=Spirits.of(p).body;
            p.snapTo(body.position().add(0,0,2));
            Spirits.enter(p,body);
            h.assertTrue(form(p)==NORMAL && !p.getAbilities().mayfly,"Returning to player body kept flight");
        }
        h.succeed();
    }

    @GameTest public void ripperOutsideAnyRuin(GameTestHelper h) {
        var level = h.getLevel();
        var pos = arena(h).above(90);
        level.setBlockAndUpdate(pos.below(),Blocks.SOUL_SAND.defaultBlockState());
        h.assertTrue(level.structureManager().getStructureWithPieceAt(pos,hld -> hld.value() instanceof Ruins)==null,
                "expected a position outside any ruin");
        var wild = WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        wild.snapTo(Vec3.atBottomCenterOf(pos));
        h.assertTrue(wild.checkSpawnRules(level,EntitySpawnReason.NATURAL),"wild Ripper requires a ruin");
        h.succeed();
    }

    @GameTest public void legacyGuardWithoutStructure(GameTestHelper h) {
        var level = h.getLevel();
        var post = arena(h).above(92);
        var turn = post.east(13);
        var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        data.store("Post",BlockPos.CODEC,post);
        data.store("Turn",BlockPos.CODEC,turn);
        var patrol = GuardPatrol.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        var mob = WastesMobs.RIPPER.create(level,EntitySpawnReason.LOAD);
        mob.snapTo(Vec3.atBottomCenterOf(post));
        patrol.tick(level,mob);
        h.assertTrue(mob.getDeltaMovement().x>0,"unmatched guard stopped patrolling");
        var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        patrol.save(saved);
        var input = TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult());
        h.assertTrue(input.read("Patrol",BlockPos.CODEC.listOf()).orElseThrow().equals(java.util.List.of(post,turn)),
                "unmatched guard lost its original route");
        h.succeed();
    }

    @GameTest public void ripperSkimsSoulSand(GameTestHelper h) {
        var level = h.getLevel();
        var floor = arena(h).above(70);
        var ripper = h.spawn(WastesMobs.RIPPER,1,2,1);
        var zombie = h.spawn(EntityTypes.ZOMBIE,3,2,1);
        var flight = new Vec3(0.12,0,-0.08);
        for (var block : java.util.List.of(Blocks.SOUL_SAND,SoulBlocks.SAND)) {
            level.setBlockAndUpdate(floor,block.defaultBlockState());
            for (double height : new double[]{0.875,1.0,1.25}) {
                var pos = Vec3.atBottomCenterOf(floor).add(0,height,0);
                ripper.snapTo(pos);
                ripper.setDeltaMovement(flight);
                ripper.move(MoverType.SELF,flight);
                h.assertTrue(ripper.getDeltaMovement().equals(flight), "Ripper slowed over "+block+" at "+height);
                zombie.snapTo(pos);
                zombie.setDeltaMovement(flight);
                zombie.move(MoverType.SELF,flight);
                h.assertTrue(zombie.getDeltaMovement().lengthSqr()<flight.lengthSqr(), "ordinary mob ignored "+block);
            }
        }
        level.setBlockAndUpdate(floor,Blocks.HONEY_BLOCK.defaultBlockState());
        ripper.snapTo(Vec3.atBottomCenterOf(floor.above()));
        ripper.setDeltaMovement(flight);
        ripper.move(MoverType.SELF,flight);
        h.assertTrue(ripper.getDeltaMovement().lengthSqr()<flight.lengthSqr(), "Ripper ignored honey");
        ripper.discard();
        zombie.discard();
        h.succeed();
    }

    @GameTest public void ripperEscapesLowArch(GameTestHelper h) {
        var level = h.getLevel();
        var origin = arena(h).above(106);
        for (var p : BlockPos.betweenClosed(origin.offset(-2,-1,-2),origin.offset(8,5,2))) {
            int y = p.getY()-origin.getY();
            if (y==-1 || y==5 || y>=3 && p.getX()==origin.getX()+2)
                level.setBlockAndUpdate(p, SoulBlocks.SANDSTONE.defaultBlockState());
        }
        // A chase has pushed it against the ceiling on the wrong side of a lintel.
        var mob = h.spawn(WastesMobs.RIPPER,1,2,1);
        mob.snapTo(Vec3.atBottomCenterOf(origin).add(0,2.5,0));
        var goal = Vec3.atBottomCenterOf(origin.east(7)).add(0,2,0);
        for (int i=0; i<220; i++) {
            mob.glide(goal,0.115);
            mob.move(MoverType.SELF,mob.getDeltaMovement());
        }
        h.assertTrue(mob.position().distanceTo(goal)<0.3,"stuck against ceiling at "+mob.position());
        mob.discard();
        h.succeed();
    }

    @GameTest public void guardsPassInHallAndArch(GameTestHelper h) {
        checkPassing(h,arena(h).above(130),false);
        checkPassing(h,arena(h).above(140),true);
        h.succeed();
    }

    private static void checkPassing(GameTestHelper h, BlockPos center, boolean arch) {
        var level = h.getLevel();
        for (var p : BlockPos.betweenClosed(center.offset(-11,-1,-3),center.offset(11,3,3))) {
            int x = p.getX()-center.getX(), y = p.getY()-center.getY();
            int width = arch && x%4==0 ? 3 : 5;
            if (y<0 || y==3 || Math.abs(p.getZ()-center.getZ())>width/2)
                level.setBlockAndUpdate(p,Blocks.NETHER_BRICKS.defaultBlockState());
        }
        var start = center.west(10);
        var end = center.east(10);
        var east = h.spawn(WastesMobs.RIPPER,1,2,1);
        var west = h.spawn(WastesMobs.RIPPER,1,2,1);
        var pair = java.util.List.of(east,west);
        for (var mob : pair) {
            var post = mob==east ? start : end;
            mob.snapTo(Vec3.atBottomCenterOf(post));
            mob.setNoAi(false);
            mob.setPersistenceRequired();
            mob.guard(post,java.util.List.of(start,end));
        }
        boolean eastAcross = false, westAcross = false, eastHome = false, westHome = false;
        // Tick both entities, including vanilla collision pushes, through two encounters.
        for (int i=0; i<600 && !(eastHome && westHome); i++) {
            for (var mob : pair) {
                mob.tickCount++;
                mob.tick();
                h.assertTrue(!mob.horizontalCollision,"guard struck a pier while passing");
            }
            if (!arch) h.assertTrue(!east.getBoundingBox().intersects(west.getBoundingBox()),
                    "guards overlapped despite a wide hall");
            eastAcross |= east.position().distanceToSqr(Vec3.atBottomCenterOf(end))<0.25;
            westAcross |= west.position().distanceToSqr(Vec3.atBottomCenterOf(start))<0.25;
            eastHome |= eastAcross && east.position().distanceToSqr(Vec3.atBottomCenterOf(start))<0.25;
            westHome |= westAcross && west.position().distanceToSqr(Vec3.atBottomCenterOf(end))<0.25;
        }
        h.assertTrue(eastHome && westHome,"patrol stopped after meeting in "+(arch ? "arch" : "hall")
                +" at "+east.position()+" and "+west.position());
        east.discard();
        west.discard();
    }

    @GameTest public void guardRecoversAtObstructedTurn(GameTestHelper h) {
        var level = h.getLevel();
        var corner = arena(h).above(155);
        var start = corner.west(10);
        var end = corner.south(10);
        // The pier catches a guard rounding the bend, but the waypoint is clear.
        for (int y=0; y<3; y++)
            level.setBlockAndUpdate(corner.offset(-1,y,2),Blocks.NETHER_BRICKS.defaultBlockState());
        var guard = h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.guard(start,java.util.List.of(start,corner,end));
        guard.snapTo(Vec3.atBottomCenterOf(start));
        guard.tickCount = 1;
        for (int i=0; i<400; i++) {
            // Reproduce the sideways displacement left by an earlier collision.
            if (i==65) guard.setDeltaMovement(0.115,0,0.44);
            guard.customServerAiStep(level);
            guard.move(MoverType.SELF,guard.getDeltaMovement());
            if (guard.position().distanceToSqr(Vec3.atBottomCenterOf(end))<0.25) {
                guard.discard();
                h.succeed();
                return;
            }
        }
        h.fail(net.minecraft.network.chat.Component.literal("guard stuck rounding pier at "+guard.position()));
    }

    @GameTest public void guardResumesAfterReload(GameTestHelper h) {
        var level = h.getLevel();
        var start = arena(h).above(189);
        var corner = start.east(20);
        var end = corner.north(20);
        var guard = h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.guard(start,java.util.List.of(start,corner,end));
        guard.snapTo(Vec3.atBottomCenterOf(start));
        guard.tickCount = 1;
        boolean turned = false;
        for (int tick=0; tick<1350; tick++) {
            guard.customServerAiStep(level);
            guard.move(MoverType.SELF,guard.getDeltaMovement());
            h.assertTrue(guard.getX()>corner.getX()-1 || guard.getZ()>start.getZ()-1, "diagonal shortcut");
            if (!turned && guard.position().distanceToSqr(Vec3.atBottomCenterOf(end))<0.25) turned = true;
            if (tick==560) {
                h.assertTrue(turned, "never reached the far end");
                var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                guard.saveWithoutId(out);
                guard.discard();
                guard = WastesMobs.RIPPER.create(level,EntitySpawnReason.LOAD);
                guard.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
                guard.tickCount = 1;
            }
            if (turned && guard.position().distanceToSqr(Vec3.atBottomCenterOf(start))<0.25) {
                guard.discard();
                h.succeed();
                return;
            }
        }
        h.fail(net.minecraft.network.chat.Component.literal("lost the return leg on reload"));
    }

    private static void checkDive(GameTestHelper h, Mob mob) {
        var level = h.getLevel();
        var floor = arena(h).above(40);
        for (var pos : BlockPos.betweenClosed(floor.offset(-1, 0, -1), floor.offset(1, 0, 1)))
            level.setBlockAndUpdate(pos, SoulBlocks.SANDSTONE.defaultBlockState());
        mob.snapTo(Vec3.atBottomCenterOf(floor.above(17)));
        var health = mob.getHealth();
        for (int i = 0; i < 34; i++) {
            var from = mob.position();
            mob.move(MoverType.SELF, new Vec3(0, -0.51, 0));
            // Minecraft accounts for falls when it processes the movement's block effects.
            mob.applyEffectsFromBlocks(from, mob.position());
            h.assertTrue(mob.fallDistance == 0, "downward flight accumulated fall distance");
        }
        h.assertTrue(mob.onGround() && mob.getY() == floor.getY()+1, "dive missed the floor");
        h.assertTrue(mob.isAlive() && mob.getHealth() == health, "dive counted as a fall");
        h.assertTrue(!mob.causeFallDamage(24, 1, mob.damageSources().fall())
                && mob.getHealth() == health, "block landing bypassed fall immunity");
    }

    @GameTest public void lostSoulsDiveIntoSolidFloor(GameTestHelper h) {
        for (var nature : LostSouls.Nature.values()) {
            var soul = h.spawn(WastesMobs.SOUL, 1, 2, 1);
            soul.setNature(nature);
            checkDive(h, soul);
            soul.discard();
        }
        h.succeed();
    }

    @GameTest public void ripperDivesIntoSolidFloor(GameTestHelper h) {
        var ripper = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
        checkDive(h, ripper);
        var health = ripper.getHealth();
        h.assertTrue(ripper.hurtServer(h.getLevel(), ripper.damageSources().generic(), 2)
                && ripper.getHealth() < health, "ordinary attacks should still damage a Ripper");
        ripper.discard();
        h.succeed();
    }

    @GameTest public void ripperHeadLeadsAndMantleTrails(GameTestHelper h) {
        var flight = new FlightMotion();
        var spine = flight.spine;
        var pos = new Vec3(20000000, 72, -20000000);
        for (int i = 0; i < 9; i++) flight.tick(pos = pos.add(0, 0, 0.15), 0, Ripper.IDLE);
        flight.tick(pos = pos.add(-0.15, 0, 0), 90, Ripper.DETECTED);
        h.assertTrue(spine.head.yaw(1) > 0 && spine.back.yaw(1) < 0
                && Math.abs(spine.fringe.yaw(1)) < Math.abs(spine.back.yaw(1)), "whole body turned in lockstep");
        h.assertTrue(spine.head.yaw(0) == 0 && spine.head.yaw(0.5f) > 0
                && spine.head.yaw(0.5f) < spine.head.yaw(1), "head lead skipped interpolation");
        for (int i = 0; i < 12; i++) flight.tick(pos = pos.add(-0.15, 0, 0), 90, Ripper.DETECTED);
        h.assertTrue(spine.fringe.yaw(1) < spine.train.yaw(1) && spine.train.yaw(1) < spine.back.yaw(1)
                && spine.back.yaw(1) < 0, "bend failed to travel down the mantle");
        for (int i = 0; i < 35; i++) flight.tick(pos, 90, Ripper.IDLE);
        h.assertTrue(Math.abs(spine.fringe.yaw(1)) < 0.01 && Math.abs(spine.head.yaw(1)) < 0.01,
                "mantle did not settle at rest");
        h.succeed();
    }

    @GameTest public void ripperSpineReversalAndReset(GameTestHelper h) {
        var flight = new FlightMotion();
        var s = flight.spine;
        var joints = java.util.List.of(s.head, s.back, s.train, s.fringe);
        var pos = Vec3.ZERO;
        for (int i = 0; i < 9; i++) flight.tick(pos = pos.add(0, 0, 0.15), 0, Ripper.IDLE);
        for (int i = 0; i < 18; i++) {
            pos = i < 10 ? pos.add(0, 0, -0.51) : pos.add(0, 0.35, 0);
            flight.tick(pos, 180, Ripper.RAGE);
            for (var joint : joints) {
                h.assertTrue(Math.abs(joint.yaw(1) - joint.yaw(0)) < 0.16
                        && Math.abs(joint.pitch(1) - joint.pitch(0)) < 0.16, "joint snapped on reversal");
            }
        }
        h.assertTrue(s.head.pitch(1) < 0 && s.back.pitch(1) > 0, "climb lost vertical follow-through");
        flight.tick(pos.add(12, 3, 1), -47, Ripper.IDLE);
        for (var joint : joints)
            h.assertTrue(joint.yaw(0) == 0 && joint.pitch(0) == 0 && joint.yaw(1) == 0 && joint.pitch(1) == 0,
                    "teleport left stale joint history");
        h.succeed();
    }

    @GameTest public void ripperFlightTracksVelocity(GameTestHelper h) {
        var flight = new FlightMotion();
        var pos = Vec3.ZERO;
        flight.tick(pos, 179, Ripper.IDLE);
        flight.tick(pos = pos.add(0.004, 0.2, -0.2), -90, Ripper.DETECTED);
        h.assertTrue(flight.heading(0) == 179 && flight.heading(1) > 179 && flight.heading(1) < 181,
                "Ripper took the long way around the yaw seam");
        h.assertTrue(flight.pitch(0) == 0 && flight.pitch(1) < flight.pitch(0.5f) && flight.pitch(0.5f) < 0,
                "climb was not interpolated between ticks");
        for (int i = 0; i < 18; i++) flight.tick(pos = pos.add(0, 0.2, -0.2), -90, Ripper.DETECTED);
        h.assertTrue(Math.abs(flight.pitch(1) + Math.PI / 4) < 0.02, "climb did not follow travel");
        for (int i = 0; i < 22; i++) {
            flight.tick(pos = pos.add(-0.2, -0.2, 0), 0, Ripper.WINDUP);
            h.assertTrue(Math.abs(flight.heading(1) - flight.heading(0)) <= 18.01
                    && Math.abs(flight.pitch(1) - flight.pitch(0)) <= 0.211, "flight snapped");
            if (i == 4) h.assertTrue(flight.bank(1) > 0.1 && flight.windup(1) < 0.5, "missing bank or windup");
        }
        h.assertTrue(Math.abs(flight.pitch(1) - Math.PI / 4) < 0.02 && Math.abs(flight.heading(1) - 90) < 1,
                "dive did not follow travel");
        h.succeed();
    }

    @GameTest public void ripperFlightHoverAndTeleport(GameTestHelper h) {
        var flight = new FlightMotion();
        var pos = Vec3.ZERO;
        flight.tick(pos, 53, Ripper.IDLE);
        for (int i = 0; i < 18; i++)
            flight.tick(pos = pos.add(0.001, 0.2, -0.001), -140, Ripper.RAGE);
        h.assertTrue(flight.heading(1) == 53 && flight.pitch(1) < -1.5 && flight.hover(1)<0.05, "vertical flight lost its heading");
        for (int i = 0; i < 44; i++) flight.tick(pos, -30, Ripper.IDLE);
        h.assertTrue(flight.heading(1) == 53 && Math.abs(flight.pitch(1)) < 0.01
                && flight.speed(1) < 0.01 && flight.rage(1) == 0 && flight.hover(1)>0.98, "hover didn't settle");
        flight.tick(pos.add(-10, -10, 0), 132, Ripper.IDLE);
        h.assertTrue(flight.heading(0) == 132 && flight.pitch(1) == 0 && flight.bank(1) == 0,
                "teleport treated as flight");
        h.succeed();
    }

    private static BlockPos arena(GameTestHelper h) { return h.absolutePos(new BlockPos(2, 14, 2)); }

    private static ItemStack brew(GameTestHelper h, ItemStack potion, Item reagent) {
        var in = new BrewingInput(potion, new ItemStack(reagent));
        var found = h.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.BREWING, in, h.getLevel());
        h.assertTrue(found.isPresent(), "Unbrewable " + potion + " with " + reagent);
        return found.orElseThrow().value().assemble(in);
    }

    @GameTest public void brewPhasing(GameTestHelper h) {
        var awkward = PotionContents.createItemStack(Items.POTION, Potions.AWKWARD);
        var normal = brew(h, awkward, PhaseEffect.PASTE);
        var longer = brew(h, normal, Items.REDSTONE);
        var strong = brew(h, normal, Items.GLOWSTONE_DUST);
        var cloud = brew(h, brew(h, strong, Items.GUNPOWDER), Items.DRAGON_BREATH);
        var effect = cloud.get(DataComponents.POTION_CONTENTS).getAllEffects().iterator().next();
        h.assertTrue(cloud.is(Items.LINGERING_POTION) && effect.is(PhaseEffect.EFFECT) && effect.getAmplifier() == 1,
                "lost Phasing II while converting potions");
        h.assertTrue(longer.get(DataComponents.POTION_CONTENTS).getAllEffects().iterator().next().getDuration() == 9600,
                "missing extended duration");
        h.succeed();
    }

    @GameTest public void phasingTiers(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        var pos = arena(h);
        var level = p.level();
        var floor = Vec3.atBottomCenterOf(pos.above());
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        p.snapTo(floor);
        p.addEffect(new MobEffectInstance(PhaseEffect.EFFECT, 900, 0));
        var thin = new GlassPhasing(p, Direction.DOWN);
        h.assertTrue(thin.path(p) == GlassPhasing.Path.NONE, "I accepted stone");
        level.setBlockAndUpdate(pos, Blocks.OAK_TRAPDOOR.defaultBlockState());
        p.snapTo(floor.add(0, -0.8125, 0));
        thin = new GlassPhasing(p, Direction.DOWN);
        h.assertTrue(thin.path(p) == GlassPhasing.Path.THROUGH, "I rejected a trapdoor");
        level.setBlockAndUpdate(pos, SoulBlocks.GLASS.defaultBlockState());
        h.assertTrue(level.noCollision(p, p.getBoundingBox()), "phasing collided with soul glass");
        p.snapTo(floor);
        p.addEffect(new MobEffectInstance(PhaseEffect.EFFECT, 900, 1));
        var solid = new GlassPhasing(p, Direction.DOWN);
        level.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState());
        h.assertTrue(solid.path(p) == GlassPhasing.Path.NONE, "II accepted obsidian");
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        h.assertTrue(solid.path(p) == GlassPhasing.Path.THROUGH, "II rejected stone");
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(solid.path(p) == GlassPhasing.Path.THICK, "II crossed two blocks");
        for (int i = 0; i < 30; i++) solid.advance(p, Direction.DOWN);
        solid.advance(p, null);
        h.assertTrue(p.getDeltaMovement().y > 0.8 && p.position().distanceToSqr(floor) < 0.01, "no launch");
        h.succeed();
    }

    @GameTest public void pasteProtection(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        var pos = arena(h);
        p.level().setBlockAndUpdate(pos, SoulBlocks.SAND.defaultBlockState());
        p.snapTo(Vec3.atBottomCenterOf(pos).add(0,0.875,0));
        p.setOnGround(true);
        var paste = new ItemStack(PhaseEffect.PASTE);
        p.setItemSlot(EquipmentSlot.FEET, paste);
        p.giveExperiencePoints(100);
        p.tickCount = 10;
        PossessedSand.tick(p);
        for (int i = 0; i < 100; i++) PhaseEffect.wear(p);
        h.assertTrue(p.totalExperience == 100 && paste.getDamageValue() == 0, "paste eroded standing still or leaked XP");
        var initial = paste.get(DataComponents.EQUIPPABLE);
        for (int i = 0; i < 64; i++) {
            p.setPos(p.position().add(i % 2 == 0 ? 1 : -1, 0, 0));
            PhaseEffect.wear(p);
        }
        h.assertTrue(paste.getDamageValue() == 64 && !initial.equals(paste.get(DataComponents.EQUIPPABLE)), "coating did not erode");
        p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        PossessedSand.tick(p);
        h.assertTrue(p.totalExperience == 96, "sand didn't resume draining XP");
        h.succeed();
    }

    @GameTest public void catchAndRelease(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        for (var n : LostSouls.Nature.values()) {
            var soul = h.spawn(WastesMobs.SOUL, 2, 2, 1);
            soul.setNature(n);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            soul.hurtServer(h.getLevel(), p.damageSources().playerAttack(p), 20);
            h.assertTrue(soul.isAlive(), "ordinary attack killed a lost soul");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            LostSouls.interact(p, InteractionHand.MAIN_HAND, soul);
            h.assertTrue(soul.isRemoved() && p.getMainHandItem().is(LostSouls.bottles.get(n)), "wrong bottle");
            p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
            var pet = p.level().getEntitiesOfClass(LostSoul.class, p.getBoundingBox().inflate(3),
                    e -> e.nature() == n && e.isAlive()).getFirst();
            h.assertTrue(pet.isPersistenceRequired() && p.getMainHandItem().is(Items.GLASS_BOTTLE), "pet or bottle lost");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SCYTHE));
            pet.hurtServer(h.getLevel(), p.damageSources().playerAttack(p), 2);
            h.assertTrue(pet.isRemoved(), "scythe did not destroy soul");
        }
        h.succeed();
    }

    @GameTest public void stolenBody(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 5));
        Spirits.separate(p, false);
        var body = Spirits.of(p).body;
        var soul = h.spawn(WastesMobs.SOUL, 2, 2, 1);
        soul.setNature(LostSouls.Nature.KIND);
        soul.setPos(body.position());
        soul.customServerAiStep(p.level());
        h.assertTrue(Spirits.occupied(body) && soul.isRemoved(), "soul didn't invade");
        Spirits.enter(p, body);
        h.assertTrue(ghost(p), "occupied body reclaimed before eviction");
        LostSouls.release(body);
        Spirits.enter(p, body);
        h.assertTrue(!ghost(p) && p.getMainHandItem().getCount() == 5, "owner inventory lost");
        h.succeed();
    }

    @GameTest public void ripperDamageSounds(GameTestHelper h) {
        var listener = SpiritTests.connect(h, 1.5);
        listener.player().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        var level = h.getLevel();
        var post = arena(h).above(288);
        listener.player().snapTo(Vec3.atBottomCenterOf(post.south(5)));
        for (boolean guard : new boolean[]{false, true}) {
            var ripper = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
            ripper.snapTo(Vec3.atBottomCenterOf(post));
            if (guard) ripper.guard(post, java.util.List.of(post));
            ripper.setSilent(false);
            var hit = ripper.damageSources().generic();
            h.assertTrue(ripper.hurtServer(level, hit, 2), "First hit was rejected");
            h.assertTrue(!ripper.hurtServer(level, hit, 2), "Repeated hit bypassed damage immunity");
            // Test both an ordinary kill and a stronger fatal hit during cooldown.
            if (!guard) ripper.damageCooldownTime = 0;
            ripper.hurtServer(level, hit, 100);
            h.assertTrue(ripper.isDeadOrDying(), "Expected a fatal second hit");
            var calls = new java.util.ArrayList<net.minecraft.sounds.SoundEvent>();
            for (Object packet; (packet = listener.channel().readOutbound()) != null;) {
                if (packet instanceof ClientboundSoundPacket sound && sound.getSource() == SoundSource.HOSTILE)
                    calls.add(sound.getSound().value());
            }
            h.assertTrue(calls.equals(java.util.List.of(RipperSounds.Cue.HURT.sound, RipperSounds.Cue.DEATH.sound)),
                    "Expected one positional hurt sound and one death cry, got " + calls);
            ripper.discard();
        }
        h.succeed();
    }

    @GameTest public void ripperPatrolVoices(GameTestHelper h) {
        var listener = SpiritTests.connect(h, 1.5);
        var level = h.getLevel();
        var post = arena(h).above(292);
        // Keep the listener from waking Ghouls in neighbouring test arenas.
        listener.player().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        listener.player().snapTo(Vec3.atBottomCenterOf(post.south(8)));
        var first = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
        var second = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
        for (var guard : java.util.List.of(first, second)) {
            guard.setNoAi(false);
            guard.setSilent(false);
            guard.snapTo(Vec3.atBottomCenterOf(guard == first ? post : post.east(4)));
            guard.guard(guard.blockPosition(), java.util.List.of(guard.blockPosition()));
        }
        int last = -100, lastCall = -200, lastFlutter = -200, breaths = 0, calls = 0, flutters = 0;
        for (int tick = 1; tick <= 1450; tick++) {
            if (tick == 240) {
                second.setSilent(true);
                first.guard(post, java.util.List.of(post, post.north(24)));
                first.setDeltaMovement(0, 0, -0.11);
            }
            if (tick == 1400) first.setNoAi(true);
            // A dozen ticks at rest used to bring forward the next call on every takeoff.
            if (tick >= 600) first.setDeltaMovement(0, 0, tick % 48 >= 36 ? 0 : -0.11);
            first.tickCount = second.tickCount = tick;
            first.sounds.tick(level, first);
            second.sounds.tick(level, second);
            for (Object packet; (packet = listener.channel().readOutbound()) != null;) {
                if (!(packet instanceof ClientboundSoundEntityPacket sound)) continue;
                var event = sound.getSound().value();
                h.assertTrue(sound.getSource() == SoundSource.HOSTILE && tick < 1400, "Wrong channel or disabled AI sounded");
                if (tick < 240) {
                    h.assertTrue(event == RipperSounds.Cue.WHEEZE.sound && tick - last >= 80, "Sentries spoke over each other");
                    last = tick;
                    breaths++;
                } else {
                    h.assertTrue(sound.getId() == first.getId(), "Silent guard made noise");
                    if (event == RipperSounds.Cue.FLUTTER_LONG.sound || event == RipperSounds.Cue.FLUTTER_SHORT.sound) {
                        h.assertTrue(tick - lastFlutter >= 110, "Wing sounds repeated too soon");
                        lastFlutter = tick;
                        flutters++;
                    } else {
                        h.assertTrue(tick - lastCall >= 160, "Takeoff skipped the voice cooldown");
                        lastCall = tick;
                        h.assertTrue(event == RipperSounds.Cue.FRACTURE.sound || event == RipperSounds.Cue.MANDIBLE.sound,
                                "Moving patrol used a stationary call");
                        calls++;
                    }
                }
            }
        }
        h.assertTrue(breaths >= 2 && calls >= 4 && flutters >= 1, "Missing hover, patrol or flight sounds");
        first.discard();
        second.discard();
        h.succeed();
    }

    @GameTest public void rageVoiceFollowsOnlyRippers(GameTestHelper h) {
        var level=h.getLevel();
        var listener=SpiritTests.connect(h,1.5);
        var post=Vec3.atCenterOf(arena(h).above(232));
        listener.player().snapTo(post.add(0,0,6));
        var r=h.spawn(WastesMobs.RIPPER,1,2,1);
        var boss=h.spawn(WastesMobs.REGENT,2,2,1);
        for (Ripper mob:java.util.List.of(r,boss)) {
            mob.snapTo(post);
            mob.setNoAi(false);
            mob.setSilent(false);
            mob.pose(Ripper.RAGE);
            mob.prey=listener.player();
        }
        int calls=0, last=-100;
        for (int tick=1;tick<=390;tick++) {
            r.tickCount=boss.tickCount=tick;
            if (tick==12) r.pose(Ripper.IDLE);
            if (tick==14) r.pose(Ripper.RAGE);
            if (tick==280) r.setSilent(true);
            if (tick==340) { r.setSilent(false); r.setNoAi(true); }
            if (tick==1) r.sounds.notice(level,r);
            if (tick%12==1 && tick!=13) r.sounds.strike(level,r);
            r.sounds.tick(level,r);
            boss.sounds.tick(level,boss);
            for (Object packet;(packet=listener.channel().readOutbound())!=null;) {
                if (!(packet instanceof ClientboundSoundEntityPacket sound)) continue;
                h.assertTrue(sound.getId()==r.getId() && sound.getSource()==SoundSource.HOSTILE
                        && sound.getSound().value()==RipperSounds.Cue.RAGE.sound,"Unexpected rage voice or source");
                h.assertTrue(tick<280 && (calls==0 ? tick==1 : tick-last>=68 && tick-last<=90),
                        "Rage missed its onset, stacked or ignored silence");
                calls++;
                last=tick;
            }
        }
        h.assertTrue(calls>=4,"Missing pursuit calls");
        r.discard();
        boss.discard();
        h.succeed();
    }

    @GameTest public void ripperFamilyPitch(GameTestHelper h) {
        var listener = SpiritTests.connect(h, 1.5);
        listener.player().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        var post = arena(h).above(254);
        listener.player().snapTo(Vec3.atBottomCenterOf(post.south(5)));
        for (var type : java.util.List.of(WastesMobs.RIPPER, WastesMobs.REGENT, WastesMobs.QUEEN)) {
            Ripper mob = h.spawn(type, 1, 2, 1);
            mob.snapTo(Vec3.atBottomCenterOf(post));
            mob.setSilent(false);
            mob.setNoAi(true);
            float expected = mob instanceof Regent ? .84f : mob instanceof RipperQueen ? 1.12f : 1;
            mob.sounds.notice(h.getLevel(), mob);
            mob.hurtServer(h.getLevel(), mob.damageSources().generic(), 1000);
            boolean notice = false, death = false;
            for (Object packet; (packet = listener.channel().readOutbound()) != null;) {
                if (packet instanceof ClientboundSoundEntityPacket call && call.getId() == mob.getId()
                        && call.getSound().value() == RipperSounds.Cue.NOTICE.sound)
                    notice = Math.abs(call.getPitch() / expected - 1) <= .041f;
                if (packet instanceof ClientboundSoundPacket cry && cry.getSound().value() == RipperSounds.Cue.DEATH.sound)
                    death = Math.abs(cry.getPitch() - expected) < .001f;
            }
            h.assertTrue(notice && death, "Missing or incorrectly pitched call for " + type);
            mob.discard();
        }
        h.succeed();
    }

    @GameTest public void rushArcherOutsidePatrol(GameTestHelper h) {
        var level=h.getLevel();
        for (boolean elite : new boolean[]{false,true}) {
            var post=arena(h).above(elite ? 166 : 160);
            var archer=h.spawn(EntityTypes.PILLAGER,1,2,1);
            archer.snapTo(Vec3.atBottomCenterOf(post.south(28)));
            var r=elite ? h.spawn(WastesMobs.REGENT,1,2,1) : h.spawn(WastesMobs.RIPPER,1,2,1);
            r.snapTo(Vec3.atBottomCenterOf(post));
            r.setNoAi(false);
            if (r instanceof Regent boss) boss.bind(post.below(2));
            else r.guard(post,java.util.List.of(post));
            var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.TRIGGERED);
            arrow.snapTo(r.position());
            // Vanilla picks random knockback for a stationary arrow. Shoot
            // from the archer's actual direction for a repeatable approach.
            arrow.setDeltaMovement(r.position().subtract(archer.position()).normalize().scale(1.6));
            h.assertTrue(r.hurtServer(level,archer.damageSources().arrow(arrow,archer),2),"Arrow failed");
            double start=0, peak=0, during=0;
            int windup=0, launch=(elite ? RipperRush.GRASP : RipperRush.RIP).launch;
            for (int tick=0;tick<100 && !archer.hasAttached(EMPTY);tick++) {
                r.tickCount++;
                r.customServerAiStep(level);
                if (tick==0) h.assertTrue(r.prey==archer,"Ignored distant shooter "+elite);
                if (r.getAttachedOrElse(WastesMobs.POSE,0)==Ripper.WINDUP) {
                    if (start==0) start=r.distanceTo(archer);
                    if (++windup<launch) during=Math.max(during,start-r.distanceTo(archer));
                    peak=Math.max(peak,r.getDeltaMovement().length());
                }
                r.move(MoverType.SELF,r.getDeltaMovement());
            }
            h.assertTrue(start>8 && during>1 && peak>.65 && archer.hasAttached(EMPTY),
                    "No closing strike against archer "+elite+" from "+start+" at "+peak+" gap "+r.distanceTo(archer));
            r.discard();
            archer.discard();
        }
        h.succeed();
    }

    @GameTest public void guardsRushInSeparateLanes(GameTestHelper h) {
        var post=arena(h).above(256);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(post.south(5)));
        var left=h.spawn(WastesMobs.RIPPER,1,2,1);
        var right=h.spawn(WastesMobs.RIPPER,1,2,1);
        var guards=java.util.List.of(left,right);
        for (var r:guards) {
            r.snapTo(Vec3.atBottomCenterOf(post).add(r==left ? -1.25 : 1.25,0,0));
            r.guard(post,java.util.List.of(post));
            r.setNoAi(false);
            r.tickCount=5;
        }
        for (int age=1;age<Ripper.RIP_TICKS;age++) {
            for (var r:guards) r.customServerAiStep(h.getLevel());
            for (var r:guards) r.move(MoverType.SELF,r.getDeltaMovement());
            h.assertTrue(!left.getBoundingBox().intersects(right.getBoundingBox()),
                    "Guards collided on tick "+age+" at "+left.position()+" and "+right.position());
        }
        for (var r:guards) h.assertTrue(r.prey==p && r.distanceTo(p)<2.6,
                "Guard missed approach to common target "+r.position());
        h.succeed();
    }

    @GameTest public void committedRushCanMiss(GameTestHelper h) {
        var level=h.getLevel();
        var pos=arena(h).above(244);
        var p=SpiritTests.player(h,1);
        for (boolean wall : new boolean[]{false,true}) {
            var r=h.spawn(WastesMobs.RIPPER,1,2,1);
            r.setNoAi(false);
            r.snapTo(Vec3.atBottomCenterOf(pos));
            r.guard(pos,java.util.List.of(pos));
            p.snapTo(r.position().add(0,0,5));
            r.tickCount=5;
            for (int age=1;age<=Ripper.RIP_TICKS;age++) {
                if (age==5) p.snapTo(Vec3.atBottomCenterOf(pos.south(9)));
                if (age==RipperRush.RIP.launch+1) {
                    if (wall) {
                        for (var b:BlockPos.betweenClosed(pos.south(7).west(2),pos.south(7).east(2).above(4)))
                            level.setBlockAndUpdate(b,Blocks.STONE.defaultBlockState());
                    } else p.snapTo(p.position().add(5,0,0));
                }
                r.customServerAiStep(level);
                r.move(MoverType.SELF,r.getDeltaMovement());
                if (age<Ripper.RIP_TICKS) h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.WINDUP
                        && form(p)==NORMAL,"Lost commitment or struck early at "+age);
            }
            h.assertTrue(form(p)==NORMAL && Math.abs(r.getX()-pos.getX()-.5)<.1
                    && (wall ? r.getZ()<pos.getZ()+7 : r.getZ()>pos.getZ()+7),
                    "Rush tracked a dodge or hit through cover "+r.position()+" wall="+wall);
            r.discard();
        }
        h.succeed();
    }

    @GameTest public void ripperWaitsForReach(GameTestHelper h) {
        var level=h.getLevel();
        var listener=SpiritTests.connect(h,1.5);
        var player=listener.player();
        var post=arena(h).above(202);
        var start=Vec3.atBottomCenterOf(post);
        // Hold the hunter in place so the target alone controls the gap.
        for (int trial=0;trial<4;trial++) {
            var r=h.spawn(WastesMobs.RIPPER,1,2,1);
            r.snapTo(start);
            r.setNoAi(false);
            r.setSilent(false);
            if ((trial&1)==0) r.guard(post,java.util.List.of(post));
            r.tickCount=5;
            player.snapTo(start.add(0,0,5));
            var wall=post.south();
            int sounds=0;
            for (int t=1;t<=44;t++) {
                if (t==18 && trial==3) {
                    player.snapTo(start.add(0,0,2.3));
                    for (int y=0;y<4;y++) level.setBlockAndUpdate(wall.above(y),Blocks.STONE.defaultBlockState());
                }
                if (t==40 && trial!=3) player.snapTo(start.add(0,0,2.3));
                if (t==42 && trial==0) player.snapTo(start.add(0,0,4));
                if (t==42 && trial==1) player.snapTo(start.add(0,0,-2));
                r.customServerAiStep(level);
                for (Object packet;(packet=listener.channel().readOutbound())!=null;)
                    if (packet instanceof ClientboundSoundEntityPacket sound && sound.getId()==r.getId()
                            && sound.getSound().value()==SoundEvents.PLAYER_ATTACK_SWEEP) sounds++;
                boolean cut=trial!=3 && t>=40;
                h.assertTrue(sounds==(cut ? 1 : 0),"Premature, missing or repeated sweep "+trial+" at "+t);
                if (trial!=3 && t<44) {
                    var action=r.getAttachedOrElse(WastesMobs.ACTION,0)&15;
                    h.assertTrue(action==(cut ? Regent.Move.SWEEP : Regent.Move.GRASP).ordinal()
                            && r.getAttached(WastesMobs.POSE)==Ripper.WINDUP,"Incorrect claw phase at "+t);
                    if (t==32) h.assertTrue(r.getDeltaMovement().z>0,"Paused while holding a ready attack");
                }
                h.assertTrue(ghost(player)==(trial==2 && t==44),"Incorrect contact "+trial+" at "+t);
            }
            r.discard();
            if (trial==2) {
                Spirits.disconnect(player);
                listener=SpiritTests.connect(h,1.5);
                player=listener.player();
            }
        }
        Spirits.disconnect(player);
        h.succeed();
    }

    @GameTest public void ripperHunt(GameTestHelper h) {
        var listener = SpiritTests.connect(h, 1.5);
        var p = listener.player();
        p.snapTo(Vec3.atCenterOf(arena(h).above(222)));
        var ripper = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
        ripper.setSilent(false);
        ripper.setPos(p.position().add(0, 0, 8));
        ripper.tickCount = 10;
        p.setShiftKeyDown(true);
        ripper.customServerAiStep(p.level());
        p.setShiftKeyDown(false);
        for (int i = 0; i < 30; i++) ripper.customServerAiStep(p.level());
        h.assertTrue(ripper.getAttachedOrElse(WastesMobs.POSE, Ripper.IDLE)==Ripper.IDLE,
                "Standing up in silence attracted the Ripper");
        p.setShiftKeyDown(true);
        ripper.setPos(p.position().add(0, 0, 6));
        ripper.customServerAiStep(p.level());
        h.assertTrue(ripper.getAttached(WastesMobs.POSE)==Ripper.WINDUP,"Crouch hid a nearby soul");
        // A distant target can require a few more ticks to reach the cut.
        for (int i=1;i<Ripper.RIP_TICKS+Ripper.CUT_TICKS && !ghost(p);i++) {
            ripper.customServerAiStep(p.level());
            ripper.move(MoverType.SELF,ripper.getDeltaMovement());
        }
        h.assertTrue(ghost(p) && p.distanceToSqr(Spirits.of(p).body) > 36, "no separation or knockback");
        var attacks = new java.util.ArrayList<net.minecraft.sounds.SoundEvent>();
        for (Object packet; (packet = listener.channel().readOutbound()) != null;)
            if (packet instanceof ClientboundSoundEntityPacket sound && sound.getId() == ripper.getId()) {
                if (sound.getSound().value() == SoundEvents.PLAYER_ATTACK_SWEEP)
                    h.assertTrue(sound.getPitch() == 1.0f && sound.getSource() == SoundSource.HOSTILE,
                            "Ripper sweep changed pitch or channel");
                attacks.add(sound.getSound().value());
            }
        h.assertTrue(attacks.equals(java.util.List.of(RipperSounds.Cue.NOTICE.sound,
                        SoundEvents.PLAYER_ATTACK_SWEEP, RipperSounds.Cue.STRIKE.sound)),
                "Expected recognition, a claw swish and impact, got " + attacks);
        var before = p.getHealth();
        // A second Ripper must detect the exposed player independently.
        ripper.discard();
        ripper = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
        ripper.tickCount = 10;
        ripper.setPos(p.position().add(0,0,9));
        ripper.customServerAiStep(p.level());
        h.assertTrue(ripper.getAttached(WastesMobs.POSE)==Ripper.RAGE,"Crouching hid a free soul");
        ripper.setPos(p.position());
        for (int i = 0; i < 20; i++) ripper.customServerAiStep(p.level());
        h.assertTrue(p.getHealth() < before, "Ripper couldn't hurt a free spirit");
        ripper.discard();
        Spirits.disconnect(p);
        h.succeed();
    }

    @GameTest public void patrolIgnoresSoullessSteps(GameTestHelper h) {
        var post = arena(h).above(210);
        var guard = h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.setNoAi(false);
        guard.snapTo(Vec3.atBottomCenterOf(post));
        guard.guard(post,java.util.List.of(post,post.south(8)));
        var ghoul = h.spawn(WastesMobs.GHOUL,1,1,1);
        var skeleton = h.spawn(EntityTypes.SKELETON,1,1,1);
        var empty = h.spawn(EntityTypes.COW,1,1,1);
        for (var mob : java.util.List.of(ghoul,skeleton,empty)) {
            mob.snapTo(guard.position().add(10,0,0));
            mob.setSilent(false);
        }
        LooseSouls.empty(empty);
        for (int i=0; i<6; i++) {
            ghoul.gameEvent(GameEvent.STEP);
            skeleton.gameEvent(GameEvent.STEP);
        }
        h.assertTrue(!guard.investigating(),"Undead footsteps distracted the patrol");
        empty.gameEvent(GameEvent.HIT_GROUND);
        h.assertTrue(!guard.investigating(),"Landing of a drained mob distracted the patrol");

        LostSouls.invade(h.spawn(WastesMobs.SOUL,1,1,1),ghoul);
        ghoul.gameEvent(GameEvent.STEP);
        h.assertTrue(!guard.investigating(),"Soulless noise contributed to suspicion");
        ghoul.gameEvent(GameEvent.STEP);
        h.assertTrue(guard.investigating(),"Patrol ignored a Ghoul carrying a Lost Soul");
        guard.discard();
        ghoul.discard();
        skeleton.discard();
        empty.discard();
        h.succeed();
    }

    @GameTest public void ripperListensForTheArcherSoul(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var r = h.spawn(WastesMobs.RIPPER,1,2,1);
        r.setNoAi(false);
        r.snapTo(Vec3.atBottomCenterOf(arena(h).above(240)));
        var skeleton = h.spawn(EntityTypes.SKELETON,1,1,1);
        skeleton.snapTo(r.position().add(10,0,0));
        var arrow = h.spawn(EntityTypes.ARROW,1,1,1);
        arrow.snapTo(r.position().add(5,0,0));
        arrow.setOwner(skeleton);
        skeleton.gameEvent(GameEvent.PROJECTILE_SHOOT);
        arrow.gameEvent(GameEvent.PROJECTILE_LAND);
        h.assertTrue(!r.investigating(),"A skeleton's shot distracted a wild Ripper");

        p.snapTo(skeleton.position().add(1,0,0));
        Spirits.separate(p,false);
        Spirits.enter(p,skeleton);
        h.assertTrue(p.getAttached(HOST)==EntityTypes.SKELETON,"Player failed to possess the skeleton");
        h.assertTrue(!r.investigating(),"Investigation began before the arrow landed");
        arrow.setOwner(p);
        arrow.gameEvent(GameEvent.PROJECTILE_LAND);
        h.assertTrue(r.investigating(),"The possessed skeleton's arrow failed to lure the Ripper");
        r.discard();
        arrow.discard();
        Spirits.exitHost(p);
        Spirits.disconnect(p);
        skeleton.discard();
        h.succeed();
    }

    @GameTest public void ripperHearsStepsAndSearchesBehindCover(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        // Always cross a chunk boundary. A step can reach the listener
        // before a freshly teleported player is in the spatial query.
        var origin = arena(h).above(113);
        var post = ChunkPos.containing(origin).getBlockAt(8,origin.getY(),6);
        p.snapTo(Vec3.atBottomCenterOf(post.south(11)));
        h.startSequence().thenWaitUntil(() ->
                h.assertTrue(p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox()).contains(p),
                        "Test player missing from the destination chunk's entity query"))
                .thenExecute(() -> checkPatrolHearing(h,p,post))
                .thenSucceed();
    }

    private static void checkPatrolHearing(GameTestHelper h, ServerPlayer p, BlockPos post) {
        var level = p.level();
        var r = h.spawn(WastesMobs.RIPPER,1,2,1);
        r.setNoAi(false);
        r.snapTo(Vec3.atBottomCenterOf(post));
        r.tickCount = 5;
        r.guard(post.west(35),java.util.List.of(post.west(35),post.east(35)));
        h.assertTrue(r.hasLineOfSight(p),"Patrol sight line obstructed before adding cover");
        p.setShiftKeyDown(true);
        for (int i=0; i<3; i++) p.gameEvent(GameEvent.STEP);
        h.assertTrue(!r.investigating(),"Quiet footsteps were too loud");
        p.setShiftKeyDown(false);
        p.gameEvent(GameEvent.STEP);
        h.assertTrue(!r.investigating(),"One walking step gave the player away");
        p.gameEvent(GameEvent.STEP);
        h.assertTrue(r.investigating(),"Repeated footsteps were ignored");
        r.customServerAiStep(level);
        h.assertTrue(r.prey==p && !r.investigating() && r.getAttachedOrElse(WastesMobs.POSE,Ripper.IDLE)==Ripper.DETECTED,
                "Patrol failed to spot the noisy player midway along its route");
        p.setShiftKeyDown(true);
        r.customServerAiStep(level);
        h.assertTrue(r.prey==p && r.getAttached(WastesMobs.POSE)==Ripper.DETECTED,"Sneaking cancelled the chase");
        for (int y=0;y<=3;y++) level.setBlockAndUpdate(post.south(5).above(y),Blocks.STONE.defaultBlockState());
        for (int i=0;i<12;i++) r.customServerAiStep(level);
        h.assertTrue(r.prey==null && r.getAttached(WastesMobs.POSE)==Ripper.IDLE,"Guard tracked prey through stone");
        p.gameEvent(GameEvent.CONTAINER_OPEN);
        h.assertTrue(r.investigating(),"Sneaking silenced a chest");
        p.snapTo(r.position().add(0,0,-12));
        boolean arrived = false;
        for (int i=0;i<160;i++) {
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (r.distanceToSqr(Vec3.atCenterOf(post.south(11)))<10) { arrived = true; break; }
        }
        h.assertTrue(arrived,"Guard failed to investigate the sound's original location");
        r.discard();
    }

    @GameTest public void ripperLeavesPossessableMob(GameTestHelper h) {
        var level = h.getLevel();
        var pos = Vec3.atBottomCenterOf(arena(h).above(270));
        var r = h.spawn(WastesMobs.RIPPER,1,2,1);
        r.snapTo(pos);
        r.tickCount = 5;
        var undead = h.spawn(EntityTypes.ZOMBIE,1,2,1);
        undead.snapTo(pos.add(1,0,0));
        var mob = h.spawn(EntityTypes.PILLAGER,1,2,1);
        mob.snapTo(pos.add(2,0,0));
        mob.setNoAi(false);
        mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        var boat = h.spawn(EntityTypes.OAK_BOAT,1,2,1);
        boat.snapTo(mob.position());
        h.assertTrue(mob.startRiding(boat),"Could not mount test mob");
        var hp = mob.getHealth();
        for (int i=0;i<23;i++) r.customServerAiStep(level);
        h.assertTrue(!mob.hasAttached(EMPTY) && r.getAttached(WastesMobs.POSE)==Ripper.WINDUP,"Missing windup");
        r.customServerAiStep(level);
        h.assertTrue(mob.isAlive() && mob.getHealth()==hp && mob.isNoAi() && mob.isSilent() && !mob.isPassenger()
                && mob.hasAttached(EMPTY) && HostControl.available(mob) && mob.getMainHandItem().is(Items.CROSSBOW),
                "Ripper destroyed the body or its gear");
        var loose=level.getEntitiesOfClass(Mob.class,mob.getBoundingBox().inflate(2),e->form(e)==LOOSE);
        h.assertTrue(loose.size()==1 && r.prey==loose.getFirst() && r.prey.getType()==mob.getType()
                && r.prey.getMainHandItem().isEmpty() && r.getAttached(WastesMobs.POSE)==Ripper.RAGE,
                "Claws failed to eject a single unarmed spirit and start a chase");
        var spirit=loose.getFirst();
        var start=spirit.position();
        for (int i=0;i<6;i++) { LooseSouls.tick(); r.customServerAiStep(level); }
        h.assertTrue(spirit.isAlive() && spirit.position().distanceToSqr(start)>1 && r.prey==spirit,
                "Spirit did not escape the initial strike");
        r.snapTo(spirit.position());
        for (int i=0;i<20 && spirit.isAlive();i++) r.customServerAiStep(level);
        h.assertTrue(spirit.isRemoved() && mob.hasAttached(EMPTY) && r.hasAttached(WastesMobs.FEEDING),
                "Hunter did not feed on the loose spirit");
        r.snapTo(pos);
        for (int i=0;i<45;i++) r.customServerAiStep(level);
        h.assertTrue(!undead.hasAttached(EMPTY) && r.getAttachedOrElse(WastesMobs.POSE,0)==Ripper.IDLE,
                "Ripper kept hunting an empty body or undead");
        var soul = h.spawn(WastesMobs.SOUL,1,2,1);
        soul.setNature(LostSouls.Nature.TIMID);
        LostSouls.invade(soul,undead);
        for (int i=0;i<24;i++) r.customServerAiStep(level);
        h.assertTrue(!Spirits.occupied(undead) && undead.isAlive() && r.prey instanceof LostSoul lost
                && lost.nature()==LostSouls.Nature.TIMID && r.getAttached(WastesMobs.POSE)==Ripper.RAGE,
                "Ripper failed to eject the occupying Lost Soul");
        r.prey.discard();
        r.discard();
        boat.discard();
        var p = SpiritTests.player(h,1.5);
        p.snapTo(pos);
        Spirits.separate(p,false);
        Spirits.enter(p,mob);
        h.assertTrue(form(p)==EQUIPPED && p.getMainHandItem().is(Items.CROSSBOW),"Vacant body could not be used");
        Spirits.exitHost(p);
        Spirits.disconnect(p);
        mob.discard();
        undead.discard();
        h.succeed();
    }

    @GameTest public void ripperConsumesLooseSpirit(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var pos = Vec3.atBottomCenterOf(arena(h).above(68));
        p.snapTo(pos.add(12,0,0));
        var cow = h.spawn(EntityTypes.COW,1,2,1);
        cow.snapTo(pos);
        h.assertTrue(LooseSouls.rip(cow,p),"Scythe failed");
        var soul = p.level().getEntitiesOfClass(Mob.class,cow.getBoundingBox(),e->form(e)==LOOSE).getFirst();
        var r = h.spawn(WastesMobs.RIPPER,1,2,1);
        r.snapTo(pos);
        r.tickCount = 10;
        r.customServerAiStep(p.level());
        LooseSouls.reclaim(cow);
        h.assertTrue(soul.isRemoved() && cow.hasAttached(EMPTY) && cow.isAlive(),"Consumed spirit came back");
        r.discard();
        cow.discard();
        h.succeed();
    }

    private static SpoulGhoul restingGhoul(GameTestHelper h, BlockPos bed) {
        var level = h.getLevel();
        level.setBlockAndUpdate(bed,Blocks.SOUL_SAND.defaultBlockState());
        var ghoul = h.spawn(WastesMobs.GHOUL,1,1,1);
        ghoul.snapTo(Vec3.atBottomCenterOf(bed).add(0,0.875,0));
        ghoul.setNoAi(false);
        ghoul.setOnGround(true);
        return ghoul;
    }

    private static SpoulGhoul reloadGhoul(GameTestHelper h, SpoulGhoul ghoul) {
        var level = h.getLevel();
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        ghoul.saveWithoutId(out);
        ghoul.discard();
        var copy = WastesMobs.GHOUL.create(level,EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        level.addFreshEntity(copy);
        return copy;
    }

    @GameTest public void sandAmbush(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var bed = arena(h).above(170);
        var ghoul = restingGhoul(h,bed);
        float height = ghoul.getBbHeight();
        for (int i=0;i<95;i++) ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getBbHeight()<height && !ghoul.buried(),"Ghoul skipped digging down");
        ghoul = reloadGhoul(h,ghoul);
        for (int i=0;i<40;i++) ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.buried() && ghoul.getBbHeight()<0.4 && !ghoul.isPushable(),"Ghoul didn't hide");
        ghoul = reloadGhoul(h,ghoul);
        p.snapTo(ghoul.position().add(5,0,0));
        ghoul.tickCount = 5;
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.buried(),"Buried Ghoul woke at pursuit range");
        p.snapTo(ghoul.position().add(1,0,0));
        float health = p.getHealth();
        for (int i=0;i<8;i++) ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getBbHeight()>0.4 && ghoul.getBbHeight()<height && p.getHealth()==health,
                "Ghoul attacked before surfacing or failed to rise");
        ghoul = reloadGhoul(h,ghoul);
        for (int i=0;i<8;i++) ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getBbHeight()==height && ghoul.isPushable() && p.getHealth()==health,
                "Reload interrupted emergence");
        ghoul.customServerAiStep(level);
        h.assertTrue(p.getHealth()<health && ghoul.getAttached(WastesMobs.POSE)==SpoulGhoul.GRAB,
                "Ghoul missed the grab after surfacing");
        SpoulGhoul.release(p);
        ghoul.discard();
        h.succeed();
    }

    @GameTest public void disturbBuriedGhoul(GameTestHelper h) {
        var level = h.getLevel();
        var bed = arena(h).above(177);
        var ghoul = restingGhoul(h,bed);
        float height = ghoul.getBbHeight();
        ghoul.finalizeSpawn(level,level.getCurrentDifficultyAt(bed),EntitySpawnReason.NATURAL,null);
        h.assertTrue(ghoul.buried(),"Wild Ghoul spawned exposed");
        level.setBlockAndUpdate(bed,SoulBlocks.SANDSTONE.defaultBlockState());
        for (int i=0;i<120;i++) ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getBbHeight()==height && ghoul.getAttached(WastesMobs.POSE)==SpoulGhoul.CRAWL,
                "Ghoul burrowed in stone");
        level.setBlockAndUpdate(bed,SoulBlocks.SAND.defaultBlockState());
        for (int i=0;i<13;i++) ghoul.customServerAiStep(level);
        float midway = ghoul.getBbHeight();
        h.assertTrue(midway<height && !ghoul.buried(),"Ghoul ignored Possessed Soul Sand");
        ghoul.hurtServer(level,ghoul.damageSources().generic(),1);
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getBbHeight()>midway && ghoul.getBbHeight()<height,
                "Damage didn't reverse a partial burial");
        for (int i=0;i<125;i++) ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.buried(),"Undisturbed Ghoul didn't rebury");
        LostSouls.invade(h.spawn(WastesMobs.SOUL,1,1,1),ghoul);
        h.assertTrue(ghoul.getBbHeight()==height && ghoul.isPushable(),"Possessed Ghoul stayed buried");
        ghoul.discard();
        h.succeed();
    }

    @GameTest public void buriedGraveAndPossession(GameTestHelper h) {
        var p = SpiritTests.player(h,1.5);
        var level = p.level();
        var bed = arena(h).above(191);
        var ghoul = restingGhoul(h,bed);
        float height = ghoul.getBbHeight();
        level.setBlockAndUpdate(bed.above(),SoulBlocks.BONES.defaultBlockState());
        ghoul.sleepInGrave();
        ghoul.tickCount = 5;
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.buried(),"Grave sleeper lay on top of the sand");
        level.removeBlock(bed.above(),false);
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.getAttached(WastesMobs.POSE)==SpoulGhoul.EMERGE,"Removing bones didn't wake Ghoul");
        for (int i=0;i<140;i++) ghoul.customServerAiStep(level);
        p.snapTo(ghoul.position().add(2,0,0));
        Spirits.separate(p,false);
        ghoul.customServerAiStep(level);
        h.assertTrue(ghoul.buried(),"A disembodied player woke the Ghoul");
        Spirits.enter(p,ghoul);
        h.assertTrue(p.getAttached(HOST)==WastesMobs.GHOUL && ghoul.getBbHeight()==height,
                "Player couldn't take control of buried Ghoul");
        Spirits.exitHost(p);
        h.assertTrue(ghoul.getAttached(WastesMobs.POSE)==SpoulGhoul.CRAWL && ghoul.isPushable(),
                "Abandoned body returned to the grave immediately");
        Spirits.disconnect(p);
        ghoul.discard();
        h.succeed();
    }

    @GameTest public void ghoulReturnsToNearbySand(GameTestHelper h) {
        var level = h.getLevel();
        var bed = arena(h).above(184);
        var ghoul = restingGhoul(h,bed);
        for (int x=1;x<=5;x++) level.setBlockAndUpdate(bed.east(x),SoulBlocks.SANDSTONE.defaultBlockState());
        ghoul.snapTo(Vec3.atBottomCenterOf(bed.east(4).above()));
        for (int i=0;i<230 && !ghoul.buried();i++) ghoul.tick();
        h.assertTrue(ghoul.buried() && ghoul.getOnPos().equals(bed)
                && ghoul.position().distanceToSqr(Vec3.atBottomCenterOf(bed).add(0,0.875,0))<0.01,
                "Ghoul couldn't crawl back to a nearby bed at "+bed+" from "+ghoul.position());
        ghoul.discard();
        h.succeed();
    }

    @GameTest public void ghoulPullsOverLedge(GameTestHelper h) {
        var level=h.getLevel();
        var step=arena(h).above(233);
        for (int x=-4;x<=6;x++) level.setBlockAndUpdate(step.east(x).below(x<0 ? 1 : 0),Blocks.STONE.defaultBlockState());
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(step.east(5).above()));
        var g=h.spawn(WastesMobs.GHOUL,1,1,1);
        g.snapTo(Vec3.atBottomCenterOf(step.west(3)));
        g.setOnGround(true);
        g.setNoAi(false);
        g.jumpFromGround();
        h.assertTrue(g.getDeltaMovement().y==0,"Ghoul used a standing jump");
        int rising=0;
        for (int i=0;i<88;i++) {
            double old=g.getY();
            g.tick();
            if (g.getY()>old+.001) rising++;
            h.assertTrue(g.getY()-old<.21 && g.getY()<=step.getY()+1.001 && level.noBlockCollision(g,g.getBoundingBox().deflate(.001)),
                    "Ghoul jumped, overshot or entered the step");
        }
        h.assertTrue(rising>=7 && g.getX()>step.getX() && g.getY()==step.getY()+1,"Failed to crawl up step at "+g.position());
        g.discard();
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.succeed();
    }

    @GameTest public void ghoulRespectsHeadroom(GameTestHelper h) {
        var level=h.getLevel();
        var at=arena(h).above(244);
        var g=h.spawn(WastesMobs.GHOUL,1,1,1);
        g.snapTo(Vec3.atBottomCenterOf(at));
        g.setOnGround(true);
        level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at.east(),Blocks.STONE.defaultBlockState());
        var east=new Vec3(.08,0,0);
        for (var obstruction:java.util.List.of(at.above(),at.east().above())) {
            level.setBlockAndUpdate(obstruction,Blocks.STONE.defaultBlockState());
            h.assertTrue(GhoulClimb.find(g,east)==null,"Ghoul started up an obstructed ledge");
            level.removeBlock(obstruction,false);
        }
        var pull=GhoulClimb.find(g,east);
        h.assertTrue(pull!=null,"Ghoul ignored open ledge");
        for (int i=0;i<9;i++) pull.pull(g);
        level.removeBlock(at.east(),false);
        h.assertTrue(!pull.pull(g),"Ghoul kept climbing after the step broke");
        g.discard();
        h.succeed();
    }

    @GameTest public void ghoulHoldsMovingPlayer(GameTestHelper h) {
        var level=h.getLevel();
        var at=arena(h).above(254);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(at));
        var g=h.spawn(WastesMobs.GHOUL,1,1,1);
        g.snapTo(p.position().add(1.4,0,0));
        g.setNoAi(false);
        g.customServerAiStep(level);
        h.assertTrue(g.held()==p && !g.isPushable() && !p.isVehicle(),"Missed grapple");
        var before=g.position().subtract(p.position());
        p.setPos(p.position().add(1,.4,1));
        p.setYBodyRot(p.yBodyRot+90);
        SpoulGhoul.checkGrip(p);
        var after=g.position().subtract(p.position());
        h.assertTrue(Math.abs(after.horizontalDistance()-.7)<.01 && Math.abs(after.horizontal().dot(before.horizontal()))<.01
                && Math.abs(after.y-before.y)<.01,"Clinging ghoul drifted as the player turned");
        g.kill(level);
        SpoulGhoul.checkGrip(p);
        h.assertTrue(!g.holding(),"Dead ghoul retained its grip");
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.succeed();
    }

    @GameTest public void ghoulStruggle(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        var floor = arena(h).above(34);
        for (int i = 0; i < 3; i++) p.level().setBlockAndUpdate(floor.below(i), Blocks.SOUL_SAND.defaultBlockState());
        var at = Vec3.atBottomCenterOf(floor).add(0, 0.875, 0);
        p.snapTo(at);
        var ghoul = h.spawn(WastesMobs.GHOUL, 1, 2, 1);
        ghoul.setPos(at.add(1, 0, 0));
        for (int i = 0; i < 55; i++) ghoul.customServerAiStep(p.level());
        h.assertTrue(p.getY() < at.y - 1.7 && p.getY() >= at.y - 2, "incorrect drag limit");
        ghoul.hurtServer(p.level(), p.damageSources().generic(), 1);
        for (int i = 0; i < 8; i++) {
            p.setLastClientInput(new Input(false, false, false, false, i % 2 == 0, false, false));
            ghoul.customServerAiStep(p.level());
            if (i < 6) h.assertTrue(p.getY() < at.y - 1, "released early");
        }
        h.assertTrue(p.position().distanceToSqr(at) < 0.001 && !ghoul.holding() && ghoul.getY()>=at.y,
                "jump taps did not free player and surface the ghoul");
        h.succeed();
    }

    @GameTest public void wildSouls(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        var pos = arena(h).above(60);
        p.snapTo(Vec3.atBottomCenterOf(pos));
        var soul = h.spawn(WastesMobs.SOUL, 2, 2, 1);
        soul.setPos(p.position().add(0, 1, 2));
        soul.setNature(LostSouls.Nature.TIMID);
        soul.customServerAiStep(p.level());
        h.assertTrue(soul.getDeltaMovement().z > 0 && soul.noPhysics, "timid soul didn't flee");
        soul.discard();
        var angry = h.spawn(WastesMobs.SOUL, 2, 2, 1);
        angry.setNature(LostSouls.Nature.ANGRY);
        angry.setPos(p.position().add(0, 1, 2));
        for (int i = 0; i < 10; i++) angry.customServerAiStep(p.level());
        h.assertTrue(angry.isInvisible(), "angry soul didn't disappear");
        for (int i = 0; i < 13; i++) angry.customServerAiStep(p.level());
        h.assertTrue(!angry.isInvisible() && angry.getAttached(WastesMobs.POSE) == LostSoul.SCARE, "no scare");
        var second = h.spawn(WastesMobs.SOUL, 2, 2, 1);
        second.setNature(LostSouls.Nature.ANGRY);
        second.setPos(angry.position());
        second.customServerAiStep(p.level());
        h.assertTrue(second.getAttached(WastesMobs.POSE) == LostSouls.Nature.ANGRY.ordinal()
                && p.getAttached(LostSoul.SCARED_UNTIL) == p.level().getGameTime() + 6000, "scare cooldown not shared");
        h.succeed();
    }

    @GameTest public void guideAndPredator(GameTestHelper h) {
        var p = SpiritTests.player(h, 1.5);
        var pos = arena(h).above(88);
        p.snapTo(Vec3.atBottomCenterOf(pos));
        var treasure = pos.east(5).below(2);
        Ruins.chest(p.level(), treasure, Ruins.REMAINS, 52);
        p.level().setBlockAndUpdate(treasure.above(), Blocks.SOUL_SAND.defaultBlockState());
        var soul = h.spawn(WastesMobs.SOUL, 2, 2, 1);
        soul.setPos(p.position().add(0, 1, 0));
        soul.setNature(LostSouls.Nature.KIND);
        for (int i = 0; i < 12; i++) soul.customServerAiStep(p.level());
        h.assertTrue(soul.blockPosition().getX() == treasure.getX(), "guide didn't reach buried loot");
        p.setShiftKeyDown(true);
        var ripper = h.spawn(WastesMobs.RIPPER, 1, 2, 1);
        ripper.setPos(soul.position().add(0, 0, 1.5));
        ripper.tickCount = 10;
        ripper.customServerAiStep(p.level());
        h.assertTrue(soul.isRemoved() && !ghost(p), "Ripper failed to consume a soul");
        h.succeed();
    }

    @GameTest public void detachedFruit(GameTestHelper h) {
        var support = arena(h).above(52);
        var level = h.getLevel();
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(support.above(), SoulBlocks.FRUIT.defaultBlockState().setValue(SpoulVine.Fruit.SIDE, 1));
        level.removeBlock(support, false);
        h.succeedWhen(() -> {
            var fruit = level.getBlockState(support.above());
            h.assertTrue(fruit.is(SoulBlocks.FRUIT) && fruit.getValue(SpoulVine.Fruit.SIDE) == 0
                    && fruit.getValue(SpoulVine.Fruit.BOB) > 0 && fruit.getLightEmission() == 13, "fruit didn't hover");
        });
    }

    @GameTest public void physicalRipperCounters(GameTestHelper h) {
        var level=h.getLevel();
        var pos=Vec3.atBottomCenterOf(arena(h).above(189));
        for (int kind=0;kind<4;kind++) {
            Ripper r=kind==3 ? h.spawn(WastesMobs.REGENT,1,2,1) : h.spawn(WastesMobs.RIPPER,1,2,1);
            r.snapTo(pos);
            r.setNoAi(false);
            if (kind==1) r.guard(r.blockPosition(),java.util.List.of(r.blockPosition()));
            if (kind==2) r.noble(r.blockPosition(),r.blockPosition());
            if (r instanceof Regent regent) regent.bind(r.blockPosition().below(2));
            var z=h.spawn(EntityTypes.ZOMBIE,1,2,1);
            z.snapTo(pos.add(0,0,2));
            h.assertTrue(!r.sees(z),"Passerby treated as an attacker");
            var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.TRIGGERED);
            h.assertTrue(r.hurtServer(level,kind==1 ? z.damageSources().arrow(arrow,z) : z.damageSources().mobAttack(z),1),
                    "Could not provoke "+kind);
            float hp=z.getHealth();
            for (int i=1;i<=38;i++) {
                r.customServerAiStep(level);
                if (i==13 && kind!=3) {
                    h.assertTrue(z.getHealth()<hp && !z.hasAttached(EMPTY),"Missing physical counter "+kind);
                    hp=z.getHealth();
                    z.damageCooldownTime=0;
                }
            }
            h.assertTrue(z.getHealth()<hp && !z.hasAttached(EMPTY),"Missing follow-up on undead "+kind);
            z.discard();
            r.discard();
        }
        h.succeed();
    }
}
