package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Set;

public class TrapTests {
    private static BlockPos center(GameTestHelper h, int y) {
        return ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(y);
    }

    private static TombTraps traps(GameTestHelper h, BlockPos pos) {
        return new TombTraps(new RuinBuilder(h.getLevel(),new BoundingBox(pos).inflatedBy(12),pos,7));
    }

    private static void cross(Entity mob, BlockPos pos) {
        var at = Vec3.atBottomCenterOf(pos);
        mob.snapTo(at);
        mob.applyEffectsFromBlocks(at.add(0,0,-0.25),at);
    }

    @GameTest(maxTicks=52) public void trappedMausoleum(GameTestHelper h) {
        var level=h.getLevel();
        var floor=center(h,37);
        var at=floor.above(-RuinBuilder.FLOOR);
        new RuinBuilder(level,new BoundingBox(at).inflatedBy(8,21,8),at,42).build(Ruins.Kind.MAUSOLEUM);
        var lock=floor.north(5);
        var dispenser=(DispenserBlockEntity)level.getBlockEntity(lock.west(3).above());
        var seal=floor.south(4);
        h.runAfterDelay(18,()->{
            h.assertTrue(level.getBlockState(seal).is(SoulBlocks.SEAL) && !dispenser.isEmpty(),
                    "mausoleum fired while settling");
            h.assertTrue(CursedChest.locked(level,lock.above(),level.getBlockState(lock.above())),
                    "the offering was not locked");
            h.assertTrue(level.getBlockState(floor.offset(0,-3,4)).is(SoulBlocks.CHEST)
                    && level.isEmptyBlock(floor.offset(-4,0,4)),"closed ossuary entrance");
            var flyer=WastesMobs.RIPPER.create(level,net.minecraft.world.entity.EntitySpawnReason.LOAD);
            for (int step=0; step<=16; step++) {
                flyer.snapTo(new Vec3(floor.getX()-3,floor.getY()-3+step*0.25,floor.getZ()+4));
                h.assertTrue(level.noCollision(flyer),"ossuary shaft too small to fly through");
            }
            level.removeBlock(lock,false);
            level.removeBlock(floor.offset(0,2,3),false);
        });
        h.runAfterDelay(40,()->{
            h.assertTrue(dispenser.isEmpty(),"offering poison trap did not fire");
            h.assertTrue(level.getBlockState(seal).is(Blocks.SOUL_SAND),"disturbing the skull left the seal intact");
            h.succeed();
        });
    }

    @GameTest(maxTicks=48) public void separateVaultCircuits(GameTestHelper h) {
        var level=h.getLevel();
        var floor=center(h,308);
        var plan=new CatacombPlan(61);
        int vault=0;
        while (plan.room(vault)!=CatacombPlan.Room.VAULT) vault++;
        var origin=floor.offset(-CatacombPlan.x(vault),-RuinBuilder.FLOOR,-CatacombPlan.z(vault));
        new RuinBuilder(level,new BoundingBox(floor).inflatedBy(7,10,7),origin,61).build(Ruins.Kind.CATACOMBS);
        var sentries=level.getEntitiesOfClass(Ripper.class,new AABB(floor).inflate(6));
        var seal=floor.east(4).above();
        h.runAfterDelay(6,()->{
            h.assertTrue(sentries.size()==2 && sentries.stream().noneMatch(Ripper::investigating),
                    "vault guards alerted during generation");
            level.removeBlock(floor,false);
        });
        h.runAfterDelay(18,()->{
            var chest=floor.above();
            h.assertTrue(CursedChest.locked(level,chest,level.getBlockState(chest)),"second lock disconnected");
            h.assertTrue(sentries.stream().allMatch(Ripper::investigating),"sentries missed the lock alarm");
            h.assertTrue(level.getBlockState(seal).is(SoulBlocks.SEAL),"locks cross-powered");
            level.removeBlock(floor.east(),false);
        });
        h.runAfterDelay(39,()->{
            var chest=floor.above();
            h.assertTrue(!CursedChest.locked(level,chest,level.getBlockState(chest)),"chest remained locked");
            h.assertTrue(level.getBlockState(seal).is(Blocks.SOUL_SAND),"grave circuit missed the second lock");
            sentries.forEach(Entity::discard);
            h.succeed();
        });
    }

    @GameTest public void vaultFacesDoorAndGuardsSeparate(GameTestHelper h) {
        var level=h.getLevel();
        var floor=center(h,256);
        for (var door : Direction.Plane.HORIZONTAL) {
            var across=door.getClockWise();
            var site=new DeepPlan.Site(BlockPos.ZERO,DeepPlan.Room.VAULT,7,Set.of(door));
            // Cut the vault between the chest halves. Build the right half first.
            for (int side : new int[]{1,-1}) {
                var a=floor.relative(across,side>0 ? 1 : 0).relative(door,7).below(5);
                var b=floor.relative(across,side*7).relative(door,-7).above(8);
                var clip=BoundingBox.fromCorners(a,b);
                DeepCatacomb.tomb(new RuinBuilder(level,clip,floor,42),site,42,true);
            }
            var chest=floor.above();
            var right=chest.relative(across);
            var bell=chest.relative(across,-3);
            var seal=chest.relative(across,4);
            for (var at : List.of(chest,right)) {
                var state=level.getBlockState(at);
                h.assertTrue(state.is(SoulBlocks.CHEST) && state.getValue(ChestBlock.FACING)==door
                        && ChestBlock.getConnectedBlockPos(at,state).equals(at.equals(chest) ? right : chest)
                        && CursedChest.locked(level,at,state),"broken vault chest facing "+door);
            }
            h.assertTrue(level.getBlockState(bell).is(Blocks.BELL) && level.getBlockState(seal).is(SoulBlocks.SEAL)
                    && level.getBlockState(bell.below().relative(across)).getValue(RepeaterBlock.FACING)==across
                    && level.getBlockState(right.below().relative(across)).getValue(ObserverBlock.FACING)==across.getOpposite(),
                    "misaligned vault circuitry "+door);
            var pair=level.getEntitiesOfClass(Ripper.class,new AABB(floor).inflate(6));
            h.assertTrue(pair.size()==2,"wrong guard count "+pair.size());
            var posts=pair.stream().map(Entity::position).toList();
            for (int i=0;i<2;i++) {
                var guard=pair.get(i);
                h.assertTrue(guard.getDirection()==door && guard.blockPosition().relative(door,-2).distSqr(chest)==9,
                        "misplaced guard "+guard.position()+" at "+door);
                guard.getRandom().setSeed(41*door.ordinal()+i);
                guard.tickCount=1;
                if (door.getAxis()==Direction.Axis.X) guard.snapTo(Vec3.atBottomCenterOf(chest.above()));
            }
            ((BellBlock)Blocks.BELL).attemptToRing(level,bell,door);
            h.assertTrue(pair.stream().allMatch(Ripper::investigating),"missed vault bell "+door);
            int overlap=0, visited=0;
            for (int tick=0;tick<1500;tick++) {
                for (int i=0;i<2;i++) {
                    var guard=pair.get(i);
                    guard.customServerAiStep(level);
                    guard.move(MoverType.SELF,guard.getDeltaMovement());
                    if (guard.investigating() && guard.position().distanceToSqr(Vec3.atBottomCenterOf(bell))<14)
                        visited|=1<<i;
                }
                if (pair.getFirst().getBoundingBox().intersects(pair.getLast().getBoundingBox())) overlap++;
                else overlap=0;
                if (overlap>32) h.fail("stacked guards "+door+" tick "+tick+" "+pair);
            }
            h.assertTrue(visited==3,"guards missed investigation "+visited+" "+door);
            for (int i=0;i<2;i++) {
                var guard=pair.get(i);
                h.assertTrue(!guard.investigating() && guard.position().distanceToSqr(posts.get(i))<0.25
                        && guard.getDirection()==door,"guard stranded "+guard+" post "+posts.get(i));
                guard.discard();
            }
        }
        h.succeed();
    }

    @GameTest public void wireIgnoresPatrolButRingsForPlayer(GameTestHelper h) {
        var level=h.getLevel();
        var wire=center(h,178);
        var plan=new CatacombPlan(41);
        int cell=0;
        Direction dir=null;
        for (; cell<CatacombPlan.CELLS && dir==null; cell++)
            for (var d : plan.exits(cell)) if (plan.alarmCrossing(cell,d)) dir=d;
        h.assertTrue(dir!=null,"no wired patrol leg");
        cell--;
        var origin=wire.relative(dir.getOpposite(),9).offset(-CatacombPlan.x(cell),-1-RuinBuilder.FLOOR,-CatacombPlan.z(cell));
        new RuinBuilder(level,new BoundingBox(wire).inflatedBy(4),origin,41).build(Ruins.Kind.CATACOMBS);
        var guard=h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.setNoAi(false);
        var post=wire.relative(dir,4);
        guard.guard(post,List.of(wire.relative(dir.getOpposite(),4),post));
        var player=SpiritTests.player(h,1.5);
        var hook=wire.relative(dir.getClockWise(),2);
        var shooter=wire.relative(dir.getCounterClockWise(),3).above();
        var dispenser=(DispenserBlockEntity)level.getBlockEntity(shooter);
        h.runAfterDelay(6,()->{
            cross(guard,wire);
            h.assertTrue(level.getBlockState(hook).getValue(TripWireHookBlock.ATTACHED)
                    && !level.getBlockState(hook).getValue(TripWireHookBlock.POWERED)
                    && !guard.investigating() && dispenser.getItem(4).getCount()==3,"guard fired tripwire");
            cross(player,wire);
            h.assertTrue(level.getBlockState(hook).getValue(TripWireHookBlock.POWERED),"player missed wire");
            h.assertTrue(guard.investigating(),"powered hook did not ring bell");
        });
        h.runAfterDelay(14,()->{
            h.assertTrue(dispenser.getItem(4).getCount()==2,"dispenser missed its pulse");
            guard.discard();
            h.succeed();
        });
    }

    @GameTest public void spiritsHaveNoWeightOnTraps(GameTestHelper h) {
        var level=h.getLevel();
        var p=SpiritTests.player(h,1.5);
        var draugr=h.spawn(WastesMobs.DRAUGR,2,2,1);
        var soul=h.spawn(WastesMobs.SOUL,2,2,1);
        var larva=h.spawn(WastesMobs.LARVA,2,2,1);
        var wire=center(h,207);
        var plate=wire.east(3);
        var weighted=wire.west(3);
        for (var pos:List.of(wire,plate,weighted))
            level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(wire,Blocks.TRIPWIRE.defaultBlockState(),3);
        level.setBlock(plate,Blocks.STONE_PRESSURE_PLATE.defaultBlockState(),3);
        level.setBlock(weighted,Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState(),3);
        Spirits.separate(p,false);
        var origin=p.position();
        for (Entity e:List.of(soul,larva,p)) {
            cross(e,wire);
            cross(e,plate);
            cross(e,weighted);
            h.assertTrue(!level.getBlockState(wire).getValue(TripWireBlock.POWERED)
                    && !level.getBlockState(plate).getValue(PressurePlateBlock.POWERED)
                    && level.getBlockState(weighted).getValue(WeightedPressurePlateBlock.POWER)==0,
                    "Spectral contact powered a trap: "+e);
        }
        p.snapTo(origin);
        Spirits.enter(p,draugr);
        h.assertTrue(p.getAttached(SoulWastes.HOST)==WastesMobs.DRAUGR,"Failed to enter Draugr");
        cross(p,wire);
        cross(p,plate);
        cross(p,weighted);
        h.assertTrue(level.getBlockState(wire).getValue(TripWireBlock.POWERED)
                && level.getBlockState(plate).getValue(PressurePlateBlock.POWERED)
                && level.getBlockState(weighted).getValue(WeightedPressurePlateBlock.POWER)==1,
                "A possessed body should have weight and trigger all three traps");
        p.snapTo(origin);
        Spirits.disconnect(p);
        soul.discard();
        larva.discard();
        h.succeed();
    }

    @GameTest public void plateIgnoresRipperAndDropsPlayer(GameTestHelper h) {
        var level=h.getLevel();
        var floor=center(h,156);
        traps(h,floor).pit(0,0);
        var guard=h.spawn(WastesMobs.RIPPER,1,2,1);
        var player=SpiritTests.player(h,1.5);
        cross(guard,floor.north().above());
        h.assertTrue(!level.getBlockState(floor).getValue(TrapDoorBlock.OPEN),"Ripper opened pit");
        cross(player,floor.north().above());
        h.assertTrue(level.getBlockState(floor).getValue(TrapDoorBlock.OPEN),"plate did not open pit");
        guard.discard();
        h.succeed();
    }

    @GameTest(maxTicks=50) public void disarmOrAwaken(GameTestHelper h) {
        var level=h.getLevel();
        var lock=center(h,116);
        for (var p : BlockPos.betweenClosed(lock.offset(-1,0,-3),lock.offset(6,0,6)))
            level.setBlockAndUpdate(p,Blocks.NETHER_BRICKS.defaultBlockState());
        for (int z : new int[]{0,4}) {
            traps(h,lock).lock(0,z,1,TombTraps.Output.GRAVE);
            Ruins.chest(level,lock.south(z).above(),Ruins.CRYPT,8);
        }
        var seal=lock.east(3).above();
        h.runAfterDelay(8,()->{
            h.assertTrue(level.getBlockState(seal).is(SoulBlocks.SEAL),"ambush during generation");
            level.removeBlock(lock.south(4).east(2),false);
            level.removeBlock(lock.south(4),false);
            level.removeBlock(lock,false);
        });
        h.runAfterDelay(28,()->{
            h.assertTrue(level.getBlockState(seal.south(4)).is(SoulBlocks.SEAL),"disarmed lock fired");
            h.assertTrue(level.getBlockState(seal).is(Blocks.SOUL_SAND),"observer missed removal of lock");
            var ghouls=level.getEntitiesOfClass(SpoulGhoul.class,new AABB(seal).inflate(6));
            h.assertTrue(ghouls.size()==2,"expected one pair of Ghouls, got "+ghouls.size());
            h.assertTrue(ghouls.stream().anyMatch(g -> g.getAttachedOrElse(WastesMobs.POSE,0)==SpoulGhoul.EMERGE),
                    "No Ghoul emerged from the broken seal");
            for (var ghoul : ghouls) ghoul.discard();
            level.setBlockAndUpdate(lock,Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        h.runAfterDelay(46,()->{
            h.assertTrue(level.getEntitiesOfClass(SpoulGhoul.class,new AABB(seal).inflate(6)).isEmpty(),
                    "a spent seal produced more Ghouls");
            h.succeed();
        });
    }

    @GameTest(maxTicks=42) public void mausoleumPistonRetracts(GameTestHelper h) {
        var level=h.getLevel();
        var floor=center(h,67);
        var gate=floor.north();
        traps(h,floor).gate(0,0,0);
        var p=SpiritTests.player(h,1.5);
        cross(p,floor.above());
        h.runAfterDelay(6,()->{
            h.assertTrue(level.getBlockState(gate.above(2)).is(SoulBlocks.CHISELED),"piston failed to seal exit");
            p.snapTo(Vec3.atBottomCenterOf(floor.south(3).above()));
        });
        h.runAfterDelay(34,()->{
            h.assertTrue(level.getBlockState(gate.above()).is(SoulBlocks.CHISELED)
                    && level.isEmptyBlock(gate.above(2)),"piston failed to reopen exit");
            h.succeed();
        });
    }

    @GameTest public void sentriesInvestigateOneImpact(GameTestHelper h) {
        var level=h.getLevel();
        var impact=center(h,95);
        var left=h.spawn(WastesMobs.RIPPER,1,2,1);
        var right=h.spawn(WastesMobs.RIPPER,1,2,1);
        var guards=List.of(left,right);
        for (var guard : guards) {
            var post=impact.west(10).south(guard==left ? 2 : -2);
            guard.snapTo(Vec3.atBottomCenterOf(post));
            guard.guard(post,List.of(post));
            guard.setNoAi(false);
            guard.tickCount=1;
            guard.getRandom().setSeed(guard==left ? 54 : 82);
        }
        level.gameEvent(null,GameEvent.PROJECTILE_LAND,impact.east(10));
        h.assertTrue(guards.stream().noneMatch(Ripper::investigating),"Distant impact was audible");
        level.gameEvent(null,GameEvent.PROJECTILE_LAND,impact);
        h.assertTrue(guards.stream().allMatch(Ripper::investigating),"A sentry ignored the impact");
        int overlap=0, visited=0;
        for (int tick=0;tick<350;tick++) {
            for (var guard : guards) {
                guard.customServerAiStep(level);
                guard.move(MoverType.SELF,guard.getDeltaMovement());
                if (guard.investigating() && guard.distanceToSqr(Vec3.atCenterOf(impact))<15)
                    visited|=guard==left ? 1 : 2;
            }
            if (left.getBoundingBox().intersects(right.getBoundingBox())) overlap++;
            else overlap=0;
            h.assertTrue(overlap<=32,"Sentries stuck together after an impact");
        }
        h.assertTrue(visited==3 && guards.stream().noneMatch(Ripper::investigating),"Sentries failed to search");
        guards.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest public void patrolFindsRecessedBell(GameTestHelper h) {
        var level=h.getLevel();
        var start=center(h,134);
        var wire=start.east(50);
        var bell=wire.south(3).above();
        for (int x=-5;x<56;x++) for (int y=-1;y<4;y++) for (int z=-2;z<=2;z++) {
            boolean hall = Math.abs(z)<=1 && y>=0 && y<3;
            level.setBlockAndUpdate(start.offset(x,y,z),(hall ? Blocks.AIR : Blocks.NETHER_BRICKS).defaultBlockState());
        }
        traps(h,wire.west(9).below()).wire(Direction.EAST,true);
        var guard=h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.setNoAi(false);
        guard.snapTo(Vec3.atBottomCenterOf(start));
        guard.guard(start,List.of(start,start.west(3)));
        guard.tickCount=5;
        var p=SpiritTests.player(h,1.5);
        p.snapTo(guard.position().add(2,0,0));
        guard.customServerAiStep(level);
        var block=(BellBlock)Blocks.BELL;
        block.attemptToRing(level,bell,Direction.NORTH);
        guard.customServerAiStep(level);
        h.assertTrue(guard.getAttached(WastesMobs.POSE)==Ripper.WINDUP,"Bell cancelled a close attack");
        p.snapTo(guard.position().add(0,-40,0));
        guard.tickCount=1;
        h.assertTrue(guard.investigating(),"Patrol ignored a distant trap bell");
        boolean arrived=false, resumed=false;
        for (int tick=0;tick<1850;tick++) {
            guard.customServerAiStep(level);
            guard.move(MoverType.SELF,guard.getDeltaMovement());
            arrived |= guard.investigating() && guard.position().distanceToSqr(Vec3.atBottomCenterOf(wire))<9;
            resumed |= arrived && !guard.investigating() && guard.getX()<start.getX()-1;
        }
        h.assertTrue(arrived && resumed,"Patrol missed the recessed bell or failed to resume at "+guard.position());
        guard.discard();
        h.succeed();
    }

    @GameTest public void alarmThroughShaftAndBack(GameTestHelper h) {
        var level=h.getLevel();
        var hub=center(h,218);
        var post=hub.west(5);
        var bell=hub.above(5).south(6);
        for (int x=-7; x<=2; x++) for (int z=-2; z<=7; z++) for (int y=-1; y<=8; y++) {
            boolean lower=x>=-6 && x<=1 && Math.abs(z)<=1 && y>=0 && y<3;
            boolean upper=Math.abs(x)<=1 && z>=-1 && z<=6 && y>=5 && y<=7;
            boolean shaft=Math.abs(x)<=1 && Math.abs(z)<=1 && y>=0 && y<=7;
            level.setBlockAndUpdate(hub.offset(x,y,z),(lower||upper||shaft ? Blocks.AIR : Blocks.NETHER_BRICKS).defaultBlockState());
        }
        var guard=h.spawn(WastesMobs.RIPPER,1,2,1);
        guard.snapTo(Vec3.atBottomCenterOf(post));
        guard.setNoAi(false);
        guard.guard(post,List.of(post));
        guard.tickCount=1;
        level.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
        var block=(BellBlock)Blocks.BELL;
        block.attemptToRing(level,bell,Direction.NORTH);
        h.assertTrue(guard.investigating(),"ordinary bell was inaudible");
        level.setBlockAndUpdate(bell.below(),SoulBlocks.CHISELED.defaultBlockState());
        block.attemptToRing(level,bell,Direction.NORTH);
        h.assertTrue(guard.investigating(),"missed bell");
        int arrived=-1, finished=-1;
        for (int tick=0;tick<1400;tick++) {
            guard.customServerAiStep(level);
            guard.move(MoverType.SELF,guard.getDeltaMovement());
            if (arrived<0 && guard.position().distanceToSqr(Vec3.atBottomCenterOf(bell))<7) arrived=tick;
            if (!guard.investigating() && finished<0) finished=tick;
        }
        h.assertTrue(arrived>=0 && finished-arrived>=390 && finished-arrived<=830,
                "investigation missed the shaft or ended early "+arrived+"/"+finished);
        h.assertTrue(guard.position().distanceToSqr(Vec3.atBottomCenterOf(post))<0.25,
                "guard failed to return after alarm at "+guard.position());
        guard.discard();
        h.succeed();
    }
}
