package dev.thaums.soulwastes;

import net.minecraft.server.level.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

final class Ripper extends Monster {
    static final int IDLE = 0, DETECTED = 1, WINDUP = 2, RAGE = 3, INSPECT = 4;
    static final String GUARD_LOOK = "RipperGuard";
    private static final EntityDataAccessor<Boolean> GUARD =
            SynchedEntityData.defineId(Ripper.class, EntityDataSerializers.BOOLEAN);
    private LivingEntity prey;
    private Vec3 roam;
    private int windup, cooldown;
    static final Component GUARD_NAME = Component.translatable("entity.soulwastes.ripper_guard");
    private GuardPatrol patrol;
    private RipperAlarm alarm;
    private Vec3 alarmPost;
    private int quiet;
    private final RipperSteering steering = new RipperSteering();
    final FlightMotion flight;

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GUARD, false);
    }

    boolean isGuard() { return entityData.get(GUARD); }

    void guard(BlockPos post, List<BlockPos> route) {
        patrol = new GuardPatrol(post, route);
        patrol.postYaw = getYRot();
        entityData.set(GUARD, true);
    }

    // Vanilla tripwire and pressure plates both consult this per occupant.
    @Override public boolean isIgnoringBlockTriggers() { return true; }

    void hear(BlockPos bell, RipperAlarm.Group group) {
        if (prey!=null || alarm!=null || quiet>0 || isNoAi()) return;
        alarm = new RipperAlarm(bell,this,group);
        if (patrol!=null && patrol.fixedPost()!=null)
            group.posts.put(getId(),getBoundingBox().move(patrol.fixedPost().subtract(position())));
        alarmPost = Vec3.atCenterOf(bell);
        roam = null;
    }

    boolean investigating() { return alarm!=null; }

    private void endInvestigation() {
        alarm.release(this);
        alarm = null;
        quiet = 100;
        brake();
    }

    // Two sentries can switch from the same bell to the same visible player.
    // Flank the target within claw reach. Keep the actual hit and sight tests.
    private Vec3 approach(ServerLevel level, Vec3 aim) {
        if (patrol==null || position().distanceToSqr(aim)>36) return aim;
        for (var other : level.getEntitiesOfClass(Ripper.class,getBoundingBox().inflate(3),
                r -> r!=this && r.isAlive() && r.prey==prey)) {
            var gap = position().subtract(other.position());
            double sign = getId()<other.getId() ? -1 : 1;
            var flank = Math.abs(gap.z)>Math.abs(gap.x)
                    ? aim.add(0,0,Math.copySign(1.18,gap.z))
                    : aim.add(Math.copySign(1.18,gap.x==0 ? sign : gap.x),0,0);
            if (level.noCollision(this,getBoundingBox().move(flank.subtract(position())))) return flank;
        }
        return aim;
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (patrol != null) patrol.save(out);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        patrol = GuardPatrol.load(in);
        // Possessed client models receive appearance data without the guard's route.
        entityData.set(GUARD, patrol != null || (level().isClientSide() && in.getBooleanOr(GUARD_LOOK, false)));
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

    @Override public void push(Entity other) {
        // Either participant can initiate a shove, which changes both velocities.
        // Guards steer around each other. A narrow arch can force brief overlap.
        if (other instanceof Ripper r && (patrol != null || r.patrol != null)) return;
        super.push(other);
    }

    @Override protected float getBlockSpeedFactor() {
        float factor = super.getBlockSpeedFactor();
        if (factor >= 1) return factor;
        // Vanilla checks the feet first, then the surface up to half a block below.
        // Possessed Soul Sand is also a SoulSandBlock.
        var block = level().getBlockState(blockPosition()).getBlock();
        if (block.getSpeedFactor() == 1)
            block = level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock();
        return block instanceof SoulSandBlock ? 1 : factor;
    }

    @Override public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        return level.getDifficulty() != Difficulty.PEACEFUL && WastesMobs.aboveFloor(level, blockPosition());
    }

    void glide(Vec3 goal, double speed) { steering.fly(this,goal,speed); }
    void brake() { steering.brake(this); }

    private boolean sees(LivingEntity e) {
        if (e == null || !e.isAlive() || e.level() != level() || distanceToSqr(e) > 24 * 24) return false;
        if (patrol != null && (!(e instanceof ServerPlayer) || !patrol.inRange(e)
                && (alarmPost==null || e.distanceToSqr(alarmPost)>20*20))) return false;
        if (e instanceof ServerPlayer p && (!WastesMobs.prey(p) || p.isShiftKeyDown()
                || distanceToSqr(p) > Math.pow(24 * PhaseEffect.visibility(p), 2))) return false;
        return hasLineOfSight(e);
    }

    void pose(int pose) {
        if (getAttachedOrElse(WastesMobs.POSE, IDLE) != pose) setAttached(WastesMobs.POSE, pose);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (quiet>0) quiet--;
        if (cooldown > 0) cooldown--;
        if (!sees(prey)) {
            prey = null;
            if (alarm==null) alarmPost = null;
            windup = 0;
            if (tickCount % 5 == 0) {
                prey = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(24),
                        e -> (e instanceof ServerPlayer || e instanceof LostSoul) && sees(e)).stream()
                        .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            }
        }
        if (prey == null) {
            if (alarm!=null) {
                if (patrol!=null) patrol.chase(position());
                if (alarm.tick(level,this)) {
                    pose(DETECTED);
                    return;
                }
                endInvestigation();
                alarmPost = null;
            }
            pose(IDLE);
            if (patrol != null) { patrol.tick(level, this); return; }
            if (roam == null || tickCount % 65 == 0 || horizontalCollision || verticalCollision)
                roam = RipperSteering.wander(this);
            glide(roam, 0.095);
            return;
        }
        if (alarm!=null) endInvestigation();
        if (patrol != null) patrol.chase(position());
        var aim = prey.getEyePosition().add(0, -1.25, 0);
        boolean exposed = SoulWastes.ghost(prey);
        glide(approach(level,aim), exposed ? 0.51 : 0.23);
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
