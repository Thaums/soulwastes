package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public class FlightTests {
    private BlockPos wall(GameTestHelper h,int height) {
        var at=ChunkPos.containing(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(height);
        for (var p:BlockPos.betweenClosed(at.offset(1,-3,-7),at.offset(1,8,7)))
            h.getLevel().setBlock(p,Blocks.STONE.defaultBlockState(),2);
        return at;
    }

    private Vec3 touch(GameTestHelper h,BlockPos at,Mob mob) {
        mob.snapTo(Vec3.atBottomCenterOf(at).add(-1.5,0,0));
        mob.move(MoverType.SELF,new Vec3(2.5,0,0));
        mob.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(mob.horizontalCollision,"Test flyer missed wall");
        return mob.position();
    }

    @GameTest public void levelFlightAtWall(GameTestHelper h) {
        var at=wall(h,265);
        for (var type:List.of(WastesMobs.SOUL,WastesMobs.RIPPER,WastesMobs.REGENT,WastesMobs.COLLECTOR,
                WastesMobs.INFESTED_COLLECTOR,WastesMobs.QUEEN)) {
            var mob=type.create(h.getLevel(),EntitySpawnReason.TRIGGERED);
            var start=touch(h,at,mob);
            var goal=start.add(5,0,0);
            double slide=0;
            for (int i=0;i<50;i++) {
                if (mob instanceof LostSoul soul) WastesMobs.fly(soul,goal,.09);
                else ((Ripper)mob).glide(goal,.14);
                mob.move(MoverType.SELF,mob.getDeltaMovement());
                var offset=mob.position().subtract(start);
                slide=Math.max(slide,Math.abs(offset.z));
                h.assertTrue(Math.abs(offset.y)<.001 && offset.x<.001,type+" climbed the wall: "+offset);
            }
            h.assertTrue(slide>1,type+" remained pinned against a clear side passage");
            mob.discard();
        }
        h.succeed();
    }

    @GameTest public void ceilingAndLintel(GameTestHelper h) {
        var level=h.getLevel();
        var at=wall(h,237);
        // Rebuild the lower part as a passage with a lintel.
        for (var p:BlockPos.betweenClosed(at.offset(-4,-1,-7),at.offset(7,6,7))) {
            int y=p.getY()-at.getY();
            if (y==-1 || y==6) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
            else if (y<3 && p.getX()==at.getX()+1) level.removeBlock(p,false);
        }
        for (var type:List.of(WastesMobs.SOUL,WastesMobs.REGENT,WastesMobs.COLLECTOR,WastesMobs.RIPPER)) {
            var mob=type.create(level,EntitySpawnReason.TRIGGERED);
            var start=Vec3.atBottomCenterOf(at.west()).add(0,6-mob.getBbHeight(),0);
            mob.snapTo(start);
            var goal=start.add(6,0,0);
            for (int tick=0;tick<220;tick++) {
                if (mob instanceof LostSoul soul) WastesMobs.fly(soul,goal,.16);
                else ((Ripper)mob).glide(goal,.16);
                mob.move(MoverType.SELF,mob.getDeltaMovement());
            }
            h.assertTrue(mob.distanceToSqr(goal)<.25,type+" pinned under lintel at "+mob.position().subtract(start));
            mob.discard();
        }
        h.succeed();
    }

    @GameTest public void queenSkimsWall(GameTestHelper h) {
        var at=wall(h,178);
        var queen=h.spawn(WastesMobs.QUEEN,1,2,1);
        var start=touch(h,at,queen);
        // Put the center just inside the wall so that the Queen must
        // slide along it rather than following an unobstructed circle.
        queen.snapTo(start.add(2,0,0));
        queen.bind(at.below(),QueenChamber.LEGACY);
        queen.snapTo(start);
        for (int tick=0;tick<32;tick++) {
            queen.tickCount++;
            queen.customServerAiStep(h.getLevel());
            queen.move(MoverType.SELF,queen.getDeltaMovement());
            h.assertTrue(queen.getY()<=start.y+.001 && queen.getX()<=start.x+.001,"Queen climbed or crossed a wall");
        }
        h.assertTrue(Math.abs(queen.getZ()-start.z)>.65,"Queen stopped at a glancing collision");
        for (var rider:queen.getPassengers()) rider.discard();
        queen.discard();
        h.succeed();
    }

    @GameTest public void maggotsAtWall(GameTestHelper h) {
        var level=h.getLevel();
        var at=wall(h,215);
        for (boolean brood:new boolean[]{false,true}) {
            SoulLarva.spawn(level,Vec3.atBottomCenterOf(at),brood ? UUID.randomUUID() : null,null);
            var larva=level.getEntitiesOfClass(SoulLarva.class,new AABB(at).inflate(1)).getFirst();
            var start=touch(h,at,larva);
            larva.steer(level,start.add(4,0,0),.2);
            // The natural swimming wave is at most .19 * speed, blended at .3.
            h.assertTrue(Math.abs(larva.getDeltaMovement().y)<.012,"Wall overrode normal swimming motion");
            touch(h,at,larva);
            var target=h.spawn(WastesMobs.SOUL,1,2,1);
            target.snapTo(start.add(-.5,-target.getBbHeight()/2,3));
            larva.tickCount=5;
            larva.customServerAiStep(level);
            var motion=larva.getDeltaMovement();
            h.assertTrue(motion.z>.05 && Math.abs(motion.y)<.001,"Wall lifted a hunting maggot: "+motion);
            larva.discard();
            target.discard();
        }
        h.succeed();
    }

    @GameTest public void lostSoulKeepsIntentionalFlight(GameTestHelper h) {
        var at=wall(h,195);
        var soul=h.spawn(WastesMobs.SOUL,1,2,1);
        var start=touch(h,at,soul);
        WastesMobs.fly(soul,start.add(0,-2,0),.15);
        h.assertTrue(soul.getDeltaMovement().y<-.06,"Wall interrupted a deliberate descent");
        soul.setDeltaMovement(Vec3.ZERO);
        WastesMobs.fly(soul,start.add(0,2,0),.15);
        h.assertTrue(soul.getDeltaMovement().y>.06,"Wall prevented a deliberate ascent");
        soul.noPhysics=true;
        for (int i=0;i<30;i++) {
            WastesMobs.fly(soul,start.add(4,0,0),.18);
            soul.move(MoverType.SELF,soul.getDeltaMovement());
        }
        h.assertTrue(soul.getX()>start.x+3,"Fleeing soul lost its ability to phase");
        soul.discard();
        h.succeed();
    }
}
