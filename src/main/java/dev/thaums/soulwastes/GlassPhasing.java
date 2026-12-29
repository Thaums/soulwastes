package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class GlassPhasing {
    private static final AttachmentType<GlassPhasing> PRESS = AttachmentRegistry.create(SoulWastes.id("glass_press"));
    private final ServerLevel level;
    private final Direction direction;
    private final Vec3 origin;
    private final AABB start;
    private final Vec3 step;
    private final Vec3 travel;
    private int age;
    private Vec3 last;

    enum Path { NONE, THROUGH, THICK }

    GlassPhasing(ServerPlayer p, Direction direction) {
        level = p.level();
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
        AABB sweep = start.expandTowards(travel);
        if (!level.getWorldBorder().isWithinBounds(sweep) || sweep.minY < level.getMinY()) return Path.NONE;
        boolean touches = false;
        int first = Integer.MIN_VALUE;
        boolean thick = false;
        for (var pos : BlockPos.betweenClosed(sweep)) {
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (!state.is(SoulBlocks.GLASS)) {
                var shape = state.getCollisionShape(level, pos);
                if (!shape.isEmpty() && shape.bounds().move(pos).intersects(sweep)) return Path.NONE;
                continue;
            }
            touches |= contact.intersects(new AABB(pos));
            int axis = direction.getAxis().choose(pos.getX(), pos.getY(), pos.getZ());
            if (first == Integer.MIN_VALUE) first = axis;
            else if (axis != first) thick = true;
        }
        if (!touches) return Path.NONE;
        if (thick) return Path.THICK;
        return level.noCollision(p, start.move(travel)) ? Path.THROUGH : Path.NONE;
    }

    static void tick(ServerPlayer p) {
        if (p.isSpectator() || p.isPassenger() || SoulWastes.ghost(p) || !p.isAlive()) {
            p.removeAttached(PRESS);
            return;
        }
        var keys = p.getLastClientInput();
        var dir = keys.forward() ? p.getDirection() : keys.shift() ? Direction.DOWN : null;
        var press = p.getAttached(PRESS);
        if (press == null) {
            if (dir == null) return;
            var offset = Vec3.atLowerCornerOf(dir.getUnitVec3i()).scale(0.105);
            boolean glass = false;
            for (var pos : BlockPos.betweenClosed(p.getBoundingBox().deflate(0.001).move(offset)))
                if (p.level().getBlockState(pos).is(SoulBlocks.GLASS)) { glass = true; break; }
            if (!glass) return;
            press = new GlassPhasing(p, dir);
            p.setAttached(PRESS, press);
        }
        if (press.level != p.level() || press.last.distanceToSqr(p.position()) > 1.0 || !press.advance(p, dir))
            p.removeAttached(PRESS);
    }

    boolean advance(ServerPlayer p, Direction held) {
        Path path = path(p);
        if (path == Path.NONE || direction != held) {
            if (age > 3 && level.noCollision(p, start)) {
                move(p, origin);
                if (path == Path.THICK) {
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
