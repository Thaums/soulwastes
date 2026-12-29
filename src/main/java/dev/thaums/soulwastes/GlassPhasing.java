package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class GlassPhasing {
    private static final AttachmentType<GlassPhasing> PRESS = AttachmentRegistry.create(SoulWastes.id("glass_press"));
    private final ServerLevel level;
    private final Direction direction;
    private final Vec3 origin;
    private final AABB start;
    private final Vec3 step;
    private final int tier;
    private Vec3 travel;
    private int age;
    private Vec3 last;

    enum Path { NONE, THROUGH, THICK }

    GlassPhasing(ServerPlayer p, Direction direction) {
        level = p.level();
        tier = PhaseEffect.tier(p);
        this.direction = direction;
        origin = last = p.position();
        start = p.getBoundingBox().deflate(0.001);
        step = Vec3.atLowerCornerOf(direction.getUnitVec3i());
        travel = step.scale(1.12 + (direction == Direction.DOWN ? p.getBbHeight() : p.getBbWidth()));
    }

    // Check the whole swept hitbox. A sliver of glass next to a solid wall
    // must never let a player bypass that wall or the world border.
    Path path(ServerPlayer p) {
        AABB contact = start.move(step.scale(0.105));
        var axis = direction.getAxis();
        double base = direction == Direction.DOWN ? p.getBbHeight() : p.getBbWidth();
        AABB sweep = start.expandTowards(step.scale(1.12 + base));
        if (!level.getWorldBorder().isWithinBounds(sweep) || sweep.minY < level.getMinY()) return Path.NONE;
        boolean touches = false;
        int first = Integer.MIN_VALUE;
        boolean thick = false;
        double needed = 0;
        for (var pos : BlockPos.betweenClosed(sweep)) {
            var state = level.getBlockState(pos);
            // The ward handles authorised movement directly. Never launch
            // or squeeze into the solid masonry beside the door.
            if (CryptWard.protectedBlock(state)) return Path.NONE;
            if (state.isAir() || tier > 0 && state.is(SoulBlocks.GLASS)) continue;
            var shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            for (var part : shape.toAabbs()) {
                var box = part.move(pos);
                if (!box.intersects(sweep)) continue;
                if (state.is(Blocks.BEDROCK) || state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN)
                        || state.is(Blocks.BARRIER) || state.is(Blocks.REINFORCED_DEEPSLATE)) return Path.NONE;
                if (tier == 0 && !state.is(SoulBlocks.GLASS)) return Path.NONE;
                if (tier == 1 && box.max(axis) - box.min(axis) > 0.5) {
                    if (box.intersects(contact)) return Path.NONE;
                    thick = true;
                    continue;
                }
                touches |= box.intersects(contact);
                int layer = axis.choose(pos.getX(), pos.getY(), pos.getZ());
                if (first == Integer.MIN_VALUE) first = layer;
                else if (layer != first) thick = true;
                needed = Math.max(needed, direction.getAxisDirection() == Direction.AxisDirection.POSITIVE
                        ? box.max(axis) - start.min(axis) : start.max(axis) - box.min(axis));
            }
        }
        if (tier > 0) travel = step.scale(needed + 0.016);
        if (!touches) return Path.NONE;
        if (thick) return Path.THICK;
        return level.noCollision(p, start.move(travel)) ? Path.THROUGH : Path.NONE;
    }

    static void reset(ServerPlayer p) {
        var press = p.removeAttached(PRESS);
        if (press != null && press.age > 3 && p.level() == press.level && p.position().distanceToSqr(press.last) < 1
                && press.level.noCollision(p, press.start)) press.move(p, press.origin);
    }

    static void tick(ServerPlayer p) {
        if (p.isSpectator() || p.isPassenger() || SoulWastes.ghost(p) || !p.isAlive()) {
            reset(p);
            return;
        }
        var keys = p.getLastClientInput();
        var dir = keys.forward() ? p.getDirection() : keys.shift() ? Direction.DOWN : null;
        var press = p.getAttached(PRESS);
        if (press == null) {
            if (dir == null) return;
            var offset = Vec3.atLowerCornerOf(dir.getUnitVec3i()).scale(0.105);
            boolean glass = PhaseEffect.tier(p) > 0;
            for (var pos : BlockPos.betweenClosed(p.getBoundingBox().deflate(0.001).move(offset)))
                if (p.level().getBlockState(pos).is(SoulBlocks.GLASS)) { glass = true; break; }
            if (!glass) return;
            press = new GlassPhasing(p, dir);
            p.setAttached(PRESS, press);
        }
        if (press.tier != PhaseEffect.tier(p)) {
            reset(p);
            return;
        }
        if (press.level != p.level() || press.last.distanceToSqr(p.position()) > 1.0 || !press.advance(p, dir))
            p.removeAttached(PRESS);
    }

    boolean advance(ServerPlayer p, Direction held) {
        Path path = path(p);
        if (path == Path.NONE || direction != held) {
            if (age > 3 && level.noCollision(p, start)) {
                move(p, origin);
                if (path == Path.THICK || tier > 0 && path == Path.THROUGH) {
                    double speed = Math.min(2.25, 0.32 + (age - 3) * 0.055);
                    if (direction == Direction.DOWN) speed *= 0.70;
                    p.setDeltaMovement(step.scale(-speed));
                    p.connection.send(new ClientboundSetEntityMotionPacket(p));
                    Spirits.burst(p);
                }
            }
            return false;
        }
        age = Math.min(age + 1, 40);
        if (age <= 3) return true;
        if (path == Path.THROUGH && age >= 12) {
            move(p, origin.add(travel));
            Spirits.burst(p);
            return false;
        }
        double depth = path == Path.THICK ? 0.48 * (1 - Math.exp(-(age - 3) / 5.0))
                : travel.length() * (age - 3) / 9.0;
        var target = origin.add(step.scale(depth));
        if (p.position().distanceToSqr(target) > 0.0001) move(p, target);
        return true;
    }

    private void move(ServerPlayer p, Vec3 pos) {
        last = pos;
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.teleportTo(pos.x, pos.y, pos.z);
    }
}
