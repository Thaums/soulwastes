package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;

import java.util.Comparator;

/** A guide refers to an unopened remains loot table, never to player storage. */
final class RemainsGuide {
    private final LostSoul soul;
    private BlockPos grave;
    private Vec3 waypoint;
    private int blink, rest, ascent, retry;
    private boolean arrived;

    RemainsGuide(LostSoul soul) { this.soul = soul; }

    void bind(BlockPos pos) {
        grave = pos.immutable();
        arrived = false;
    }

    void save(ValueOutput out) {
        if (grave != null) out.store("Remains", BlockPos.CODEC, grave);
        out.putBoolean("Arrived", arrived);
        out.putInt("Ascent", ascent);
    }

    void load(ValueInput in) {
        grave = in.read("Remains", BlockPos.CODEC).orElse(null);
        arrived = grave != null && in.getBooleanOr("Arrived", false);
        ascent = in.getIntOr("Ascent", 0);
    }

    private static boolean target(CursedChest.Storage chest) {
        return Ruins.REMAINS.equals(chest.getLootTable()) || Ruins.SEALED.equals(chest.getLootTable());
    }

    private boolean seek(ServerLevel level) {
        if (grave != null) {
            if (!level.hasChunkAt(grave)) return false;
            if (level.getBlockEntity(grave) instanceof CursedChest.Storage c && target(c))
                return true;
            arrived = false;
            grave = null;
        }
        if (soul.tickCount < retry) return false;
        retry = soul.tickCount + 60;
        double best = 48 * 48;
        var here = soul.chunkPosition();
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            var chunk = level.getChunkSource().getChunkNow(here.x()+dx, here.z()+dz);
            if (chunk == null) continue;
            for (var e : chunk.getBlockEntities().values()) {
                if (!(e instanceof CursedChest.Storage chest) || !target(chest)) continue;
                var pos = e.getBlockPos();
                double d = pos.distToCenterSqr(soul.position());
                if (d >= best || Math.abs(pos.getY()-soul.getY()) > 13) continue;
                best = d;
                bind(pos);
            }
        }
        return grave != null;
    }

    boolean blocksCapture(ServerPlayer player) {
        if (ascent > 0) return true;
        if (!arrived && (blink > 0 || seek(player.level()))) {
            player.sendOverlayMessage(Component.translatable("soulwastes.kind_guiding"));
            return true;
        }
        return false;
    }

    private Vec3 destination(ServerLevel level) {
        // Stay on the player's side of a sealed tomb. Do not blink out
        // of sight through the glass before the player has found the entry.
        if (level.getBlockEntity(grave) instanceof CursedChest.Storage c && Ruins.SEALED.equals(c.getLootTable())) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                var window=grave.relative(dir,DeepPlan.Room.SEALED.radius);
                if (!level.hasChunkAt(window)) continue;
                var state=level.getBlockState(window);
                if (!state.is(SoulBlocks.GLASS) && !state.is(SoulBlocks.WARD)) continue;
                var outside=Vec3.atBottomCenterOf(window.relative(dir)).add(0,0.52,0);
                if (room(level,outside)) return outside;
            }
        }
        var top = grave.above();
        while (!level.isEmptyBlock(top) && top.getY() < grave.getY() + 8) top = top.above();
        var pos = Vec3.atBottomCenterOf(top).add(0, 0.32, 0);
        return room(level, pos) ? pos : null;
    }

    private boolean room(ServerLevel level, Vec3 point) {
        var box = soul.getBoundingBox().move(point.subtract(soul.position()));
        return level.hasChunkAt(BlockPos.containing(point)) && level.getWorldBorder().isWithinBounds(box)
                && level.noCollision(soul, box) && !level.containsAnyLiquid(box);
    }

    private Vec3 next(ServerLevel level, Vec3 goal) {
        Vec3 delta = goal.subtract(soul.position());
        if (delta.lengthSqr() <= 49) return goal;
        var step = delta.normalize();
        for (int distance : new int[]{6, 5, 7, 4, 8}) {
            var point = soul.position().add(step.scale(distance));
            for (int dy : new int[]{0, 1, -1, 2, -2, 3}) {
                var test = point.add(0,dy,0);
                if (test.distanceToSqr(goal) < delta.lengthSqr() && room(level, test)) return test;
            }
        }
        return null;
    }

    boolean moving() { return blink > 0 || ascent > 0; }

    boolean tick(ServerLevel level, ServerPlayer player) {
        if (ascent > 0) {
            soul.noPhysics = true;
            soul.setDeltaMovement(0,0.12,0);
            if (--ascent == 10) soul.setAttached(WastesMobs.POSE, LostSoul.PASSING);
            if (ascent == 0) {
                Spirits.burst(soul);
                soul.discard();
            }
            return true;
        }
        if (blink > 0) {
            soul.setDeltaMovement(Vec3.ZERO);
            if (--blink == 5) soul.setInvisible(true);
            if (blink == 0) {
                if (room(level, waypoint)) soul.snapTo(waypoint);
                soul.setInvisible(false);
                soul.setNature(LostSouls.Nature.KIND);
                level.sendParticles(ParticleTypes.SOUL, soul.getX(),soul.getY(),soul.getZ(),6,0.14,0.24,0.14,0.012);
                rest = 6;
            }
            return true;
        }
        if (player == null && grave == null || !seek(level)) return false;
        var goal = destination(level);
        if (goal == null) return false;
        if (player != null) WastesMobs.face(soul, player.position().subtract(soul.position()));
        if (soul.position().distanceToSqr(goal) < 0.16 || arrived) {
            arrived = true;
            WastesMobs.fly(soul, goal, 0.13);
            return true;
        }
        soul.setDeltaMovement(Vec3.ZERO);
        if (rest > 0) rest--;
        if (rest == 0 && player != null && soul.distanceToSqr(player) <= 12.25 && soul.hasLineOfSight(player)) {
            waypoint = next(level, goal);
            if (waypoint != null) {
                blink = 9;
                soul.setAttached(WastesMobs.POSE, LostSoul.PASSING);
                level.sendParticles(ParticleTypes.SOUL, soul.getX(),soul.getY(),soul.getZ(),6,0.14,0.24,0.14,0.012);
            }
        }
        return true;
    }

    static void opened(ServerPlayer player, BlockPos grave) {
        if (player.isSpectator()) return;
        var level = player.level();
        level.getEntitiesOfClass(LostSoul.class, new AABB(grave).inflate(7,10,7),
                e -> e.isAlive() && e.nature() == LostSouls.Nature.KIND && e.guide.arrived
                        && grave.equals(e.guide.grave) && e.guide.ascent == 0).stream()
                .min(Comparator.comparingDouble(e -> grave.distToCenterSqr(e.position())))
                .ifPresent(e -> e.guide.thank(player));
    }

    private void thank(ServerPlayer p) {
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (!stack.is(Items.GLASS_BOTTLE)) continue;
            var filled = new ItemStack(LostSouls.bottles.get(LostSouls.Nature.KIND));
            stack.shrink(1);
            if (stack.isEmpty()) inventory.setItem(i, filled);
            else if (!inventory.add(filled)) Possessions.spill(p, filled, p.position());
            p.sendOverlayMessage(Component.translatable("soulwastes.kind_bottle"));
            Spirits.burst(soul);
            soul.discard();
            return;
        }
        ExperienceOrb.award(p.level(), p.position(), 15);
        p.sendOverlayMessage(Component.translatable("soulwastes.kind_farewell"));
        ascent = 25;
        grave = null;
        arrived = false;
    }
}
