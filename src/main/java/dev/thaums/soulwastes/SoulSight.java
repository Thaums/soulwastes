package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class SoulSight {
    // Evaluate from the camera, not the player's eyes. Third person and
    // spectator cameras may be on the opposite side of the window.
    public static boolean obscured(BlockGetter world, Vec3 camera, Vec3 target) {
        return BlockGetter.traverseBlocks(camera, target, world,
                (level, pos) -> level.getBlockState(pos).is(SoulBlocks.GLASS) ? Boolean.TRUE : null, level -> false);
    }

    public static boolean covered(Level level, BlockPos pos) {
        var cursor = pos.mutable();
        while (cursor.getY() < level.getMaxY()) {
            cursor.move(0, 1, 0);
            if (level.getBlockState(cursor).is(SoulBlocks.GLASS)) return true;
        }
        return false;
    }
}
