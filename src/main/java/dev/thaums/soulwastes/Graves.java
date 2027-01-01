package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Short local searches only. Never ask the chunk generator to find a grave. */
final class Graves {
    static boolean remains(ServerLevel level, BlockPos p) {
        if (!level.hasChunkAt(p)) return false;
        var state=level.getBlockState(p);
        return state.getBlock() instanceof FuneraryStone && !(state.getBlock() instanceof FuneraryStatue)
                || state.is(SoulBlocks.OSSUARY) || state.is(Blocks.SKELETON_SKULL);
    }

    static BlockPos find(ServerLevel level, Mob mob, boolean hiding) {
        var center=mob.blockPosition();
        BlockPos best=null;
        double distance=36;
        for (var q : BlockPos.betweenClosed(center.offset(-5,-2,-5),center.offset(5,2,5))) {
            double d=q.distToCenterSqr(mob.position());
            if (d>=distance || !remains(level,q)) continue;
            boolean niche=level.getBlockState(q).is(SoulBlocks.BONES) && level.getBlockState(q.above()).isSolid();
            if (hiding && !niche) continue;
            if (mob instanceof LostSoul && !niche && !level.isEmptyBlock(q.above())) continue;
            best=q.immutable();
            distance=d;
        }
        return best;
    }

    static Vec3 hover(ServerLevel level,BlockPos p) {
        return Vec3.atBottomCenterOf(p).add(0,level.getBlockState(p.above()).isSolid() ? 0.12 : 1.13,0);
    }
}
