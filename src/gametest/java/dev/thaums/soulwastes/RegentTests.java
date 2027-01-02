package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;

import static dev.thaums.soulwastes.SoulBlocks.*;

public class RegentTests {
    private record Scene(ServerPlayer player,Regent boss,BlockPos base) {}

    // Build the arena one strip at a time, clipping through the paired stones
    // and the Regent's spawn point. Each scene has its own vertical slice.
    private static Scene arena(GameTestHelper h,int height) {
        // Outside the assigned chunk the blocks can be present before the
        // entity manager exposes the boss and its drops to the test.
        return arena(h,ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(height),Direction.NORTH);
    }

    private static Scene arena(GameTestHelper h,BlockPos base,Direction facing) {
        var level=h.getLevel();
        var plan=new DeepPlan(72,5);
        for (int z=9;z>=-9;z--) {
            var clip=new BoundingBox(base.south(z)).inflatedBy(9,0,0).encapsulate(base.south(z).below(3)).encapsulate(base.south(z).above(23));
            GrandShaft.build(new RuinBuilder(level,clip,base,72).facing(facing),plan);
        }
        var bosses=level.getEntitiesOfClass(Regent.class,new AABB(base).inflate(14));
        h.assertTrue(bosses.size()==1,"Expected one Regent from split shaft");
        var r=bosses.getFirst();
        h.assertTrue(Regalia.mantled(r),"The shaft Regent must wear its mantle");
        h.assertTrue(r.throne.equals(base) && r.getMaxHealth()==120 && r.isPersistenceRequired(),"Unbound Regent");
        var p=SpiritTests.player(h,1.5);
        var start=Vec3.atBottomCenterOf(base.above(2));
        r.snapTo(start,0,0);
        p.snapTo(start.add(0,0,2));
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND,17));
        return new Scene(p,r,base);
    }

    @GameTest public void permanentRageRelaxesAfterCombat(GameTestHelper h) {
        var r=h.spawn(WastesMobs.REGENT,2,2,1);
        var p=SpiritTests.player(h,1.5);
        var base=h.absolutePos(BlockPos.ZERO).above(282);
        r.snapTo(Vec3.atCenterOf(base));
        r.bind(base.below(2));
        r.setNoAi(false);
        p.snapTo(r.position().add(0,0,4));
        r.prey=p;
        r.setHealth(r.getMaxHealth()*.4f);
        r.tick();
        h.assertTrue(r.action()==Regent.Move.ROAR && r.isAggressive(),"No outburst at 40 percent");
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        r.standDown();
        r.setHealth(r.getMaxHealth());
        for (int i=0;i<50;i++) r.tick();
        h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.RAGE && !r.isAggressive()
                && r.action()==Regent.Move.REST,"Regent lost permanent rage or kept attacking on patrol");
        r.discard();
        h.succeed();
    }

    private static Spirits grasp(GameTestHelper h,Scene a) {
        var r=a.boss;
        for (int i=0;i<27;i++) r.customServerAiStep(h.getLevel());
        var s=Spirits.of(a.player);
        h.assertTrue(s!=null && s.procession!=null && r.action()==Regent.Move.CARRY,
                "Grasp did not start procession, move was "+r.action());
        h.assertTrue(a.player.getInventory().isEmpty() && Spirits.carried(s.body),"Missing custody of inventory");
        s.procession.follow();
        h.assertTrue(s.procession!=null && s.body.getAttachedOrElse(WastesMobs.BEARER,-1)==r.getId()
                && s.body.isNoGravity() && s.body.getBoundingBox().getYsize()<.75,"Body was not cradled");
        return s;
    }

    private static void reclaim(GameTestHelper h,Scene a,Spirits s) {
        var body=s.body;
        h.assertTrue(!body.hasAttached(WastesMobs.BEARER),"Body kept its bearer after release");
        if (!Burial.resting(body)) h.assertTrue(!body.isNoGravity() && body.getBoundingBox().getYsize()>1.7,
                "Rescued body kept its carry pose");
        a.player.snapTo(body.position().add(0,0,-1.4));
        Spirits.enter(a.player,body);
        var stack=a.player.getMainHandItem();
        h.assertTrue(Spirits.of(a.player)==null && body.isRemoved() && stack.is(Items.DIAMOND)
                && stack.getCount()==17,"Failed to recover original inventory");
        a.boss.discard();
    }

    @GameTest public void rescueDuringAscent(GameTestHelper h) {
        var a=arena(h,50);
        var s=grasp(h,a);
        var r=a.boss;
        var forward=r.getForward().horizontal().normalize().scale(2);
        a.player.snapTo(r.position().add(forward));
        Spirits.enter(a.player,s.body);
        Spirits.enter(a.player,r);
        h.assertTrue(s.procession!=null && Spirits.of(a.player)==s,"Front interaction bypassed rescue");
        a.player.snapTo(r.position().subtract(forward));
        Spirits.enter(a.player,r);
        h.assertTrue(s.procession!=null && r.action()==Regent.Move.CARRY,"Rear interaction interrupted the Regent");

        var level=h.getLevel();
        var rescuer=SpiritTests.player(h,2.5);
        // Keep the cradle well above both the pickup point and the shaft floor.
        for (int i=0;i<48;i++) {
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
            s.procession.follow();
        }
        var at=s.body.position();
        h.assertTrue(at.y>a.base.getY()+5,"Test never left the floor");
        rescuer.snapTo(r.position().subtract(forward));
        h.assertTrue(r.hurtServer(level,rescuer.damageSources().playerAttack(rescuer),4)
                && r.action()==Regent.Move.REST && s.procession==null && r.procession==null,
                "Player hit failed to interrupt the carry cleanly");
        h.assertTrue(s.body.position().equals(at) && !Burial.inCustody(s.body) && !s.body.isNoGravity(),
                "Released body teleported or remained suspended");
        for (int i=0;i<6;i++) s.body.tick();
        h.assertTrue(s.body.getY()<at.y-.3 && s.body.getY()>at.y-3,"Body did not fall naturally");
        r.customServerAiStep(level);
        h.assertTrue(r.prey==rescuer && r.action()!=Regent.Move.STUN,"Regent could not fight its attacker");
        reclaim(h,a,s);
        h.succeed();
    }

    @GameTest public void droppedBodiesSettle(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(267);
        for (int x=-1;x<=1;x++) for (int z=-1;z<=2;z++) {
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.NETHER_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(at.offset(x,3,z),Blocks.NETHER_BRICKS.defaultBlockState());
        }
        var head=at.east(5);
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at),0,0);
        var pillager=h.spawn(EntityTypes.PILLAGER,1,2,2);
        pillager.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        LooseSouls.empty(pillager);
        var draugr=h.spawn(WastesMobs.DRAUGR,1,2,3);
        for (var body:List.of(pillager,draugr)) {
            body.setNoGravity(false);
            body.snapTo(r.position().add(0,0,1.5));
            r.procession=FuneralProcession.begin(r,body);
            h.assertTrue(r.procession!=null,"Could not pick up "+body);
            r.start(Regent.Move.CARRY);
            r.procession.follow();
            var drop=body.position();
            body.tick();
            h.assertTrue(Spirits.carried(body) && drop.y>at.getY()+.5 && body.position().equals(drop),
                    "Captive fell through the claws");
            r.damageCooldownTime=0;
            r.hurtServer(level,r.damageSources().cactus(),1);
            h.assertTrue(!Burial.inCustody(body) && body.position().equals(drop),"Did not release in place");
            for (int i=0;i<3;i++) body.tick();
            h.assertTrue(body.getY()<drop.y && body.getY()>at.getY(),"Body hung in the air or snapped to the floor: "+body);
            for (int i=0;i<12;i++) body.tick();
            h.assertTrue(body.onGround() && body.position().equals(drop.with(Direction.Axis.Y,at.getY()))
                    && body.isNoAi() && HostControl.vacant(body),"Body did not settle below the claws: "+body);
        }
        h.assertTrue(pillager.isSilent() && pillager.getMainHandItem().is(Items.CROSSBOW)
                && draugr.posture()==Draugr.SLUMPED,"Lost the weapon or restored autonomy");
        pillager.discard();
        draugr.discard();
        r.discard();
        h.succeed();
    }

    @GameTest public void physicalImpactsDropCaptive(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(235);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at));
        var head=at.east(4);
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        var mob=h.spawn(EntityTypes.PILLAGER,2,2,1);
        mob.setNoGravity(false);
        mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        LooseSouls.empty(mob);
        var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.TRIGGERED);
        var attacker=h.spawn(EntityTypes.ZOMBIE,2,2,2);
        attacker.snapTo(r.position().add(0,0,3));
        var sources=r.damageSources();
        for (var source:List.of(sources.arrow(arrow,null),sources.explosion(null,null),
                sources.cactus(),sources.mobAttack(attacker))) {
            mob.snapTo(r.position().add(0,0,1));
            r.procession=FuneralProcession.begin(r,mob);
            h.assertTrue(r.procession!=null,"Failed to pick up the empty pillager");
            r.start(Regent.Move.CARRY);
            r.procession.follow();
            h.assertTrue(Spirits.carried(mob),"Could not seat the pillager before "+source);
            var drop=mob.position();
            r.damageCooldownTime=0;
            h.assertTrue(r.hurtServer(level,sources.magic(),2),"Magic dealt no damage before "+source);
            h.assertTrue(Spirits.carried(mob),"Magic interrupted the carry before "+source);
            h.assertTrue(!r.hurtServer(level,source,1) && Spirits.carried(mob),
                    "An ignored hit released the captive");
            r.damageCooldownTime=0;
            h.assertTrue(r.hurtServer(level,source,4) && r.procession==null && r.action()==Regent.Move.REST,
                    "Physical damage failed to release the captive: "+source);
            h.assertTrue(mob.position().equals(drop) && HostControl.vacant(mob) && !mob.isNoGravity()
                    && mob.isNoAi() && mob.getMainHandItem().is(Items.CROSSBOW),
                    "Release lost the body's position, equipment or prior flags");
        }
        mob.discard();
        attacker.discard();
        r.discard();
        h.succeed();
    }

    @GameTest public void burialAndReclaim(GameTestHelper h) {
        var a=arena(h,ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(90),Direction.EAST);
        var s=grasp(h,a);
        var r=a.boss;
        a.player.snapTo(r.position().add(0,0,-4));
        for (int i=0;i<360 && s.procession!=null;i++) {
            r.customServerAiStep(h.getLevel());
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (s.procession!=null) s.procession.follow();
        }
        h.assertTrue(s.procession==null && s.body.position().distanceToSqr(Vec3.atBottomCenterOf(
                a.base.offset(GrandShaft.BERTHS[0].rotate(r.shaftTurn))).add(-.5,3/16.0,0))<1e-5,
                "Unfinished burial at "+s.body.position().subtract(Vec3.atBottomCenterOf(a.base))+
                ", Regent at "+r.position().subtract(Vec3.atBottomCenterOf(a.base)));
        h.assertTrue(Burial.resting(s.body) && s.body.getBoundingBox().getXsize()>1.7
                && s.body.getBoundingBox().getYsize()<.7 && s.body.getYRot()==Direction.WEST.toYRot(),
                "Mannequin not lying along the rotated tomb");
        Spirits.disconnect(a.player);
        Spirits.recover(a.player);
        var restored=Spirits.of(a.player);
        h.assertTrue(Burial.resting(restored.body) && restored.body.getBoundingBox().getXsize()>1.7,
                "Reconnecting stood the buried player up");
        reclaim(h,a,restored);
        h.succeed();
    }

    @GameTest public void cradleFollowsClaws(GameTestHelper h) {
        var a=arena(h,35);
        var r=a.boss;
        var s=grasp(h,a);
        var initial=s.body.position();
        double travel=0;
        // Measure a complete lift and sway. Two individual samples can
        // coincide on the way back through the same part of the arc.
        for (int i=0;i<44;i++) {
            r.customServerAiStep(h.getLevel());
            s.procession.follow();
            travel=Math.max(travel,initial.distanceToSqr(s.body.position()));
        }
        h.assertTrue(travel>.04,"Stationary Regent used a fixed offset");
        var offset=s.body.getBoundingBox().getCenter().subtract(r.position());
        r.setYRot(r.getYRot()+90);
        s.procession.follow();
        var expected=r.position().add(offset.yRot((float)-Math.PI/2));
        h.assertTrue(expected.distanceToSqr(s.body.getBoundingBox().getCenter())<1e-6,"Captive lagged behind turn");
        RipperAlarm.ring(h.getLevel(),r.blockPosition());
        h.assertTrue(s.procession==null && r.action()==Regent.Move.STUN,"Stun kept the captive");
        reclaim(h,a,s);
        h.succeed();
    }

    @GameTest public void bellAndPossession(GameTestHelper h) {
        var a=arena(h,130);
        var level=h.getLevel();
        var r=a.boss;
        var p=a.player;
        var guard=WastesMobs.RIPPER.create(level,EntitySpawnReason.STRUCTURE);
        guard.snapTo(r.position().add(3,0,0));
        guard.guard(guard.blockPosition(),List.of(guard.blockPosition()));
        level.addFreshEntity(guard);
        var bell=a.base.offset(-1,1,-7);
        ((BellBlock)Blocks.BELL).attemptToRing(level,bell,Direction.NORTH);
        h.assertTrue(r.investigating() && !r.vulnerable(),"Distant bell should draw the Regent");
        r.customServerAiStep(level);
        h.assertTrue(guard.commandedBy(r),"Regent failed to call a guard");
        r.setHealth(45);
        r.customServerAiStep(level);
        h.assertTrue(r.action()==Regent.Move.ROAR && !LooseSouls.rip(r,p),"Rage alone made extraction possible");
        r.snapTo(Vec3.atBottomCenterOf(bell.south(3)));
        guard.snapTo(r.position().add(2,0,0));
        p.snapTo(r.position().add(0,0,2));
        RipperAlarm.ring(level,bell);
        h.assertTrue(r.vulnerable() && !guard.commandedBy(r) && guard.vulnerable(),
                "Close bell must interrupt the command and stun both the Regent and its escort");
        var tool=new ItemStack(Regalia.SCYTHE);
        p.setItemInHand(InteractionHand.MAIN_HAND,tool);
        for (int i=0;i<3;i++) Regalia.SCYTHE.hurtEnemy(tool,r,p);
        h.assertTrue(SoulScythe.charged(p),"Wrong Regent scythe charge threshold");
        h.assertTrue(!Spirits.damage(r,p.damageSources().playerAttack(p),4) && !SoulScythe.charged(p)
                && r.isNoAi(),"Extraction failed");
        var spirit=level.getEntitiesOfClass(Regent.class,r.getBoundingBox().inflate(1),
                e->SoulWastes.form(e)==SoulWastes.LOOSE).getFirst();
        h.assertTrue(Regalia.mantled(r) && spirit.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty(),
                "Regent spirit took or copied the original mantle");
        for (int i=0;i<Ripper.STUN_TICKS*2;i++) r.tick();
        h.assertTrue(r.getAttached(WastesMobs.POSE)==Ripper.STUNNED && !r.vulnerable(),
                "Empty Regent reopened its eyes or remained extractable");
        Spirits.separate(p,false);
        Spirits.enter(p,r);
        h.assertTrue(Spirits.of(p).host!=null && p.getAbilities().mayfly,"Lost flight on possession");
        guard.discard();
        h.succeed();
    }

    @GameTest public void pairedTombs(GameTestHelper h) {
        var level=h.getLevel();
        var p=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(225);
        int i=0;
        for (var stone:List.of(TOMB,TOMB,OPEN,OPEN)) {
            var head=p.offset(i%2==0 ? -3 : 3,0,i<2 ? -3 : 3);
            var dir=Direction.Plane.HORIZONTAL.stream().toList().get(i);
            var foot=head.relative(dir);
            var b=new RuinBuilder(level,new BoundingBox(head).inflatedBy(2),head,17);
            b.tomb(0,0,0,stone,dir);
            level.destroyBlock(i%2==0 ? head : foot,true);
            h.assertTrue(level.isEmptyBlock(head) && level.isEmptyBlock(foot),"Orphaned half of "+stone);
            var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(head).inflate(2),e->e.getItem().is(stone.asItem()));
            h.assertTrue(drops.size()==1 && drops.getFirst().getItem().getCount()==1,"Wrong item count for "+stone);
            i++;
        }
        h.succeed();
    }

    static void checkPairs(net.minecraft.server.level.ServerLevel level,BoundingBox box) {
        int seen=0;
        for(var pos:BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ())) {
            var state=level.getBlockState(pos);
            if (state.getBlock() instanceof FuneraryStatue) {
                var part=state.getValue(FuneraryStatue.PART);
                if (!FuneraryStatue.FIGURE.contains(part)) throw new AssertionError("Legacy statue generated at "+pos);
                for (var other : FuneraryStatue.FIGURE) {
                    var at=pos.above(other.offset-part.offset);
                    if (level.getBlockState(at)!=state.setValue(FuneraryStatue.PART,other))
                        throw new AssertionError("Broken statue "+state+" at "+pos.subtract(box.getCenter())+
                                " missing "+other+" found "+level.getBlockState(at));
                }
            }
            if (!(state.getBlock() instanceof Sarcophagus stone)) continue;
            var facing=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
            var section=state.getValue(Sarcophagus.SECTION);
            boolean head=section==Sarcophagus.Section.HEAD;
            var neighbor=level.getBlockState(pos.relative(head ? facing : facing.getOpposite()));
            if (section==Sarcophagus.Section.SINGLE || neighbor!=stone.part(facing,head ? Sarcophagus.Section.FOOT : Sarcophagus.Section.HEAD))
                throw new AssertionError("Unpaired "+state+" at "+pos.subtract(box.getCenter())+" beside "+neighbor);
            seen++;
        }
        if (seen<2) throw new AssertionError("No sarcophagi generated");
    }

    @GameTest public void plateStunsRegent(GameTestHelper h) {
        // The repeater needs scheduled block ticks. Keep the entire circuit
        // in the test's ticking chunk, regardless of batch order.
        var a=arena(h,250);
        var p=a.player;
        var level=h.getLevel();
        var plate=a.base.offset(-3,1,-7);
        var pos=Vec3.atBottomCenterOf(plate);
        var r=a.boss;
        r.snapTo(pos);
        r.applyEffectsFromBlocks(pos.add(0,0,.1),pos);
        h.assertTrue(!level.hasNeighborSignal(plate.east().below()),"Regent triggered plate");
        r.snapTo(pos.add(2,0,3));
        var guard=h.spawn(WastesMobs.RIPPER,2,2,2);
        guard.setNoAi(false);
        guard.snapTo(pos.add(-1,1,2));
        guard.guard(guard.blockPosition(),List.of(guard.blockPosition()));
        p.snapTo(pos);
        p.applyEffectsFromBlocks(pos.add(0,0,.1),pos);
        h.assertTrue(level.hasNeighborSignal(plate.east().below()),"Player did not power repeater input");
        h.runAfterDelay(11,()->{
            h.assertTrue(r.action()==Regent.Move.STUN,"Plate did not ring bell, repeater "+level.getBlockState(plate.east().below())+
                    ", bell "+level.getBlockState(plate.east(2))+", action "+r.action());
            h.assertTrue(guard.vulnerable(),"The same redstone bell missed the nearby guard");
            guard.discard();
            r.discard();
            h.succeed();
        });
    }

    @GameTest public void fightBeyondShaft(GameTestHelper h) {
        var level=h.getLevel();
        // Keep the initial eight-block sight line inside the test's ticking chunk.
        var base=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(302).north(2);
        var r=h.spawn(WastesMobs.REGENT,2,2,2);
        var p=SpiritTests.player(h,1.5);
        r.setNoAi(false);
        r.bind(base.below(2));
        r.snapTo(Vec3.atBottomCenterOf(base));
        p.snapTo(r.position().add(0,0,8));
        r.tickCount=5;
        r.customServerAiStep(level);
        h.assertTrue(r.prey==p && r.action()==Regent.Move.GRASP,"Did not acquire player");
        r.snapTo(Vec3.atBottomCenterOf(base.south(25)));
        p.snapTo(r.position().add(0,0,10));
        for (int i=0;i<70;i++) {
            // Keep just ahead of its claws to test a continuing pursuit.
            p.snapTo(r.position().add(0,0,10));
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
            h.assertTrue(r.prey==p,"Turned back in the corridor at "+i);
        }
        h.assertTrue(r.getZ()>base.getZ()+43,"Failed to press the chase");
        r.discard();
        p.discard();
        h.succeed();
    }

    @GameTest public void holdEachCut(GameTestHelper h) {
        var level=h.getLevel();
        var session=SpiritTests.connect(h,1.5);
        var p=session.player();
        var base=h.absolutePos(BlockPos.ZERO).above(251);
        var start=Vec3.atBottomCenterOf(base);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.setSilent(false);
        r.bind(base.below(2));
        r.snapTo(start,0,0);
        r.prey=p;
        for (var move:List.of(Regent.Move.GRASP,Regent.Move.SWEEP,Regent.Move.FLURRY)) {
            r.start(move);
            for (int cut=0;cut<move.cuts();cut++) {
                // Withhold travel to keep the same gap beyond the normal
                // impact time, including between the four separate blows.
                p.snapTo(start.add(0,0,7));
                for (int i=0;i<36;i++) r.customServerAiStep(level);
                h.assertTrue(r.action()==move && (r.getAttachedOrElse(WastesMobs.ACTION,0)>>>28)==cut
                        && r.getDeltaMovement().z>0,"Did not pursue with claws ready "+move+" #"+cut);
                h.assertTrue(swishes(session,r)==0,"Played a sweep too early "+move+" #"+cut);
                p.snapTo(start.add(0,0,2));
                r.customServerAiStep(level);
                h.assertTrue((r.getAttachedOrElse(WastesMobs.ACTION,0)>>>28)==cut+1 && swishes(session,r)==1,
                        "Failed to release in reach "+move+" #"+cut);
                // Step through the original line. A released attack must
                // neither turn around nor hurt the player behind the boss.
                p.snapTo(start.add(0,0,-2));
                for (int i=0;i<Ripper.CUT_TICKS;i++) r.customServerAiStep(level);
                h.assertTrue(!SoulWastes.ghost(p) && p.getHealth()==20 && r.getForward().z>0,
                        "Could not dodge "+move+" #"+cut);
            }
        }
        p.snapTo(start.add(0,0,2));
        r.start(Regent.Move.SWEEP);
        for (int i=0;i<4;i++) level.setBlock(base.south().above(i),Blocks.STONE.defaultBlockState(),3);
        for (int i=0;i<Regent.Move.SWEEP.cutFrame(0);i++) r.customServerAiStep(level);
        h.assertTrue(r.action()==Regent.Move.REST && swishes(session,r)==0,"Swung through cover");
        for (int i=0;i<4;i++) level.setBlock(base.south().above(i),Blocks.AIR.defaultBlockState(),3);
        r.discard();
        p.discard();
        h.succeed();
    }

    private static int swishes(SpiritTests.Session session,Regent r) {
        int count=0;
        for (Object packet;(packet=session.channel().readOutbound())!=null;)
            if (packet instanceof ClientboundSoundEntityPacket sound && sound.getId()==r.getId()
                    && sound.getSound().value()==SoundEvents.PLAYER_ATTACK_SWEEP) count++;
        return count;
    }

    @GameTest public void duel(GameTestHelper h) {
        var a=arena(h,195);
        var level=h.getLevel();
        var r=a.boss;
        var p=a.player;
        var start=r.position();
        var moves=java.util.EnumSet.noneOf(Regent.Move.class);
        var listener=SpiritTests.connect(h,1.5);
        listener.player().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        listener.player().snapTo(start.add(0,4,0));
        int guarding=0, hits=0, moveAge=0;
        Regent.Move last=null;
        float blocked=0;
        for(int t=0;t<400;t++) {
            // Step across the line of the committed grasp only after its claws release.
            boolean dodge=r.action()==Regent.Move.GRASP && (r.getAttachedOrElse(WastesMobs.ACTION,0)>>>28)>0;
            p.snapTo(start.add(dodge ? 5 : 0,0,2));
            p.setHealth(20);
            // This loop advances AI manually, so advance the victim’s vanilla hurt cooldown as well.
            if (p.damageCooldownTime>0) p.damageCooldownTime--;
            var action=r.action();
            r.customServerAiStep(level);
            // The duel can cycle through more than one grasp before the
            // seventh hit. Check the forward strokes of each move separately.
            moveAge=action==last ? moveAge+1 : 1;
            last=action;
            int swishes=0;
            for (Object packet;(packet=listener.channel().readOutbound())!=null;) {
                if (packet instanceof ClientboundSoundEntityPacket sound && sound.getId()==r.getId()
                        && sound.getSound().value()==SoundEvents.PLAYER_ATTACK_SWEEP) {
                    h.assertTrue(sound.getSource()==SoundSource.HOSTILE,"Claw on wrong sound channel");
                    boolean lower=action==Regent.Move.GRASP || action==Regent.Move.FLURRY && moveAge>=31;
                    h.assertTrue(sound.getPitch()==(lower ? .90f : .85f),
                            "Unexpected Regent sweep pitch "+sound.getPitch()+" for "+action);
                    swishes++;
                }
            }
            h.assertTrue(swishes<=1 && (swishes==0 || action!=Regent.Move.GUARD && action!=Regent.Move.REST),
                    "Stacked or idle claw sounds");
            if (action==Regent.Move.FLURRY) {
                boolean cut=moveAge==9 || moveAge==20 || moveAge==31 || moveAge==42;
                h.assertTrue(swishes==(cut ? 1 : 0),"Mistimed flurry swish at "+moveAge);
            }
            if (action==Regent.Move.GRASP)
                h.assertTrue(swishes==(moveAge==20 ? 1 : 0),"Mistimed grasp swish at "+moveAge);
            moves.add(r.action());
            if (r.action()==Regent.Move.GUARD && ++guarding==10) {
                float hp=r.getHealth();
                r.hurtServer(level,p.damageSources().playerAttack(p),8);
                blocked=hp-r.getHealth();
                h.assertTrue(r.action()==Regent.Move.FLURRY,"No counter after frontal block");
                r.damageCooldownTime=0;
                p.snapTo(start.add(0,0,-2));
                hp=r.getHealth();
                r.hurtServer(level,p.damageSources().playerAttack(p),8);
                h.assertTrue(blocked>0 && hp-r.getHealth()>blocked*3,"Crossed Guard failed to protect the front only");
            }
            if (p.getHealth()<20) hits++;
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (hits>=7 && moves.contains(Regent.Move.DIVE)) break;
        }
        h.assertTrue(hits==7 && blocked>0 && moves.containsAll(List.of(Regent.Move.GRASP,Regent.Move.SWEEP,
                Regent.Move.FLURRY,Regent.Move.GUARD,Regent.Move.DIVE)),"Incomplete attack cycle "+moves+", hits "+hits);
        r.discard();
        h.succeed();
    }

    @GameTest public void interruptedProcessionAndRewards(GameTestHelper h) {
        var a=arena(h,155);
        var r=a.boss;
        var p=a.player;
        var level=h.getLevel();
        var s=grasp(h,a);
        r.hurtServer(level,p.damageSources().playerAttack(p),500);
        h.assertTrue(s.procession==null && r.isDeadOrDying(),"Death left a prisoner");
        var loot=level.getEntitiesOfClass(ItemEntity.class,new AABB(a.base).inflate(6));
        for (var item:List.of(Regalia.CLAW,Regalia.MANTLE,Regalia.SEAL))
            h.assertTrue(loot.stream().filter(e->e.getItem().is(item)).count()==1,"Missing or duplicated "+item);
        reclaim(h,a,s);
        var other=WastesMobs.RIPPER.create(level,EntitySpawnReason.NATURAL);
        other.snapTo(p.position().add(2,0,0));
        level.addFreshEntity(other);
        var seal=new ItemStack(Regalia.SEAL);
        p.setItemInHand(InteractionHand.MAIN_HAND,seal);
        Regalia.pacify(p,other,InteractionHand.MAIN_HAND);
        h.assertTrue(p.getCooldowns().isOnCooldown(seal),"Missing seal cooldown");
        h.assertTrue(!other.vulnerable(),"Seal alone allowed extraction");
        RipperAlarm.ring(level,other.blockPosition());
        h.assertTrue(other.vulnerable() && !other.investigating(),"Pacified Ripper should be stunned without pursuing");
        for (int i=0;i<240;i++) other.customServerAiStep(level);
        RipperAlarm.ring(level,other.blockPosition());
        h.assertTrue(other.investigating(),"Pacified Ripper did not recover");
        other.discard();
        h.succeed();
    }

    private static void carryToTomb(GameTestHelper h,Regent r,LivingEntity body) {
        boolean pickedUp=false;
        for (int i=0;i<450 && !Burial.resting(body);i++) {
            r.tickCount++;
            r.customServerAiStep(h.getLevel());
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (r.procession!=null) {
                pickedUp=true;
                h.assertTrue(r.procession.body==body && Spirits.carried(body) && !HostControl.vacant(body),
                        "Wrong or possessable captive");
                r.procession.follow();
                h.assertTrue(Spirits.carried(body),"Dropped the captive in transit");
            }
        }
        h.assertTrue(pickedUp && Burial.resting(body) && !Spirits.carried(body) && HostControl.vacant(body),
                "No delivery, picked up="+pickedUp+" Regent "+r.position()+" body "+body.position());
    }

    @GameTest public void liftDraugrAwayFromWall(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(105);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        var body=h.spawn(WastesMobs.DRAUGR,1,2,2);
        var head=at.north(5);
        level.setBlockAndUpdate(head,OPEN.part(Direction.EAST,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.east(),OPEN.part(Direction.EAST,Sarcophagus.Section.FOOT));
        for (int x=-3;x<=3;x++) for (int y=0;y<4;y++)
            level.setBlockAndUpdate(at.offset(x,y,1),Blocks.NETHER_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(at.below(),Blocks.NETHER_BRICKS.defaultBlockState());
        var seat=Vec3.atBottomCenterOf(at);
        body.snapTo(seat,180,0);
        body.rest();
        body.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
        r.snapTo(seat.add(0,0,-.5),0,0);
        h.assertTrue(body.posture()==Draugr.SLUMPED && r.hasLineOfSight(body)
                && level.noCollision(r,r.getBoundingBox())
                && !level.noCollision(body,RegentCradle.at(0).bounds(r.position(),0)),"Expected a blocked first lift");
        r.customServerAiStep(level);
        h.assertTrue(r.procession==null && !Spirits.carried(body) && body.posture()==Draugr.SLUMPED
                && !body.isNoGravity() && body.position().equals(seat),"Grabbed a seated Draugr through the wall");
        carryToTomb(h,r,body);
        h.assertTrue(body.posture()==Draugr.INTERRED && body.getAttachedOrThrow(WastesMobs.TOMB).equals(head)
                && body.getMainHandItem().is(Items.IRON_SWORD),"Lost the Draugr or its equipment");
        r.discard();
        body.discard();
        h.succeed();
    }

    @GameTest public void skipBoxedInDraugr(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(120);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        var body=h.spawn(WastesMobs.DRAUGR,1,2,2);
        var head=at.north(5);
        level.setBlockAndUpdate(head,OPEN.part(Direction.EAST,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.east(),OPEN.part(Direction.EAST,Sarcophagus.Section.FOOT));
        for (int x=-2;x<=2;x++) for (int z=-2;z<=1;z++) for (int y=0;y<4;y++)
            if (Math.abs(x)==2 || z==-2 || z==1)
                level.setBlockAndUpdate(at.offset(x,y,z),Blocks.NETHER_BRICKS.defaultBlockState());
        var seat=Vec3.atBottomCenterOf(at);
        body.snapTo(seat,180,0);
        body.rest();
        r.snapTo(seat.add(0,0,-.5),0,0);
        h.assertTrue(FuneralProcession.findBody(r)==body && level.noCollision(r,r.getBoundingBox()),
                "Expected the seated Draugr to be a visible candidate");
        r.customServerAiStep(level);
        h.assertTrue(r.procession==null && body.posture()==Draugr.SLUMPED && body.position().equals(seat)
                && HostControl.vacant(body),"Disturbed a body with no room to lift it");
        r.tickCount+=599;
        h.assertTrue(FuneralProcession.findBody(r)==null,"Repeated an impossible pickup");
        r.tickCount++;
        h.assertTrue(FuneralProcession.findBody(r)==body,"Never reconsidered the skipped Draugr");
        r.discard();
        body.discard();
        h.succeed();
    }

    @GameTest public void blockedCarryFinishesAtTheChosenTomb(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(215);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at),0,0);
        var near=h.spawn(WastesMobs.DRAUGR,1,2,2);
        var other=h.spawn(WastesMobs.DRAUGR,1,2,3);
        near.snapTo(r.position().add(0,0,1.5));
        other.snapTo(r.position().add(0,0,-2));
        var head=at.east(5);
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        r.customServerAiStep(level);
        h.assertTrue(r.procession!=null && r.procession.body==near,"Did not approach the nearest vacant Draugr");
        // The arms can swing through solid blocks while the Regent stays clear.
        var block=BlockPos.containing(RegentCradle.at(0).center(r.position(),r.getYRot()));
        level.setBlockAndUpdate(block,Blocks.NETHER_BRICKS.defaultBlockState());
        r.procession.follow();
        h.assertTrue(r.procession!=null && near.noPhysics && near.getBoundingBox().getSize()==0
                && !near.isPickable() && !near.canBeHitByProjectile(),"Cradle retained a hitbox or dropped the body");
        level.removeBlock(block,false);
        level.removeBlock(head,false);
        r.customServerAiStep(level);
        h.assertTrue(Spirits.carried(near),"Abandoned the trip when the sarcophagus broke");
        for (int i=0;i<180 && r.procession!=null;i++) {
            r.tickCount++;
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (r.procession!=null) r.procession.follow();
        }
        h.assertTrue(r.procession==null && near.posture()==Draugr.SLUMPED && !near.isNoGravity()
                && !near.noPhysics && near.isPickable() && near.getBoundingBox().getSize()>0
                && HostControl.vacant(near) && r.distanceToSqr(Vec3.atCenterOf(head))<8
                && !Burial.resting(near),"Did not release beside the broken tomb "+r.position());
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        h.assertTrue(FuneralProcession.findBody(r)==other,"Regent immediately selected the same failed pickup");
        carryToTomb(h,r,other);
        h.assertTrue(!Burial.inCustody(near) && r.deferred(near),"Grabbed the first body again");
        near.discard();
        other.discard();
        r.discard();
        h.succeed();
    }

    @GameTest public void occupiedTombDropsBodyBeforeItsSpiritReturns(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(188);
        var head=at.east(5);
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at),0,0);
        var mob=h.spawn(EntityTypes.PILLAGER,1,2,2);
        mob.snapTo(r.position().add(0,0,1.5));
        mob.setNoAi(false);
        h.assertTrue(Ripper.ripSoul(mob,r),"No extraction");
        r.procession=FuneralProcession.begin(r,mob);
        h.assertTrue(r.procession!=null,"No pickup");
        r.start(Regent.Move.CARRY);
        r.procession.follow();
        var occupant=h.spawn(WastesMobs.DRAUGR,1,2,3);
        Burial.still(occupant);
        Burial.lay(occupant,head,Direction.NORTH);
        for (int i=0;i<100;i++) LooseSouls.tick();
        h.assertTrue(Spirits.carried(mob),"Soul interrupted the procession");
        for (int i=0;i<150 && r.procession!=null;i++) {
            r.tickCount++;
            r.procession.tick();
            r.move(MoverType.SELF,r.getDeltaMovement());
            if (r.procession!=null) r.procession.follow();
            LooseSouls.tick();
        }
        h.assertTrue(!Burial.inCustody(mob) && mob.distanceToSqr(Vec3.atCenterOf(head))<10
                && Burial.resting(occupant) && mob.isPickable() && !mob.noPhysics,"Displaced a tomb occupant or dropped early");
        for (int i=0;i<40;i++) LooseSouls.tick();
        h.assertTrue(mob.hasAttached(SoulWastes.EMPTY),"Spirit returned during the drop");
        for (int i=0;i<100;i++) LooseSouls.tick();
        h.assertTrue(!mob.hasAttached(SoulWastes.EMPTY) && !mob.isNoAi(),"Failed to restore the surviving spirit");
        r.discard();
        mob.discard();
        occupant.discard();
        h.succeed();
    }

    @GameTest public void retrieveEmptyHost(GameTestHelper h) {
        var level=h.getLevel();
        var a=arena(h,170);
        var r=a.boss;
        a.player.setGameMode(GameType.SPECTATOR);
        var mob=h.spawn(EntityTypes.PILLAGER,1,2,2);
        mob.snapTo(r.position().add(0,0,5));
        mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        LooseSouls.empty(mob);
        var first=a.base.offset(GrandShaft.BERTHS[0]);
        var interred=h.spawn(WastesMobs.DRAUGR,1,2,1);
        interred.snapTo(Vec3.atBottomCenterOf(first).add(0,3/16.0,0));
        interred.rest();
        carryToTomb(h,r,mob);
        var second=a.base.offset(GrandShaft.BERTHS[1]);
        h.assertTrue(mob.getAttachedOrThrow(WastesMobs.TOMB).equals(second)
                && interred.posture()==Draugr.INTERRED,"Stacked two occupants");
        var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        mob.saveWithoutId(data);
        mob.discard();
        var loaded=EntityTypes.PILLAGER.create(level,EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
        level.addFreshEntity(loaded);
        loaded.tick();
        h.assertTrue(Burial.resting(loaded) && loaded.getBoundingBox().getZsize()>1.7
                && loaded.requiresCustomPersistence() && loaded.getMainHandItem().is(Items.CROSSBOW)
                && !FuneralProcession.available(loaded),
                "Reload lost the host, its weapon, or its resting pose");
        var soul=h.spawn(WastesMobs.SOUL,1,2,1);
        soul.snapTo(loaded.position());
        LostSouls.invade(soul,loaded);
        h.assertTrue(Spirits.occupied(loaded) && !Burial.resting(loaded) && loaded.getBoundingBox().getYsize()>1.7,
                "A returning occupant could not rise");
        LostSouls.consume(loaded);
        loaded.discard();
        interred.discard();
        r.discard();
        h.succeed();
    }

    @GameTest public void regentBuriesOwnVictim(GameTestHelper h) {
        var a=arena(h,274);
        a.player.setGameMode(GameType.SPECTATOR);
        var victim=h.spawn(EntityTypes.VILLAGER,2,2,2);
        victim.snapTo(a.boss.position().add(0,0,2));
        a.boss.prey=victim;
        for (int i=0;i<50 && a.boss.procession==null;i++) {
            a.boss.tickCount++;
            a.boss.customServerAiStep(h.getLevel());
            a.boss.move(MoverType.SELF,a.boss.getDeltaMovement());
        }
        h.assertTrue(a.boss.procession!=null && !a.boss.hasAttached(WastesMobs.FEEDING),
                "Extraction counted as a kill or failed to lift the host");
        var loose=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new AABB(a.base).inflate(12),e->SoulWastes.form(e)==SoulWastes.LOOSE && e.getType()==victim.getType());
        h.assertTrue(loose.size()==1,"Grasp lost the villager's soul");
        var spirit=loose.getFirst();
        // Stay in the central vertical lane. At X=-2 the spirit's eyes
        // would be embedded in the first bridge, out of line of sight.
        spirit.snapTo(a.boss.position().add(0,.5,-1.65));
        h.assertTrue(a.boss.hasLineOfSight(spirit),"Villager spirit spawned behind cover");
        carryToTomb(h,a.boss,victim);
        h.assertTrue(victim.hasAttached(SoulWastes.EMPTY) && victim.isAlive() && victim.isNoAi()
                && spirit.isRemoved() && a.boss.hasAttached(WastesMobs.FEEDING),
                "Regent did not eat the nearby loose soul and finish the burial");
        victim.discard();
        a.boss.discard();
        h.succeed();
    }

    private static int bursts(SpiritTests.Session session) {
        int count=0;
        for (Object packet;(packet=session.channel().readOutbound())!=null;)
            if (packet instanceof ClientboundLevelParticlesPacket particles
                    && particles.particle()==SoulWastes.ECTOPLASM) count++;
        return count;
    }

    @GameTest public void spiritSwatAndFeeding(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(235);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at),0,0);
        var head=at.east(6);
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        var body=h.spawn(WastesMobs.DRAUGR,1,2,2);
        body.snapTo(r.position().add(0,0,1.5));
        r.procession=FuneralProcession.begin(r,body);
        h.assertTrue(r.procession!=null,"No pickup");
        r.start(Regent.Move.CARRY);
        int action=r.getAttachedOrThrow(WastesMobs.ACTION);
        var witness=SpiritTests.connect(h,2);
        witness.player().setGameMode(GameType.SPECTATOR);
        witness.player().snapTo(r.position().add(4,0,0));
        var larva=h.spawn(WastesMobs.LARVA,1,1,1);
        larva.snapTo(r.getEyePosition());
        for (int i=0;i<10;i++) r.customServerAiStep(level);
        h.assertTrue(!r.hasAttached(WastesMobs.SWAT) && larva.isAlive(),"Swatted a maggot");
        var soul=h.spawn(WastesMobs.SOUL,1,1,1);
        soul.snapTo(r.position().add(0,1.6,-2));
        for (int i=0;i<2;i++) r.customServerAiStep(level);
        h.assertTrue(r.hasAttached(WastesMobs.SWAT),"Ignored a spirit behind the cradle");
        // Cover between release and impact must still block contact.
        for (int i=0;i<4;i++) r.customServerAiStep(level);
        var wall=at.north().above();
        level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(wall.above(),Blocks.STONE.defaultBlockState());
        for (int i=0;i<14;i++) r.customServerAiStep(level);
        h.assertTrue(soul.isAlive() && bursts(witness)==0 && !r.hasAttached(WastesMobs.FEEDING),
                "Connected through cover or fed on a miss");
        level.removeBlock(wall,false);
        level.removeBlock(wall.above(),false);
        for (int i=0;i<15 && soul.isAlive();i++) {
            r.customServerAiStep(level);
            r.move(MoverType.SELF,r.getDeltaMovement());
            r.procession.follow();
        }
        h.assertTrue(soul.isRemoved() && bursts(witness)==1 && larva.isAlive() && r.hasAttached(WastesMobs.FEEDING),
                "Expected one burst on a successful swat");
        h.assertTrue(r.getX()>at.getX()+.5 && r.action()==Regent.Move.CARRY
                && r.getAttachedOrThrow(WastesMobs.ACTION)==action && Spirits.carried(body),
                "Swat reset transport or stopped the Regent");
        r.setAttached(WastesMobs.FEEDING,(int)level.getGameTime()-SoulFeast.DURATION);
        SoulFeast.expire(r);
        h.assertTrue(!r.hasAttached(WastesMobs.FEEDING),"Mouth effect never expired");
        carryToTomb(h,r,body);
        r.discard();
        larva.discard();
        body.discard();
        h.succeed();
    }

    @GameTest public void patrolHuntsSpiritsAndSparesMaggots(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(261);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at),0,0);
        var larva=h.spawn(WastesMobs.LARVA,1,1,1);
        larva.snapTo(r.getEyePosition());
        var lost=h.spawn(WastesMobs.SOUL,1,2,1);
        lost.snapTo(r.position().add(0,1,2));
        r.tickCount=5;
        r.customServerAiStep(level);
        h.assertTrue(r.prey==lost,"Patrolling Regent ignored a Lost Soul");
        for (int i=0;i<36 && lost.isAlive();i++) r.customServerAiStep(level);
        h.assertTrue(lost.isRemoved() && larva.isAlive() && r.hasAttached(WastesMobs.FEEDING),"Wrong spirit caught");
        r.discard();
        larva.discard();
        h.succeed();
    }

    @GameTest public void onlyLethalSpiritHitsFeed(GameTestHelper h) {
        var player=SpiritTests.player(h,1.5);
        var r=h.spawn(WastesMobs.RIPPER,1,2,2);
        var pos=Vec3.atBottomCenterOf(h.absolutePos(BlockPos.ZERO).above(260));
        player.snapTo(pos);
        r.snapTo(pos.add(1,0,0));
        h.assertTrue(Spirits.separate(player,false),"Cannot separate the player");
        h.assertTrue(r.hitSpirit(h.getLevel(),player,4) && !r.hasAttached(WastesMobs.FEEDING),
                "Fed on a surviving player");
        player.setInvulnerableTime(0);
        player.setHealth(1);
        r.hitSpirit(h.getLevel(),player,5);
        h.assertTrue(player.isDeadOrDying() && r.hasAttached(WastesMobs.FEEDING),"Missed player spirit death");
        r.discard();
        h.succeed();
    }

    @GameTest public void undeadBurialAndRelease(GameTestHelper h) {
        var level=h.getLevel();
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(145);
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at));
        var mob=h.spawn(EntityTypes.ZOMBIE,1,2,2);
        mob.setNoAi(false);
        mob.snapTo(r.position().add(0,0,2));
        var head=at.east(4);
        level.setBlockAndUpdate(head,OPEN.part(Direction.NORTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.north(),OPEN.part(Direction.NORTH,Sarcophagus.Section.FOOT));
        carryToTomb(h,r,mob);
        h.assertTrue(mob.isNoAi() && mob.isNoGravity() && mob.getYRot()==Direction.NORTH.toYRot(),
                "Undead did not lie still facing the foot of the tomb");
        level.removeBlock(head.north(),false);
        Burial.tick(mob);
        h.assertTrue(!Burial.resting(mob) && !mob.isNoAi() && !mob.isNoGravity(),"Broken tomb left zombie frozen");
        mob.discard();
        r.discard();
        h.succeed();
    }

    @GameTest public void looseSoulReclaimsCaptive(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(115);
        p.snapTo(Vec3.atBottomCenterOf(at.west(3)));
        var r=h.spawn(WastesMobs.REGENT,1,2,1);
        r.setNoAi(false);
        r.bind(at.below(2));
        r.snapTo(Vec3.atBottomCenterOf(at));
        var mob=h.spawn(EntityTypes.COW,2,2,1);
        mob.snapTo(r.position().add(0,0,2));
        mob.setNoAi(false);
        mob.setNoGravity(false);
        h.assertTrue(LooseSouls.rip(mob,p),"Scythe did not leave a body");
        h.assertTrue(FuneralProcession.begin(r,mob)==null && !Spirits.carried(mob),
                "Regent grabbed a host without an empty tomb");
        var head=at.west(4);
        level.setBlockAndUpdate(head,OPEN.part(Direction.SOUTH,Sarcophagus.Section.HEAD));
        level.setBlockAndUpdate(head.south(),OPEN.part(Direction.SOUTH,Sarcophagus.Section.FOOT));
        r.procession=FuneralProcession.begin(r,mob);
        h.assertTrue(r.procession!=null && mob.requiresCustomPersistence() && !HostControl.available(mob),
                "Regent could not carry an extracted animal");
        r.procession.follow();
        LooseSouls.reclaim(mob);
        h.assertTrue(r.procession==null && !Spirits.carried(mob) && !mob.isNoAi() && !mob.isNoGravity()
                && !mob.hasAttached(SoulWastes.EMPTY) && !FuneralProcession.available(mob),
                "Returning soul left the animal suspended or available for another burial");
        mob.discard();
        r.discard();
        h.succeed();
    }
}
