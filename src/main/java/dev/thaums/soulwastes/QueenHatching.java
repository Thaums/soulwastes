package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A short, interruptible visit to an intact clutch. Eggs themselves never tick. */
final class QueenHatching {
    private BlockPos target;
    private Vec3 perch, focus;
    private int timeout, tending;
    int delay;

    boolean active() { return target!=null; }
    Vec3 focus() { return focus; }

    private void select(ServerLevel level,RipperQueen queen,Vec3 home) {
        // Look only in loaded chunks of this vault. Approach perpendicular to
        // the egg so even the abdomen fits between the Queen and the stone.
        var chunk=queen.chunkPosition();
        double best=12*12;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            var nearby=level.getChunkSource().getChunkNow(chunk.x()+x,chunk.z()+z);
            if (nearby==null) continue;
            for (var entity : nearby.getBlockEntities().values()) {
                if (!(entity instanceof PhantasmalEgg.Sac egg) || egg.isRemoved()) continue;
                var pos=egg.getBlockPos();
                var face=egg.getBlockState().getValue(BlockStateProperties.FACING);
                var center=EggPose.at(pos,face).center(pos);
                if (Math.abs(center.x-home.x)>9 || Math.abs(center.z-home.z)>9) continue;
                var at=center.add(Vec3.atLowerCornerOf(face.getStep()).scale(2.4)).add(0,-queen.getBbHeight()/2,0);
                var path=at.subtract(queen.position());
                if (path.lengthSqr()>=best || !RipperSteering.clear(level,queen,queen.getBoundingBox().expandTowards(path))) continue;
                best=path.lengthSqr();
                target=pos;
                perch=at;
                focus=center;
                timeout=95;
            }
        }
    }

    Vec3 tick(ServerLevel level,RipperQueen queen,Vec3 home,boolean available) {
        if (delay>0) delay--;
        if (!available || !queen.threatened()) {
            if (active()) stop(15);
            return null;
        }
        if (!active() && delay==0) {
            select(level,queen,home);
            if (!active()) delay=30;
        }
        if (!active()) return null;
        if (--timeout<=0 || !level.hasChunkAt(target) || !level.getBlockState(target).is(SoulBlocks.EGG)) {
            stop(15);
            return null;
        }
        if (queen.distanceToSqr(perch)>.35) {
            tending=0;
            return perch;
        }
        var center=focus();
        if (level.clip(new ClipContext(queen.getBoundingBox().getCenter(),center,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,queen)).getType()!=HitResult.Type.MISS) {
            stop(20);
            return null;
        }
        if (tending%4==0) level.sendParticles(ParticleTypes.END_ROD,center.x,center.y,center.z,2,.14,.14,.14,.01);
        if (++tending==16) {
            boolean hatched=PhantasmalEgg.burst(level,target,queen);
            stop(hatched ? 180 : 15);
            return null;
        }
        return perch;
    }

    private void stop(int ticks) {
        target=null;
        tending=0;
        delay=ticks;
    }
}
