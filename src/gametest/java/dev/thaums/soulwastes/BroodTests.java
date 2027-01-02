package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class BroodTests {
    private static BlockPos stage(GameTestHelper h,int y) {
        return ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(y);
    }

    @GameTest public void dethroneTheQueen(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var advancement=level.getServer().getAdvancements().get(SoulWastes.id("nether/dethrone_the_queen"));
        h.assertTrue(advancement!=null,"Missing Queen challenge");
        var at=Vec3.atBottomCenterOf(stage(h,221));
        p.snapTo(at.add(0,0,3));
        var hit=p.damageSources().playerAttack(p);
        var guard=h.spawn(WastesMobs.RIPPER,1,2,2);
        guard.hurtServer(level,hit,1000);
        h.assertTrue(!p.getAdvancements().getOrStartProgress(advancement).isDone(),"Ordinary Ripper awarded the challenge");
        var q=h.spawn(WastesMobs.QUEEN,2,2,2);
        q.snapTo(at);
        q.hurtServer(level,hit,1000);
        h.assertTrue(q.isDeadOrDying() && p.getAdvancements().getOrStartProgress(advancement).isDone(),
                "Killing the Queen missed her advancement");
        checkQueenBurst(h,q,1500);
        h.assertTrue(p.getEquipmentSlotForItem(new ItemStack(Regalia.QUEEN_CROWN))==EquipmentSlot.HEAD,"Wrong crown slot");
        h.assertTrue(p.getEquipmentSlotForItem(new ItemStack(Regalia.QUEEN_MANTLE))==EquipmentSlot.CHEST,"Wrong mantle slot");
        h.succeed();
    }

    @GameTest public void queenRewardsSurviveReload(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var q=h.spawn(WastesMobs.QUEEN,2,2,2);
        q.snapTo(Vec3.atBottomCenterOf(stage(h,228)));
        q.hurtServer(level,p.damageSources().playerAttack(p),1000);
        for (int i=0;i<QueenEffects.FLARE;i++) q.tickDeath();
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        q.saveWithoutId(data);
        q.discard();
        var loaded=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        level.addFreshEntity(loaded);
        h.assertTrue(loaded.deathTime==QueenEffects.FLARE,"Reload restarted Queen death");
        checkQueenBurst(h,loaded,1500);
        h.succeed();
    }

    @GameTest public void queenDeathWithoutPlayerCredit(GameTestHelper h) {
        var q=h.spawn(WastesMobs.QUEEN,2,2,2);
        q.snapTo(Vec3.atBottomCenterOf(stage(h,230)));
        q.hurtServer(h.getLevel(),q.damageSources().generic(),1000);
        checkQueenBurst(h,q,0);
        h.succeed();
    }

    private static void checkQueenBurst(GameTestHelper h,RipperQueen q,int expectedXp) {
        var level=h.getLevel();
        var area=new AABB(q.position(),q.position()).inflate(5);
        for (int age=q.deathTime;age<QueenEffects.BURST;age++) {
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,area).isEmpty(),"Queen loot before burst at "+age);
            h.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class,area).isEmpty(),"Queen XP before burst at "+age);
            q.tickDeath();
        }
        var center=q.position().add(0,QueenEffects.BURST_HEIGHT,0);
        var drops=level.getEntitiesOfClass(ItemEntity.class,area);
        h.assertTrue(drops.size()==2 && drops.stream().allMatch(e->e.position().closerThan(center,.01)),
                "Regalia missing from Queen explosion");
        int xp=queenXp(level,area);
        h.assertTrue(xp==expectedXp,"Expected "+expectedXp+" Queen XP on burst tick, got "+xp);
        for (int i=QueenEffects.BURST;i<QueenEffects.END;i++) q.tickDeath();
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,area).size()==2 && queenXp(level,area)==expectedXp,
                "Queen rewards changed on removal");
        for (var piece : java.util.List.of(Regalia.QUEEN_CROWN,Regalia.QUEEN_MANTLE)) {
            int amount=drops.stream().map(e->e.getItem()).filter(s->s.is(piece)).mapToInt(ItemStack::getCount).sum();
            h.assertTrue(amount==1,"Expected one "+piece+" but found "+amount);
        }
        // Adjacent test sites can share a chunk centre and overlapping loot checks.
        // Leave the site empty after all reward and duplication checks have passed.
        for (var drop : drops) drop.discard();
        for (var orb : level.getEntitiesOfClass(ExperienceOrb.class,area)) orb.discard();
    }

    private static int queenXp(ServerLevel level,AABB area) {
        int xp=0;
        for (var orb : level.getEntitiesOfClass(ExperienceOrb.class,area)) {
            var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            orb.saveWithoutId(data);
            xp+=orb.getValue()*data.buildResult().getIntOr("Count",1);
        }
        return xp;
    }

    @GameTest public void queenRespectsMobDrops(GameTestHelper h) {
        var level=h.getLevel();
        var rules=level.getGameRules();
        var p=SpiritTests.player(h,1.5);
        var q=h.spawn(WastesMobs.QUEEN,2,2,2);
        q.snapTo(Vec3.atBottomCenterOf(stage(h,232)));
        boolean enabled=rules.get(GameRules.MOB_DROPS);
        try {
            rules.set(GameRules.MOB_DROPS,false,level.getServer());
            q.hurtServer(level,p.damageSources().playerAttack(p),1000);
        } finally {
            rules.set(GameRules.MOB_DROPS,enabled,level.getServer());
        }
        h.assertTrue(q.isDeadOrDying(),"Queen survived the killing blow");
        for (int i=0;i<QueenEffects.END;i++) q.tickDeath();
        var area=new AABB(q.position(),q.position()).inflate(5);
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,area).isEmpty() && queenXp(level,area)==0,
                "Re-enabling mob drops after the kill created Queen rewards");
        h.succeed();
    }

    @GameTest public void wardBoundaries(GameTestHelper h) {
        var q=h.spawn(WastesMobs.QUEEN,2,2,2);
        var p=stage(h,240);
        q.snapTo(p.above(2),0,0);
        h.assertTrue(!q.inWard(p),"Unbound Queen started music");
        q.bind(p,QueenChamber.HEIGHT,true);
        q.snapTo(p.offset(28,8,-28),0,0);
        for (var v:QueenWing.Vault.SANCTUM) {
            h.assertTrue(q.inWard(p.offset(v.x,0,v.z)) && q.inWard(p.offset(v.x,18,v.z)),"Lost room "+v);
            for (var next:v.exits()) {
                var mid=p.offset((v.x+next.x)/2,v.passage(next)+2,(v.z+next.z)/2);
                h.assertTrue(q.inWard(mid) && !q.inWard(mid.above(12)),"Wrong tunnel height "+v+" / "+next);
            }
        }
        h.assertTrue(!q.inWard(p.offset(14,5,14)) && !q.inWard(p.offset(0,5,45))
                && !q.inWard(p.above(23)),"Music outside the ward");
        q.discard();
        h.succeed();
    }

    @GameTest public void olderWardBoundaries(GameTestHelper h) {
        var q=h.spawn(WastesMobs.QUEEN,2,2,2);
        var p=stage(h,225);
        q.snapTo(p.above(2),0,0);
        for (int height:new int[]{QueenChamber.LEGACY,QueenChamber.SINGLE}) {
            q.bind(p.below(6),height);
            h.assertTrue(q.inWard(p.offset(7,height-1,7)) && !q.inWard(p.above(height))
                    && !q.inWard(p.east(8).above()) && !q.inWard(p),"Wrong single-room bounds");
        }
        q.bind(p.below(6),QueenChamber.HEIGHT);
        var annex=p.east(QueenWing.WIDTH).north(QueenWing.DEPTH);
        h.assertTrue(q.inWard(annex.below(7)) && !q.inWard(annex.below(8))
                && !q.inWard(p.below()) && q.ward().nearby(annex.north(31)),"Wrong sunken annex bounds");
        q.discard();
        h.succeed();
    }

    @GameTest public void sentryExploresBelowCeiling(GameTestHelper h) {
        var level=h.getLevel();
        var p=stage(h,288);
        for (var b:BlockPos.betweenClosed(p.offset(-2,0,-7),p.offset(2,8,7))) {
            var d=b.subtract(p);
            if (Math.abs(d.getX())==2 || Math.abs(d.getZ())==7 || d.getY()==0 || d.getY()==8)
                level.setBlock(b,Blocks.NETHER_BRICKS.defaultBlockState(),2);
        }
        var larva=h.spawn(WastesMobs.LARVA,1,2,1);
        larva.snapTo(Vec3.atBottomCenterOf(p).add(0,7.6,0));
        larva.getRandom().setSeed(91);
        double min=0,max=0;
        int high=0;
        for (int i=0;i<300;i++) {
            larva.tickCount++;
            larva.customServerAiStep(level);
            larva.move(MoverType.SELF,larva.getDeltaMovement());
            min=Math.min(min,larva.getZ()-p.getZ());
            max=Math.max(max,larva.getZ()-p.getZ());
            if (i>100 && larva.getY()>p.getY()+5) high++;
        }
        h.assertTrue(max-min>8 && high<20,"Sentry missed hall "+min+".."+max+" high "+high);
        larva.discard();
        h.succeed();
    }

    static void rescue(GameTestHelper h,BlockPos base,DeepPlan plan,Ripper guard) {
        var level=h.getLevel();
        var entrance=base.offset(QueenChamber.landing(plan));
        var nest=entrance.offset(QueenChamber.OFFSET,2,0);
        var queens=level.getEntitiesOfClass(RipperQueen.class,new AABB(nest).inflate(5));
        h.assertTrue(queens.size()==1 && queens.getFirst().blockPosition().equals(nest),"Missing queen in separate wing");
        h.assertTrue(level.isEmptyBlock(nest.above(11)) &&
                level.getBlockState(nest.above(QueenChamber.HEIGHT-2)).is(SoulBlocks.WARD_STONE),
                "Missing high vault or room for flight");
        var husks=level.getEntitiesOfClass(Mob.class,new AABB(nest).inflate(7),e->e.hasAttached(SoulWastes.EMPTY));
        h.assertTrue(husks.size()==2 && husks.stream().allMatch(SoulLarva::vessel),"Missing empty sentinels");
        var gate=entrance.offset(9,3,1);
        var state=level.getBlockState(gate);
        var hit=new BlockHitResult(Vec3.atCenterOf(gate),Direction.WEST,gate,false);
        var p=SpiritTests.player(h,2);
        state.useWithoutItem(level,p,hit);
        h.assertTrue(level.getBlockState(gate).getValue(CryptWard.ROYAL),"Opened seal with an empty hand");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Regalia.SEAL));
        state.useItemOn(p.getOffhandItem(),level,p,InteractionHand.OFF_HAND,hit);
        h.assertTrue(p.getOffhandItem().isEmpty(),"Queen's seal did not consume the offhand key");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Regalia.SEAL));
        state.useWithoutItem(level,p,hit);
        h.assertTrue(p.getMainHandItem().is(Regalia.SEAL),"A stale second click consumed another key");
        for (int z=-1;z<=1;z++) for (int y=1;y<=3;y++)
            h.assertTrue(level.isEmptyBlock(entrance.offset(9,y,z)),"Blocked royal ward");
        var queen=queens.getFirst();
        queen.customServerAiStep(level);
        guard.snapTo(Vec3.atBottomCenterOf(base.offset(plan.west,plan.decks[plan.decks.length-1]+1,plan.north)));
        queen.hurtServer(level,queen.damageSources().generic(),1);
        h.assertTrue(guard.alarm!=null && guard.alarm.kind==RipperAlarm.Kind.BROOD,"Far patrol missed distress call");
        for (int tick=0;tick<1800 && guard.investigating() && guard.distanceToSqr(queen)>36;tick++) {
            guard.customServerAiStep(level);
            guard.move(MoverType.SELF,guard.getDeltaMovement());
        }
        h.assertTrue(guard.distanceToSqr(queen)<=36,"Relief stopped at "+guard.position()+" en route to "+nest+" on "+plan.decks.length+" floors");
    }

    private static RipperQueen mother(ServerLevel level,BlockPos spot) {
        var q=WastesMobs.QUEEN.create(level,EntitySpawnReason.TRIGGERED);
        q.snapTo(spot,0,0);
        level.addFreshEntity(q);
        q.customServerAiStep(level);
        return q;
    }

    @GameTest public void stableBrood(GameTestHelper h) {
        var level=h.getLevel();
        var queen=mother(level,stage(h,262));
        var slots=new java.util.HashSet<Integer>();
        for (var rider : queen.getPassengers()) {
            int slot=rider.getAttachedOrElse(WastesMobs.BROOD_SLOT,-1);
            h.assertTrue(slot>=0 && slot<RipperQueen.CLUTCH && slots.add(slot),"Missing or shared patch");
        }
        var survivor=queen.getPassengers().getLast();
        var before=queen.grip(survivor,0,1);
        var first=queen.getPassengers().getFirst();
        first.stopRiding();
        h.assertTrue(queen.grip(survivor,0,1).equals(before),"Survivor jumped when a neighbour left");
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        survivor.saveWithoutId(data);
        survivor.discard();
        var loaded=WastesMobs.LARVA.create(level,EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        loaded.startRiding(queen,true,false);
        h.assertTrue(loaded.getVehicle()==queen && queen.grip(loaded,0,1).equals(before),"Reload reassigned a free patch");
        h.succeed();
    }

    @GameTest public void legacyBrood(GameTestHelper h) {
        var level=h.getLevel();
        var queen=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
        queen.snapTo(stage(h,260),0,0);
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        queen.saveWithoutId(data);
        var old=data.buildResult();
        old.remove("ClutchSize");
        old.putBoolean("Hatched",true);
        queen.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),old));
        level.addFreshEntity(queen);
        for (int i=0;i<4;i++) SoulLarva.spawn(level,queen.position(),queen.getUUID(),queen);
        queen.customServerAiStep(level);
        h.assertTrue(queen.getPassengers().size()==16,"Upgrade replaced two lost larvae or missed new ones");
        queen.getPassengers().getFirst().discard();
        queen.customServerAiStep(level);
        h.assertTrue(queen.getPassengers().size()==15,"Brood replenished after loss");
        h.succeed();
    }

    @GameTest public void spiritMelee(GameTestHelper h) {
        var level=h.getLevel();
        var attack=net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.invoker();
        for (boolean finalFlight:new boolean[]{false,true}) {
            var p=SpiritTests.player(h,1);
            p.snapTo(Vec3.atBottomCenterOf(stage(h,finalFlight ? 171 : 161)));
            h.assertTrue(Spirits.separate(p,finalFlight),"Unable to enter spirit form");
            for (var type:java.util.List.of(WastesMobs.SOUL,WastesMobs.LARVA)) {
                var target=h.spawn(type,2,2,1);
                target.snapTo(p.getEyePosition().add(0,-.15,1.7));
                var result=attack.interact(p,level,InteractionHand.MAIN_HAND,target,null);
                h.assertTrue(result==net.minecraft.world.InteractionResult.PASS,"Spectral punch was intercepted");
                float hp=target.getHealth();
                p.attack(target);
                h.assertTrue(target.isAlive() && target.getHealth()<hp,"No direct spirit damage to "+type);
                target.discard();
            }
            var cow=h.spawn(EntityTypes.COW,2,2,1);
            h.assertTrue(attack.interact(p,level,InteractionHand.MAIN_HAND,cow,null)
                    ==net.minecraft.world.InteractionResult.SUCCESS && cow.getHealth()==cow.getMaxHealth(),
                    "Spirit swing reached a physical animal");
            cow.discard();
            Spirits.disconnect(p);
            p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        }
        h.succeed();
    }

    @GameTest public void spectralDamage(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1);
        var mob=h.spawn(EntityTypes.ZOMBIE,3,2,1);
        var damage=level.damageSources();
        var enchants=level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var sword=new ItemStack(Items.IRON_SWORD);
        var bow=new ItemStack(Items.BOW);
        var trident=new ItemStack(Items.TRIDENT);
        sword.enchant(enchants.getOrThrow(Enchantments.SHARPNESS),1);
        bow.enchant(enchants.getOrThrow(Enchantments.POWER),1);
        trident.enchant(enchants.getOrThrow(Enchantments.LOYALTY),1);
        for (var type : java.util.List.of(WastesMobs.LARVA,WastesMobs.SOUL)) {
            var soul=h.spawn(type,2,2,1);
            float hp=soul.getHealth();
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            soul.hurtServer(level,damage.playerAttack(p),20);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_SWORD));
            soul.hurtServer(level,damage.playerAttack(p),20);
            soul.hurtServer(level,damage.mobAttack(mob),20);
            var plain=new Arrow(level,p,new ItemStack(Items.ARROW),new ItemStack(Items.BOW));
            p.setItemInHand(InteractionHand.MAIN_HAND,sword);
            soul.hurtServer(level,damage.arrow(plain,p),20);
            soul.hurtServer(level,damage.explosion(p,p),20);
            soul.hurtServer(level,damage.trident(new ThrownTrident(level,p,new ItemStack(Items.TRIDENT)),p),20);
            h.assertTrue(soul.isAlive() && soul.getHealth()==hp,"Physical hit damaged "+type);
            soul.hurtServer(level,damage.playerAttack(p),1);
            h.assertTrue(soul.getHealth()==hp-1,"Enchanted sword did not hit "+type);
            p.setItemInHand(InteractionHand.MAIN_HAND,bow);
            var arrow=new Arrow(level,p,new ItemStack(Items.ARROW),bow);
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            for (var source : java.util.List.of(damage.arrow(arrow,p),damage.trident(new ThrownTrident(level,p,trident),p),
                    damage.magic(),damage.indirectMagic(p,p),damage.wither(),damage.sonicBoom(mob))) {
                // Independent victims keep the previous hit's cooldown out of this check.
                var target=h.spawn(type,2,2,1);
                target.hurtServer(level,source,1);
                h.assertTrue(target.getHealth()==hp-1,source+" did not hit "+type);
            }
            for (var scythe : java.util.List.of(SoulWastes.SCYTHE,Regalia.SCYTHE)) {
                var target=h.spawn(type,2,2,1);
                var stack=new ItemStack(scythe);
                p.setItemInHand(InteractionHand.MAIN_HAND,stack);
                for (int i=0;i<4;i++) scythe.hurtEnemy(stack,mob,p);
                target.hurtServer(level,damage.playerAttack(p),10);
                h.assertTrue(!target.isAlive() && !target.hasAttached(SoulWastes.EMPTY)
                        && SoulScythe.charged(p),"Scythe extracted a second soul or failed to hit "+type);
            }
        }
        h.succeed();
    }

    @GameTest public void eggScatter(GameTestHelper h) {
        for (var face : Direction.values()) {
            var normal=Vec3.atLowerCornerOf(face.getStep());
            var sizes=new java.util.HashSet<Float>();
            var angles=new java.util.HashSet<Float>();
            double drift=0;
            for (int y=-32;y<96;y++) {
                var pos=new BlockPos(-111,y,29);
                var pose=EggPose.at(pos,face);
                h.assertTrue(pose.equals(EggPose.at(pos.immutable(),face)),"Pose changed when queried again");
                sizes.add(pose.scale());
                angles.add(pose.angle());
                var bounds=pose.shell().bounds();
                var offset=pose.anchor().subtract(new Vec3(.5,.5,.5).relative(face,-.5));
                h.assertTrue(Math.abs(offset.dot(normal))<1e-6,"Detached web "+face);
                drift=Math.max(drift,offset.length());
                h.assertTrue(bounds.minX>=0 && bounds.minY>=0 && bounds.minZ>=0
                        && bounds.maxX<=1 && bounds.maxY<=1 && bounds.maxZ<=1,"Shell left cell "+face);
                var middle=pose.anchor().relative(face,pose.scale()*6/16);
                h.assertTrue(bounds.getCenter().distanceToSqr(middle)<1e-6,"Misaligned egg "+face);
            }
            h.assertTrue(sizes.size()>40 && angles.size()>40 && drift>.18,"Repetitive poses on "+face);
        }
        h.succeed();
    }

    @GameTest public void phantasmalEggs(GameTestHelper h) {
        var level=h.getLevel();
        var player=SpiritTests.player(h,1);
        // Keep the hatch count inside the test's ticking chunk. Use another
        // height so the nearby Queen and her passengers cannot enter it.
        var support=stage(h,67);
        level.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        var egg=SoulBlocks.EGG;
        for (var face : Direction.values()) {
            var pos=support.relative(face);
            var item=new ItemStack(egg);
            player.setItemInHand(InteractionHand.MAIN_HAND,item);
            var hit=new BlockHitResult(Vec3.atCenterOf(support).relative(face,.5),face,support,false);
            item.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
            var state=level.getBlockState(pos);
            h.assertTrue(state==egg.facing(face) && state.canSurvive(level,pos),"Wrong attachment "+face);
            var shape=state.getShape(level,pos).bounds();
            var pose=EggPose.at(pos,face);
            var middle=pose.anchor().relative(face,pose.scale()*6/16);
            h.assertTrue(shape.getCenter().distanceToSqr(middle)<1e-6,"Wrong shell orientation "+face);
        }
        var pos=support.above();
        var state=level.getBlockState(pos);
        var area=new AABB(support).inflate(3);
        var shell=state.getShape(level,pos).bounds().move(pos);
        var at=shell.getCenter().with(Direction.Axis.Y,pos.getY());
        var guard=h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.snapTo(at);
        guard.applyEffectsFromBlocks(at.add(0,0,.1),at);
        var edge=at.with(Direction.Axis.X,at.x>pos.getX()+.5 ? shell.minX-.32 : shell.maxX+.32);
        player.snapTo(edge);
        player.applyEffectsFromBlocks(edge.add(0,0,.1),edge);
        h.assertTrue(level.getBlockState(pos)==state,"Patrol or empty corner hatched the egg");
        player.snapTo(at);
        player.applyEffectsFromBlocks(edge,at);
        h.assertTrue(level.isEmptyBlock(pos),"Walking through an egg did not burst it");
        h.assertTrue(level.getEntitiesOfClass(SoulLarva.class,area).size()==1,"Contact did not hatch exactly one larva");
        state.attack(level,pos,player);
        h.assertTrue(level.getEntitiesOfClass(SoulLarva.class,area).size()==1,"Stale hit duplicated the larva");
        var wall=support.west();
        level.getBlockState(wall).attack(level,wall,player);
        h.assertTrue(level.isEmptyBlock(wall) && level.getEntitiesOfClass(SoulLarva.class,area).size()==2,
                "First hit did not burst a wall egg");
        var ceiling=support.below();
        var arrow=new Arrow(level,player,new ItemStack(Items.ARROW),new ItemStack(Items.BOW));
        arrow.snapTo(EggPose.at(ceiling,Direction.DOWN).center(ceiling).add(0,-1,0));
        arrow.setDeltaMovement(0,1.4,0);
        level.addFreshEntity(arrow);
        arrow.tick();
        h.assertTrue(level.isEmptyBlock(ceiling) && level.getEntitiesOfClass(SoulLarva.class,area).size()==3,
                "Player arrow missed ceiling egg");
        level.removeBlock(support,false);
        h.assertTrue(level.isEmptyBlock(support.north()) && level.getEntitiesOfClass(SoulLarva.class,area).size()==3,
                "Lost attachment hatched or left a floating egg");
        h.succeed();
    }

    @GameTest public void tendClutch(GameTestHelper h) {
        var level=h.getLevel();
        var home=stage(h,194).west(2);
        var pos=home.east(7).above(2);
        level.setBlockAndUpdate(pos.east(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos,SoulBlocks.EGG.facing(Direction.WEST));
        var q=mother(level,home);
        for (int i=0;i<90;i++) q.customServerAiStep(level);
        h.assertTrue(level.getBlockState(pos).is(SoulBlocks.EGG),"Idle Queen consumed a clutch");
        q.hurtServer(level,q.damageSources().generic(),1);
        int ticks=0;
        while (ticks<95 && !level.isEmptyBlock(pos)) {
            q.customServerAiStep(level);
            q.move(MoverType.SELF,q.getDeltaMovement());
            ticks++;
        }
        h.assertTrue(ticks>=16 && ticks<95 && q.getBoundingBox().getCenter().distanceTo(Vec3.atCenterOf(pos))<3,
                "Queen failed to reach and tend the egg, position "+q.position());
        var eggs=level.getEntitiesOfClass(SoulLarva.class,new AABB(pos).inflate(1));
        h.assertTrue(eggs.size()==1 && !eggs.getFirst().isPassenger(),"Missing loose hatchling");
        var larva=eggs.getFirst();
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        larva.saveWithoutId(data);
        h.assertTrue(data.buildResult().contains("Mother"),"Hatchling did not inherit the Queen");

        // A fresh egg in the same spot must survive the cooldown, even
        // if the chunk reloads immediately after the first one bursts.
        level.setBlockAndUpdate(pos,SoulBlocks.EGG.facing(Direction.WEST));
        var saved=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        q.saveWithoutId(saved);
        q.discard();
        q=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
        q.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
        level.addFreshEntity(q);
        for (int i=0;i<90;i++) q.customServerAiStep(level);
        h.assertTrue(level.getBlockState(pos).is(SoulBlocks.EGG),"Reload bypassed hatching cooldown");
        h.succeed();
    }

    @GameTest public void broodCircuit(GameTestHelper h) {
        var level=h.getLevel();
        var plan=new DeepPlan(7,3);
        var nest=stage(h,225).north(64);
        var base=nest.subtract(QueenChamber.landing(plan)).offset(-QueenChamber.OFFSET,-2,0);
        // Other brood tests can leave live Queens within the search volume.
        // Count only new arrivals across all clips, including the far vaults.
        var wing=new AABB(nest).inflate(45);
        var existing=level.getEntitiesOfClass(RipperQueen.class,wing);
        // Generate from disjoint chunk clips, starting at the far end.
        for (int x=3;x>=-1;x--) for (int z=-3;z<=1;z++) {
            var corner=nest.offset(16*x-8,-12,16*z-8);
            var box=BoundingBox.fromCorners(corner,corner.offset(15,36,15));
            QueenChamber.build(new RuinBuilder(level,box,base,7),plan,QueenChamber.HEIGHT);
        }
        // Assume every ordinary block has been mined out. The royal ward
        // and its lining must still form a continuous shell, even at joins.
        var inside=new java.util.HashSet<BlockPos>();
        var queue=new java.util.ArrayDeque<BlockPos>();
        queue.add(nest);
        var bounds=BoundingBox.fromCorners(nest.offset(-12,-11,-47),nest.offset(43,18,11));
        while (!queue.isEmpty()) {
            var pos=queue.removeFirst();
            if (!bounds.isInside(pos)) h.fail("Gap in royal lining at "+pos);
            for (var d : Direction.values()) {
                var neighbour=pos.relative(d);
                if (inside.add(neighbour) && !CryptWard.protectedBlock(level.getBlockState(neighbour)))
                    queue.add(neighbour);
            }
        }
        for (var v : QueenWing.Vault.RING) {
            var center=nest.offset(v.x,0,v.z);
            var faces=java.util.EnumSet.noneOf(Direction.class);
            int count=0;
            for (var pos : BlockPos.betweenClosed(center.offset(-9,-10,-9),center.offset(9,17,9))) {
                var state=level.getBlockState(pos);
                if (!state.is(SoulBlocks.EGG)) continue;
                h.assertTrue(state.canSurvive(level,pos),"Unsupported egg in "+v+" at "+pos.subtract(center));
                faces.add(state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING));
                count++;
            }
            h.assertTrue(count>=65 && faces.contains(Direction.UP) && faces.contains(Direction.DOWN) && faces.size()>=4,
                    "Missing clutches on floor, walls or ceiling of "+v+" ("+count+" eggs)");
        }
        var queens=level.getEntitiesOfClass(RipperQueen.class,wing,q->!existing.contains(q));
        h.assertTrue(queens.size()==1 && queens.getFirst().blockPosition().equals(nest),
                "Expected one new Queen at "+nest+", found "+queens);
        var queen=queens.getFirst();
        var home=queen.position();
        queen.customServerAiStep(level);
        var larva=(SoulLarva)queen.getPassengers().getFirst();
        larva.launch();
        var p=SpiritTests.player(h,1);
        for (var v : QueenWing.Vault.RING) {
            var next=v.next();
            var lane=v.lane(home,next);
            var end=next.lane(home,v);
            // Check the usable width, not just the centre line of the tunnel.
            var axis=v.x==next.x ? new Vec3(1,0,0) : new Vec3(0,0,1);
            var middle=lane.lerp(end,.5);
            for (int side=-4;side<=4;side++) for (int y=-2;y<=5;y++)
                h.assertTrue(level.isEmptyBlock(BlockPos.containing(middle.add(axis.scale(side)).add(0,y,0))),
                        "Narrow passage at "+v);
            var behind=v.lane(home,v.previous()).lerp(v.previous().lane(home,v),.18);
            p.snapTo(behind);
            queen.setInvulnerableTime(0);
            h.assertTrue(queen.hurtServer(level,queen.damageSources().playerAttack(p),1),"Hit ignored");
            boolean crossed=false;
            for (int tick=0;tick<270;tick++) {
                queen.customServerAiStep(level);
                queen.move(MoverType.SELF,queen.getDeltaMovement());
                h.assertTrue(level.noCollision(queen,queen.getBoundingBox()),"Clipped a rib at "+queen.position());
                if (!crossed && queen.distanceToSqr(middle)<1) {
                    crossed=true;
                    var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                    queen.saveWithoutId(data);
                    queen.discard();
                    queen=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
                    queen.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
                    level.addFreshEntity(queen);
                }
            }
            h.assertTrue(crossed && queen.position().subtract(end).horizontalDistance()<6,
                    "Failed to flee from "+v+" to "+next+" at "+queen.position()+" near "+home);
            if (v==QueenWing.Vault.NURSERY) {
                // One straggler waits until the Queen is beyond the old follow radius.
                for (int tick=0;tick<210 && !larva.isPassenger();tick++) {
                    larva.customServerAiStep(level);
                    if (!larva.isPassenger()) larva.move(MoverType.SELF,larva.getDeltaMovement());
                }
                h.assertTrue(larva.getVehicle()==queen,"Brood left behind at "+larva.position());
            }
        }
        // A block placed across the preferred lane should send her back
        // round the circuit in the opposite direction.
        var entry=QueenWing.Vault.NURSERY;
        level.setBlockAndUpdate(nest.offset(QueenWing.WIDTH/2,2,0),SoulBlocks.CUT.defaultBlockState());
        p.snapTo(home.add(-6,0,0));
        queen.setInvulnerableTime(0);
        queen.hurtServer(level,queen.damageSources().playerAttack(p),1);
        for (int tick=0;tick<220;tick++) {
            queen.customServerAiStep(level);
            queen.move(MoverType.SELF,queen.getDeltaMovement());
        }
        h.assertTrue(queen.position().subtract(entry.previous().center(home)).horizontalDistance()<6,
                "Queen ignored the free exit at "+queen.position());
        h.succeed();
    }

    @GameTest public void queenFlight(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,280);
        var q=mother(level,spot);
        var home=q.position();
        double height=0, span=0;
        for (int i=0;i<300;i++) {
            q.customServerAiStep(level);
            q.move(MoverType.SELF,q.getDeltaMovement());
            q.flight.tickQueen(q.position(),q.getYRot(),Ripper.IDLE);
            height=Math.max(height,q.getY()-home.y);
            span=Math.max(span,q.position().subtract(home).horizontalDistance());
            for (var passenger : q.getPassengers()) {
                q.positionRider(passenger);
                var perch=q.position().add(q.grip(passenger,q.flight.heading(1),1).offset());
                h.assertTrue(q.getBoundingBox().inflate(1.25).contains(passenger.position())
                        && passenger.distanceToSqr(perch)<1e-8,"Larva left the moving carapace");
            }
            h.assertTrue(q.getPassengers().size()==RipperQueen.CLUTCH && span<4 && height<7,"Queen escaped or shed the brood");
        }
        h.assertTrue(height>5 && span>2.5,"Queen did not circle through the vault");
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        q.saveWithoutId(data);
        var restored=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        for (int i=0;i<160;i++) {
            restored.customServerAiStep(level);
            restored.move(MoverType.SELF,restored.getDeltaMovement());
            h.assertTrue(restored.position().subtract(home).horizontalDistance()<4 && restored.getY()<home.y+7,
                    "Reload moved the nest");
        }
        q.snapTo(spot,90,0);
        q.setDeltaMovement(Vec3.ZERO);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(spot.west(5)));
        q.hurtServer(level,q.damageSources().playerAttack(p),1);
        for (int i=0;i<22;i++) {
            q.customServerAiStep(level);
            q.move(MoverType.SELF,q.getDeltaMovement());
        }
        h.assertTrue(q.getX()>home.x+1 && q.getY()>home.y+1 && q.getViewVector(1).x<-.8,
                "Queen failed to back away facing her attacker");
        h.succeed();
    }

    @GameTest public void layEggs(GameTestHelper h) {
        var level=h.getLevel();
        var home=stage(h,218);
        var q=mother(level,home);
        q.setDeltaMovement(Vec3.ZERO);
        q.snapTo(home,0,0);
        q.flight.tickQueen(q.position(),0,Ripper.IDLE);
        var floor=home.below(4);
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++)
            level.setBlockAndUpdate(floor.offset(x,0,z),Blocks.STONE.defaultBlockState());
        // Drop even with the extraction animation running. The same egg
        // must not replace another block or be duplicated by a late tick.
        q.pose(Ripper.WINDUP);
        q.laying.begin(q,false);
        for (int t=0;t<QueenLaying.DROP;t++) q.laying.tick(level,q,q.position(),false);
        var area=new AABB(home).inflate(8);
        var shot=level.getEntitiesOfClass(FlyingEgg.class,area).getFirst();
        var start=shot.getBoundingBox().getCenter();
        h.assertTrue(start.distanceToSqr(q.eggOrigin())<1e-8,"Egg detached away from outlet");
        var pos=BlockPos.containing(start.x,floor.getY()+1,start.z);
        for (int i=0;i<40 && !shot.isRemoved();i++) shot.tick();
        h.assertTrue(shot.isRemoved() && level.getBlockState(pos)==SoulBlocks.EGG.facing(Direction.UP),"Drop missed floor");
        level.setBlockAndUpdate(pos,Blocks.TORCH.defaultBlockState());
        FlyingEgg.release(level,q,start,Vec3.ZERO);
        var blocked=level.getEntitiesOfClass(FlyingEgg.class,area).getFirst();
        for (int i=0;i<40 && !blocked.isRemoved();i++) blocked.tick();
        h.assertTrue(blocked.isRemoved() && level.getBlockState(pos).is(Blocks.TORCH),"Overwrote a decoration");
        // Only a wall is available to the first throw, only a ceiling to
        // the next. The impact normal, not the launch direction, selects the face.
        for (var face : new Direction[]{Direction.NORTH,Direction.DOWN}) {
            var stone=face==Direction.NORTH ? home.south(6) : home.above(10);
            for (int x=-7;x<=7;x++) for (int i=-2;i<=9;i++)
                level.setBlockAndUpdate(stone.offset(x,face==Direction.NORTH ? i : 0,face==Direction.DOWN ? i : 0),
                        Blocks.STONE.defaultBlockState());
            q.laying.begin(q,true);
            for (int t=1;t<=QueenLaying.THROW;t++) {
                q.setAttached(WastesMobs.LAYING,((int)level.getGameTime()-t)<<1|1);
                q.laying.tick(level,q,q.position(),true);
            }
            var eggs=level.getEntitiesOfClass(FlyingEgg.class,area);
            h.assertTrue(eggs.size()==1,"No projectile for "+face);
            var fling=eggs.getFirst();
            for (int i=0;i<45 && !fling.isRemoved();i++) fling.tick();
            int placed=0;
            for (int x=-7;x<=7;x++) for (int i=-2;i<=9;i++) {
                var support=stone.offset(x,face==Direction.NORTH ? i : 0,face==Direction.DOWN ? i : 0);
                if (level.getBlockState(support.relative(face))==SoulBlocks.EGG.facing(face)) placed++;
                level.removeBlock(support,false);
            }
            h.assertTrue(fling.isRemoved() && placed==1,"Missed "+face+" near "+fling.position());
        }
        h.succeed();
    }

    @GameTest public void royalProtectionAndDeath(GameTestHelper h) {
        var p=SpiritTests.player(h,1.5);
        var level=h.getLevel();
        var chunk=level.getChunkAt(p.blockPosition());
        var cp=chunk.getPos();
        var floor=cp.getMiddleBlockPosition(215).subtract(CryptLayout.choose(level.getSeed(),cp).stairs());
        var stone=cp.getMiddleBlockPosition(217);
        var panel=stone.east();
        var key=net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE,SoulWastes.id("catacombs"));
        var crypt=level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key).value();
        chunk.addReferenceForStructure(crypt,cp.pack());
        level.setBlockAndUpdate(stone,SoulBlocks.WARD_STONE.defaultBlockState());
        level.setBlockAndUpdate(panel,SoulBlocks.WARD.defaultBlockState());
        p.snapTo(Vec3.atBottomCenterOf(stone.south(5)));
        var q=WastesMobs.QUEEN.create(level,EntitySpawnReason.TRIGGERED);
        q.snapTo(Vec3.atBottomCenterOf(stone.above(2)));
        q.bind(floor,QueenChamber.HEIGHT,true);
        q.setNoAi(true);
        level.addFreshEntity(q);
        q.startSeenByPlayer(p);
        q.setHealth(q.getMaxHealth()/2);
        q.tick();
        h.assertTrue(q.bar.isVisible() && q.bar.getPlayers().contains(p)
                && q.bar.getProgress()==.5f,"Missing Queen boss bar or wrong health");
        for (var pos : java.util.List.of(stone,panel))
            h.assertTrue(level.getBlockState(pos).getDestroySpeed(level,pos)<0,"Released a live Queen's ward");
        q.kill(level);
        h.assertTrue(!q.bar.isVisible() && q.bar.getPlayers().isEmpty(),"Stale Queen bar");
        for (var pos : java.util.List.of(stone,panel)) {
            var state=level.getBlockState(pos);
            h.assertTrue(state.getDestroySpeed(level,pos)>0 && state.getDestroyProgress(p,level,pos)>0,
                    "Seal or sandstone still indestructible after death: "+pos);
            var resistance=new net.minecraft.world.level.ExplosionDamageCalculator()
                    .getBlockExplosionResistance(null,level,pos,state,state.getFluidState());
            h.assertTrue(resistance.orElseThrow()<1,"Released block still explosion proof");
        }
        var later=stone.east(16);
        level.setBlockAndUpdate(later,SoulBlocks.WARD_STONE.defaultBlockState());
        var next=level.getChunkAt(later);
        next.addReferenceForStructure(crypt,cp.pack());
        WardProtection.loaded(level,next);
        h.assertTrue(level.getBlockState(later).getDestroySpeed(level,later)>0,"Late chamber stayed sealed");
        for (int i=0;i<QueenEffects.END-1;i++) q.tickDeath();
        h.assertTrue(!q.isRemoved(),"Death sequence cut short");
        q.tickDeath();
        h.assertTrue(q.isRemoved(),"Queen never disappeared");
        h.succeed();
    }

    @GameTest public void orphanedBrood(GameTestHelper h) {
        var level=h.getLevel();
        var home=stage(h,184).east(48);
        var queen=mother(level,home);
        var brood=new java.util.ArrayList<SoulLarva>();
        for (var rider:queen.getPassengers()) brood.add((SoulLarva)rider);
        h.assertTrue(brood.size()==RipperQueen.CLUTCH,"Brood missing before death");
        // Reload one former rider with its original UUID after the Queen dies.
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        brood.getFirst().saveWithoutId(data);
        queen.kill(level);
        h.assertTrue(!queen.isAlive() && queen.getPassengers().isEmpty(),"Brood still riding a dead Queen");
        brood.removeFirst().discard();
        var stray=WastesMobs.LARVA.create(level,EntitySpawnReason.LOAD);
        stray.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        stray.snapTo(home.above(6),0,0);
        h.assertTrue(level.addFreshEntity(stray),"Could not reload rider");
        brood.addFirst(stray);
        var travel=new double[brood.size()];
        for (var larva:brood) {
            h.assertTrue(!larva.isPassenger(),"Dead Queen kept a passenger");
            // Remove the launch impulse. Advance the school together so that
            // steering and separation see moving neighbours throughout the test.
            larva.setDeltaMovement(Vec3.ZERO);
        }
        for (int tick=0;tick<120;tick++) for (int i=0;i<brood.size();i++) {
            var larva=brood.get(i);
            var before=larva.position();
            larva.tick();
            if (tick>=40) travel[i]+=before.distanceTo(larva.position());
        }
        h.assertTrue(travel[0]>4,"Reloaded rider flew only "+travel[0]+" blocks at "+stray.position());
        h.assertTrue(java.util.Arrays.stream(travel).filter(d->d>4).count()>=RipperQueen.CLUTCH-1,
                "Brood stalled after death: "+java.util.Arrays.toString(travel));
        for (var larva:brood) larva.discard();
        h.succeed();
    }

    @GameTest public void looseSchools(GameTestHelper h) {
        var level=h.getLevel();
        var home=stage(h,180);
        var queen=mother(level,home);
        var center=queen.position();
        for (int i=0;i<16;i++) SoulLarva.hatch(level,center.add(0,1,0),new Vec3(0,1,0),queen);
        var free=level.getEntitiesOfClass(SoulLarva.class,new AABB(home).inflate(4),e->!e.isPassenger());
        var far=new java.util.HashSet<SoulLarva>();
        double min=100,max=0;
        for (int t=0;t<200;t++) for (var larva : free) {
            larva.tickCount++;
            larva.customServerAiStep(level);
            larva.move(MoverType.SELF,larva.getDeltaMovement());
            var d=larva.position().subtract(center);
            if (d.horizontalDistance()>4) far.add(larva);
            min=Math.min(min,d.y);
            max=Math.max(max,d.y);
        }
        h.assertTrue(free.size()==16 && far.size()>=8 && max-min>3,
                "Hatchlings stayed in one ring "+far.size()+" "+min+" to "+max);
        for (int i=0;i<3;i++) {
            int before=queen.getPassengers().size();
            queen.damageCooldownTime=0;
            h.assertTrue(queen.hurtServer(level,queen.damageSources().generic(),1),"Damage rejected");
            h.assertTrue(!queen.hurtServer(level,queen.damageSources().generic(),1),"Damage ignored cooldown");
            int lost=before-queen.getPassengers().size();
            h.assertTrue(lost>=2 && lost<=4,"Hit released "+lost+" larvae");
        }
        h.succeed();
    }

    @GameTest public void earlyAlarm(GameTestHelper h) {
        var level=h.getLevel();
        var q=WastesMobs.QUEEN.create(level,EntitySpawnReason.TRIGGERED);
        q.snapTo(stage(h,160),0,0);
        var listener=SpiritTests.connect(h,1.5);
        listener.player().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        listener.player().snapTo(q.position().add(0,120,0));
        level.addFreshEntity(q);
        q.hurtServer(level,q.damageSources().generic(),1);
        q.customServerAiStep(level);
        int released=RipperQueen.CLUTCH-q.getPassengers().size();
        h.assertTrue(released>=2 && released<=4,"Hit before first AI step released "+released+" larvae");
        q.damageCooldownTime=0;
        q.hurtServer(level,q.damageSources().generic(),1);
        int screams=0;
        for (Object packet; (packet=listener.channel().readOutbound())!=null;)
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundSoundPacket sound
                    && sound.getSound().value()==Regalia.SCREECH) {
                h.assertTrue(Math.abs(sound.getPitch()-1.12f)<.001f,"Wrong pitch for the Queen's alarm");
                screams++;
            }
        h.assertTrue(screams==1,"Expected one alarm at 120 blocks on successive hits, heard "+screams);
        h.succeed();
    }

    @GameTest public void returnToMother(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,300);
        var q=mother(level,spot);
        q.bind(spot,QueenChamber.HEIGHT);
        var wild=WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        var outside=WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        wild.snapTo(spot.west(5),0,0);
        outside.snapTo(spot.below(10),0,0);
        level.addFreshEntity(wild);
        level.addFreshEntity(outside);
        q.hurtServer(level,q.damageSources().generic(),1);
        h.assertTrue(wild.investigating() && !outside.investigating(),"Call escaped the catacomb or missed a wild Ripper");
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        q.saveWithoutId(data);
        var restored=WastesMobs.QUEEN.create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        restored.customServerAiStep(level);
        var brood=level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(4));
        h.assertTrue(restored.threatened() && !restored.isVehicle() && brood.size()==RipperQueen.CLUTCH,"Reload replenished the clutch");
        for (int i=0;i<165;i++) q.customServerAiStep(level);
        // Bring them back from a ring around the Queen, including those
        // whose landing points are high up on the shoulder plate.
        for (int i=0;i<brood.size();i++) {
            var larva=brood.get(i);
            if (larva.isPassenger()) continue;
            larva.snapTo(q.position().add(5*Math.cos(i),1,5*Math.sin(i)));
            for (int tick=0;tick<60 && !larva.isPassenger();tick++) {
                var from=larva.position();
                larva.customServerAiStep(level);
                if (larva.isPassenger())
                    h.assertTrue(from.distanceToSqr(larva.position())<.37,"Larva snapped onto a distant perch");
                else larva.move(MoverType.SELF,larva.getDeltaMovement());
            }
        }
        h.assertTrue(q.getPassengers().size()==RipperQueen.CLUTCH,"Survivors did not return");
        h.succeed();
    }

    @GameTest public void larvalPossession(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,242);
        var q=mother(level,spot);
        h.assertTrue(q.getPassengers().size()==RipperQueen.CLUTCH,"Missing brood");
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(5)));
        var husk=EntityTypes.SKELETON.create(level,EntitySpawnReason.TRIGGERED);
        husk.snapTo(spot.east(4),0,0);
        LooseSouls.empty(husk);
        level.addFreshEntity(husk);
        q.tickCount=5;
        q.customServerAiStep(level);
        int released=RipperQueen.CLUTCH-q.getPassengers().size();
        h.assertTrue(q.threatened() && released>=2 && released<=4,"Wrong number of defenders at first sight");
        for (int tick=0;tick<40;tick++) q.customServerAiStep(level);
        h.assertTrue(q.getPassengers().size()==RipperQueen.CLUTCH-released,"Sustained sight emptied the shell");
        var brood=level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(5));
        h.assertTrue(brood.size()==RipperQueen.CLUTCH,"Brood lost on launch");
        var larva=brood.stream().filter(e->!e.isPassenger()).findFirst().orElseThrow();
        larva.snapTo(husk.position());
        larva.tickCount=80;
        larva.customServerAiStep(level);
        h.assertTrue(larva.isRemoved() && LostSouls.brood(husk) && !Ripper.hasSoul(husk),"Larva failed to inhabit or attracted a Ripper");
        LostSouls.unload(husk);
        LostSouls.restore(husk);
        h.assertTrue(LostSouls.brood(husk) && !SoulLarva.vessel(husk),"Defender lost on reload");
        float before=p.getHealth();
        for (int i=0;i<20;i++) LostSouls.tick();
        h.assertTrue(p.getHealth()<before,"Inhabited husk failed to protect queen");
        q.discard();
        for (int i=0;i<5;i++) LostSouls.tick();
        h.assertTrue(!Spirits.occupied(husk) && husk.isNoAi() && husk.isSilent() &&
                level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(7)).size()==RipperQueen.CLUTCH,"Lost the larva or left a controlled host");
        h.succeed();
    }

    @GameTest public void queenEjectsMobSoulAndAlertsHunters(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,271);
        var q=mother(level,spot);
        var mob=h.spawn(EntityTypes.PILLAGER,1,2,1);
        mob.snapTo(Vec3.atBottomCenterOf(spot.east(2)));
        var r=h.spawn(WastesMobs.RIPPER,1,2,1);
        r.snapTo(mob.position().add(0,0,4));
        r.setNoAi(false);
        q.hurtServer(level,q.damageSources().mobAttack(mob),1);
        for (int i=0;i<RipperQueen.REACH_TICKS;i++) q.customServerAiStep(level);
        h.assertTrue(mob.isAlive() && mob.hasAttached(SoulWastes.EMPTY),"Queen did not empty the pillager");
        r.customServerAiStep(level);
        h.assertTrue(r.prey!=null && SoulWastes.form(r.prey)==SoulWastes.LOOSE && r.prey.getType()==mob.getType()
                && r.getAttached(WastesMobs.POSE)==Ripper.RAGE,"Queen failed to expose the attacker's soul");
        LooseSouls.reclaim(mob);
        h.assertTrue(!mob.hasAttached(SoulWastes.EMPTY),"Surviving soul could not reclaim the body");
        r.discard();
        mob.discard();
        q.discard();
        h.succeed();
    }

    @GameTest public void soulOnlyBite(GameTestHelper h) {
        var level=h.getLevel();
        var spot=stage(h,277);
        var q=mother(level,spot);
        var p=SpiritTests.player(h,1);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(2)));
        q.tickCount=5;
        for (int i=0;i<20;i++) q.customServerAiStep(level);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(6)));
        q.customServerAiStep(level);
        p.snapTo(Vec3.atBottomCenterOf(spot.east(2)));
        var larva=level.getEntitiesOfClass(SoulLarva.class,new AABB(spot).inflate(5),e->!e.isPassenger()).getFirst();
        larva.snapTo(p.position());
        float before=p.getHealth();
        larva.tickCount=80;
        larva.customServerAiStep(level);
        for (int i=1;i<RipperQueen.REACH_TICKS;i++) q.customServerAiStep(level);
        h.assertTrue(!SoulWastes.ghost(p) && p.getHealth()==before,"Retreat did not interrupt reach or larva bit flesh");
        q.customServerAiStep(level);
        h.assertTrue(SoulWastes.ghost(p),"Did not extract an exposed player");
        larva.snapTo(p.position());
        larva.customServerAiStep(level);
        h.assertTrue(p.getHealth()<before,"Larva failed to bite the exposed spirit");
        h.succeed();
    }
}
