package dev.thaums.soulwastes;

import net.minecraft.server.level.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

final class Ripper extends Monster {
    static final int IDLE = 0, DETECTED = 1, WINDUP = 2, RAGE = 3;
    private LivingEntity prey;
    private Vec3 roam;
    private int windup, cooldown;
    private BlockPos post, turn;
    private boolean returning;
    final FlightMotion flight;

    void guard(BlockPos post, BlockPos turn) {
        this.post = post;
        this.turn = turn;
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (post != null) {
            out.store("Post", BlockPos.CODEC, post);
            out.store("Turn", BlockPos.CODEC, turn);
            out.putBoolean("Returning", returning);
        }
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        post = in.read("Post", BlockPos.CODEC).orElse(null);
        turn = in.read("Turn", BlockPos.CODEC).orElse(post);
        returning = in.getBooleanOr("Returning", false);
    }

    private void patrol() {
        Vec3 goal = Vec3.atBottomCenterOf(returning ? post : turn);
        if (position().distanceToSqr(goal) < 0.1) {
            if (turn.equals(post)) {
                setDeltaMovement(Vec3.ZERO);
                return;
            }
            returning = !returning;
            goal = Vec3.atBottomCenterOf(returning ? post : turn);
        }
        WastesMobs.fly(this, goal, 0.115);
    }

    Ripper(EntityType<? extends Ripper> type, Level level) {
        super(type, level);
        flight = level.isClientSide() ? new FlightMotion() : null;
        setNoGravity(true);
        xpReward = 15;
    }

    @Override public void tick() {
        super.tick();
        if (flight != null) flight.tick(position(), getYRot(), getAttachedOrElse(WastesMobs.POSE, IDLE));
    }

    @Override protected void checkFallDamage(boolean grounded, BlockState surface, BlockPos pos) {
        // A powered dive accumulates fall distance even with gravity disabled.
        resetFallDistance();
    }

    @Override public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        return level.getDifficulty() != Difficulty.PEACEFUL && WastesMobs.aboveFloor(level, blockPosition());
    }

    private boolean sees(LivingEntity e) {
        if (e == null || !e.isAlive() || e.level() != level() || distanceToSqr(e) > 24 * 24) return false;
        if (post != null && (!(e instanceof ServerPlayer)
                || Math.min(e.distanceToSqr(Vec3.atBottomCenterOf(post)), e.distanceToSqr(Vec3.atBottomCenterOf(turn))) > 20*20))
            return false;
        if (e instanceof ServerPlayer p && (!WastesMobs.prey(p) || p.isShiftKeyDown()
                || distanceToSqr(p) > Math.pow(24 * PhaseEffect.visibility(p), 2))) return false;
        return hasLineOfSight(e);
    }

    private void pose(int pose) {
        if (getAttachedOrElse(WastesMobs.POSE, IDLE) != pose) setAttached(WastesMobs.POSE, pose);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (cooldown > 0) cooldown--;
        if (!sees(prey)) {
            prey = null;
            windup = 0;
            if (tickCount % 5 == 0) {
                prey = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(24),
                        e -> (e instanceof ServerPlayer || e instanceof LostSoul) && sees(e)).stream()
                        .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            }
        }
        if (prey == null) {
            pose(IDLE);
            if (post != null) { patrol(); return; }
            if (roam == null || tickCount % 65 == 0 || horizontalCollision)
                roam = position().add(random.nextInt(17) - 8, random.nextInt(7) - 3, random.nextInt(17) - 8);
            WastesMobs.fly(this, roam, 0.095);
            return;
        }
        var aim = prey.getEyePosition().add(0, -1.25, 0);
        boolean exposed = SoulWastes.ghost(prey);
        WastesMobs.fly(this, aim, exposed ? 0.51 : 0.23);
        if (exposed) {
            pose(RAGE);
            windup = 0;
            if (cooldown == 0 && getBoundingBox().inflate(0.23).intersects(prey.getBoundingBox())) {
                prey.hurtServer(level, damageSources().mobAttack(this), 5);
                cooldown = 12;
            }
        } else if (position().distanceToSqr(aim) > 2.6 * 2.6 || cooldown > 0) {
            pose(DETECTED);
            windup = 0;
        } else if (prey instanceof LostSoul soul) {
            Spirits.burst(soul);
            soul.discard();
            heal(4);
            cooldown = 20;
            prey = null;
        } else if (prey instanceof ServerPlayer target) {
            pose(WINDUP);
            if (++windup == 1) playSound(SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 1.5f);
            if (windup >= 24) {
                Vec3 away = target.position().subtract(position());
                if (away.horizontalDistanceSqr() < 0.01) away = target.getLookAngle().reverse();
                if (Spirits.tearOut(target)) {
                    Phasing.launch(target, away);
                    pose(RAGE);
                    playSound(SoundEvents.GHAST_SCREAM, 0.7f, 0.65f);
                }
                cooldown = 18;
                windup = 0;
            }
        }
    }
}
