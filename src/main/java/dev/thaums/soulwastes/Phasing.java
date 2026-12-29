package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Phasing {
    static void tick(Spirits s) {
        var p = s.player;
        if (s.phaseDelay > 0) { s.phaseDelay--; return; }
        var input = p.getLastClientInput();
        Direction dir = input.forward() ? p.getDirection() : input.shift() ? Direction.DOWN : null;
        Vec3 dest = dir == null ? null : destination(p, dir);
        if (dest == null) { s.phaseTicks = 0; return; }
        if (++s.phaseTicks >= 6) {
            p.teleportTo(dest.x, dest.y, dest.z);
            Spirits.burst(p);
            s.phaseTicks = 0;
            s.phaseDelay = 8;
        }
    }

    // Inspect the swept volume as well as the destination. This is particularly
    // important for vertical phasing, since a player is taller than one block.
    static Vec3 destination(ServerPlayer p, Direction dir) {
        var level = p.level();
        Vec3 step = new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        AABB box = p.getBoundingBox().deflate(0.001);
        if (level.noCollision(p, box.move(step.scale(0.12)))) return null;
        double length = (dir == Direction.DOWN ? p.getBbHeight() : p.getBbWidth()) + 1.13;
        Vec3 move = step.scale(length);
        AABB exit = box.move(move);
        if (!level.getWorldBorder().isWithinBounds(exit) || exit.minY < level.getMinY()
                || !level.noCollision(p, exit)) return null;
        Integer layer = null;
        for (BlockPos pos : BlockPos.betweenClosed(box.expandTowards(move))) {
            var state = level.getBlockState(pos);
            if (CryptWard.protectedBlock(state)) return null;
            if (state.getCollisionShape(level, pos).isEmpty()) continue;
            var b = state.getBlock();
            if (b == Blocks.BEDROCK || b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN || b == Blocks.BARRIER)
                return null;
            int axis = dir.getAxis().choose(pos.getX(), pos.getY(), pos.getZ());
            if (layer != null && layer != axis) return null;
            layer = axis;
        }
        return layer == null ? null : p.position().add(move);
    }

    static void launch(ServerPlayer player, Vec3 direction) {
        Vec3 step = direction.horizontal().normalize().scale(0.25);
        Vec3 offset = Vec3.ZERO;
        for (int i = 0; i < 40; i++) {
            Vec3 next = offset.add(step).add(0, i < 6 ? 0.15 : 0, 0);
            AABB box = player.getBoundingBox().move(next);
            if (!player.level().getWorldBorder().isWithinBounds(box) || !player.level().noCollision(player, box)) break;
            offset = next;
        }
        Vec3 pos = player.position().add(offset);
        player.teleportTo(pos.x, pos.y, pos.z);
    }
}
