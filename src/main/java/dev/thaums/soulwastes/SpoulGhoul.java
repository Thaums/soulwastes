package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.phys.*;

import java.util.Comparator;

final class SpoulGhoul extends Monster {
    static final int CRAWL = 0, SAND = 1, DIVE = 2, GRAB = 3, DORMANT = 4;
    static final float SAND_DEPTH = 1.7f;
    private static final int BITE_PERIOD = 20;
    private boolean dormant;
    private static final AttachmentType<SpoulGhoul> GRIP = AttachmentRegistry.create(SoulWastes.id("grip"));
    private ServerPlayer victim;
    private Vec3 surface;
    private BlockPos sand;
    private int locked, taps, cooldown, dive;
    private boolean jumping;
    private float depth, oldDepth, reach, oldReach;
    private float trailingYaw, oldTrailingYaw;
    private int gripTicks;

    void sleepInGrave() {
        dormant=true;
        setPersistenceRequired();
        pose(DORMANT);
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (dormant) out.putBoolean("Dormant",true);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        dormant=in.getBooleanOr("Dormant",false);
        if (dormant) pose(DORMANT);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        int pose = getAttachedOrElse(WastesMobs.POSE, CRAWL);
        oldDepth = depth;
        oldReach = reach;
        // Keep the hips behind a turn, then ease them back in line with the shoulders.
        oldTrailingYaw = trailingYaw;
        float turn = tickCount > 1 ? Mth.wrapDegrees(yBodyRot - yBodyRotO) : 0;
        trailingYaw = Math.clamp(0.74f * (trailingYaw + turn), -32, 32);
        float target = pose == DIVE ? 22 : pose == SAND ? SAND_DEPTH : 0;
        depth = Mth.approach(depth, target, pose == DIVE ? 4 : depth > SAND_DEPTH ? 2.5f : 0.35f);
        gripTicks = pose == GRAB ? gripTicks + 1 : 0;
        reach = Mth.approach(reach, pose == GRAB ? 1 : 0, 0.22f);
    }

    float depth(float delta) { return Mth.lerp(delta, oldDepth, depth); }
    float reach(float delta) { return Mth.lerp(delta, oldReach, reach); }
    float trailingYaw(float delta) { return Mth.lerp(delta, oldTrailingYaw, trailingYaw) * Mth.DEG_TO_RAD; }

    // Time the snap from the start of this grip, independently of the mob's age.
    float bite(float delta) {
        if (gripTicks == 0) return 0;
        float phase = (gripTicks - 1 + delta) % BITE_PERIOD;
        float open = Math.min(1, Math.min(phase / 5, (BITE_PERIOD - phase) / 2));
        return 1 - open * open * (3 - 2 * open);
    }

    SpoulGhoul(EntityType<? extends SpoulGhoul> type, Level level) {
        super(type, level);
        xpReward = 6;
    }

    private static boolean soft(LevelAccessor level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof SoulSandBlock;
    }

    @Override public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        return level.getDifficulty() != Difficulty.PEACEFUL && soft(level, blockPosition().below());
    }

    private boolean inSand() { return soft(level(), getOnPos()) || soft(level(), blockPosition().below()); }

    @Override protected float getBlockSpeedFactor() { return inSand() ? 1 : super.getBlockSpeedFactor(); }

    @Override public void knockback(double strength, double x, double z, DamageSource source, float factor, boolean force) {
        if (!inSand()) super.knockback(strength, x, z, source, factor, force);
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (dive > 0 && inSand() && source.getEntity() != null) return false;
        boolean hit = super.hurtServer(level, source, amount);
        if (hit) dormant=false;
        if (hit && victim == null && inSand() && cooldown == 0) dive = 14;
        return hit;
    }

    static void checkGrip(ServerPlayer player) {
        var ghoul = player.getAttached(GRIP);
        if (ghoul != null && (!ghoul.isAlive() || ghoul.isNoAi() || ghoul.level() != player.level()
                || SoulWastes.ghost(player) || !WastesMobs.prey(player) || player.distanceToSqr(ghoul) > 25))
            release(player);
    }

    static void release(ServerPlayer p) {
        var ghoul = p.removeAttached(GRIP);
        if (ghoul == null) return;
        if (p.isAlive() && ghoul.surface != null && p.level() == ghoul.level() && p.distanceToSqr(ghoul) <= 25) {
            var top = ghoul.surface;
            if (p.level().noCollision(p, p.getBoundingBox().move(top.subtract(p.position())).deflate(0.001)))
                p.teleportTo(top.x, top.y, top.z);
        }
        ghoul.victim = null;
        ghoul.cooldown = 60;
        ghoul.surface = null;
        ghoul.locked = ghoul.taps = 0;
    }

    private void pose(int pose) {
        if (getAttachedOrElse(WastesMobs.POSE, CRAWL) != pose) setAttached(WastesMobs.POSE, pose);
    }

    private BlockPos nearestSand(ServerPlayer p) {
        var below = BlockPos.containing(p.position().add(0, -0.2, 0));
        BlockPos best = null;
        double distance = 25;
        for (var pos : BlockPos.betweenClosed(below.offset(-4, -1, -4), below.offset(4, 0, 4))) {
            double d = pos.distToCenterSqr(p.position());
            if (d >= distance || !soft(level(), pos)) continue;
            var target = Vec3.atBottomCenterOf(pos).add(0, 1, 0);
            if (level().noCollision(p, p.getBoundingBox().move(target.subtract(p.position())).deflate(0.001))) {
                best = pos.immutable();
                distance = d;
            }
        }
        return best;
    }

    private void drag(ServerLevel level) {
        var p = victim;
        checkGrip(p);
        if (victim == null) return;
        boolean jump = p.getLastClientInput().jump();
        if (jump && !jumping && ++taps >= 4) { release(p); return; }
        jumping = jump;
        pose(GRAB);
        WastesMobs.face(this, p.position().subtract(position()));
        if (++locked % BITE_PERIOD == 0) {
            p.hurtServer(level, damageSources().mobAttack(this), 2);
            if (!p.isAlive()) { release(p); return; }
        }
        if (sand == null || !soft(level, sand)) {
            if (surface != null || locked >= 60) { release(p); return; }
            if (locked % 10 == 1) sand = nearestSand(p);
            p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
            return;
        }
        Vec3 top = Vec3.atBottomCenterOf(sand).add(0, 0.875, 0);
        var diff = top.subtract(p.position()).horizontal();
        if (surface == null && diff.lengthSqr() > 0.012) {
            if (locked > 80) { release(p); return; }
            var step = diff.normalize().scale(0.105);
            if (level.noCollision(p, p.getBoundingBox().move(step).deflate(0.001))) {
                p.teleportTo(p.getX() + step.x, p.getY(), p.getZ() + step.z);
                setDeltaMovement(step.x, getDeltaMovement().y, step.z);
            }
            return;
        }
        if (surface == null) surface = top;
        int depth = soft(level, sand.below()) ? 2 : 1;
        double y = Math.max(sand.getY() + 1 - depth, Math.min(top.y, p.getY() - 0.055));
        var box = p.getBoundingBox().move(top.x - p.getX(), y - p.getY(), top.z - p.getZ()).deflate(0.001);
        for (var at : BlockPos.betweenClosed(box)) {
            if (!soft(level, at) && !level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
                release(p);
                return;
            }
        }
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.teleportTo(top.x, y, top.z);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (dormant) {
            if (tickCount%5!=0 || level.getBlockState(BlockPos.containing(position().add(0,0.25,0))).is(SoulBlocks.BONES)
                    && level.players().stream().noneMatch(p -> WastesMobs.prey(p) && !SoulWastes.ghost(p)
                        && distanceToSqr(p)<16 && hasLineOfSight(p))) return;
            dormant=false;
            playSound(SoundEvents.SOUL_ESCAPE,0.6f,0.7f);
        }
        if (victim != null) { drag(level); return; }
        if (cooldown > 0) cooldown--;
        boolean digging = inSand();
        if (dive > 0) dive--;
        pose(digging ? dive > 0 ? DIVE : SAND : CRAWL);
        if (cooldown > 0) return;
        var p = level.players().stream().filter(player -> WastesMobs.prey(player) && !SoulWastes.ghost(player)
                && !player.hasAttached(GRIP) && distanceToSqr(player) < Math.pow(14 * PhaseEffect.visibility(player), 2)
                && hasLineOfSight(player)).min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (p == null) return;
        var dir = p.position().subtract(position()).horizontal().normalize();
        WastesMobs.face(this, dir);
        if (distanceToSqr(p) < 2.4 && dive == 0) {
            victim = p;
            p.setAttached(GRIP, this);
            jumping = p.getLastClientInput().jump();
            sand = nearestSand(p);
            p.hurtServer(level, damageSources().mobAttack(this), 3);
            p.sendOverlayMessage(Component.translatable("soulwastes.struggle"));
            playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.35f, 1.45f);
            setDeltaMovement(Vec3.ZERO);
            pose(GRAB);
        } else {
            if (digging && dive == 0 && random.nextInt(90) == 0) dive = 14;
            double speed = digging ? 0.24 : 0.065;
            setDeltaMovement(dir.x * speed, horizontalCollision && onGround() ? 0.42 : getDeltaMovement().y, dir.z * speed);
        }
    }
}
