package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.phys.*;

import java.util.Comparator;
import java.util.HashSet;

final class SpoulGhoul extends Monster {
    static final int CRAWL = 0, SAND = 1, DIVE = 2, GRAB = 3, DORMANT = 4;
    static final int BURROW = 5, EMERGE = 6;
    static final float SAND_DEPTH = 1.7f;
    private static final int BITE_PERIOD = 20;
    private static final int QUIET_TICKS = 80, DIG_TICKS = 32;
    // A short, reversible stroke. A newly tracking client also gets the exact depth.
    private static final EntityDataAccessor<Byte> BURIAL =
            SynchedEntityData.defineId(SpoulGhoul.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> CLIMB =
            SynchedEntityData.defineId(SpoulGhoul.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> HELD =
            SynchedEntityData.defineId(SpoulGhoul.class,EntityDataSerializers.INT);
    private GhoulClimb climb;
    private float oldClimbFrame,climbFrame;
    private boolean embracing;
    private static final EntityDataAccessor<Float> GRIP_ANGLE =
            SynchedEntityData.defineId(SpoulGhoul.class,EntityDataSerializers.FLOAT);
    private boolean grave;
    private int idle;
    private Vec3 lastSeen;
    private int pursuit;
    private float burial, oldBurial, emerging, oldEmerging, slump, oldSlump;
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
        grave=true;
        setPersistenceRequired();
        pose(DORMANT);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BURIAL, (byte)0);
        builder.define(CLIMB,(byte)0);
        builder.define(HELD,-1);
        builder.define(GRIP_ANGLE,0f);
    }

    private int dug() { return entityData.get(BURIAL); }
    private boolean rising() { return getAttachedOrElse(WastesMobs.POSE, CRAWL) == EMERGE; }
    boolean buried() { return dug() == DIG_TICKS && !rising(); }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == BURIAL) refreshDimensions();
    }

    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        // Keep the feet on the collision surface. Only the crown remains targetable.
        float t = (float)dug() / DIG_TICKS;
        return super.getDefaultDimensions(pose).scale(1, 1 - 0.60f * t*t*(3-2*t));
    }

    boolean holding() { return entityData.get(HELD)!=-1; }
    @Override public boolean isPushable() { return !holding() && dug()==0 && super.isPushable(); }
    @Override protected void pushEntities() { if (!holding() && dug()==0) super.pushEntities(); }
    @Override public void jumpFromGround() { }

    @Override public void travel(Vec3 input) {
        if (holding()) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (!level().isClientSide() && dug()==0 && !grave && dive==0) {
            if (climb==null) {
                var motion=getDeltaMovement();
                if (motion.horizontalDistanceSqr()<1e-6) motion=input.yRot(-getYRot()*Mth.DEG_TO_RAD);
                climb=GhoulClimb.find(this,motion);
            }
            if (climb!=null) {
                if (!climb.pull(this)) climb=null;
                entityData.set(CLIMB,(byte)(climb==null ? 0 : climb.tick()));
                return;
            }
        }
        super.travel(input);
    }

    private void conceal() {
        pose(BURROW);
        entityData.set(BURIAL, (byte)DIG_TICKS);
    }

    void emergeFromSeal() {
        if (!soft(level(),footing())) return;
        // The seal itself already plays the wake-up sound.
        pose(EMERGE);
        entityData.set(BURIAL, (byte)DIG_TICKS);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                   EntitySpawnReason reason, SpawnGroupData group) {
        var result = super.finalizeSpawn(level,difficulty,reason,group);
        if ((reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION)
                && soft(level,footing())) conceal();
        return result;
    }

    void onPossessed() {
        if (victim != null) release(victim);
        climb=null;
        entityData.set(CLIMB,(byte)0);
        grave = false;
        idle = dive = pursuit = 0;
        getNavigation().stop();
        entityData.set(BURIAL, (byte)0);
        pose(CRAWL);
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (grave) out.putBoolean("Dormant",true);
        if (dug() > 0) {
            out.putInt("Burial",dug());
            if (rising()) out.putBoolean("Emerging",true);
        }
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        grave=in.getBooleanOr("Dormant",false);
        entityData.set(BURIAL,(byte)Math.clamp(in.getIntOr("Burial",0),0,DIG_TICKS));
        if (dug() > 0) pose(in.getBooleanOr("Emerging",false) ? EMERGE : BURROW);
        else if (grave) pose(DORMANT);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        animateClimb(entityData.get(CLIMB));
        int pose = getAttachedOrElse(WastesMobs.POSE, CRAWL);
        oldBurial = burial;
        oldEmerging = emerging;
        oldSlump = slump;
        // Tracking updates can span two ticks. Spread the change over both.
        float progress = (float)dug()/DIG_TICKS;
        float step = (pose == EMERGE ? 2f : 1f)/DIG_TICKS;
        burial = Mth.approach(burial,progress,Math.max(step,Math.abs(progress-burial)*0.5f));
        emerging = Mth.approach(emerging, pose == EMERGE ? 1 : 0, 0.25f);
        slump = Mth.approach(slump, pose == DORMANT ? 1 : 0, 0.1f);
        oldDepth = depth;
        oldReach = reach;
        // Keep the hips behind a turn, then ease them back in line with the shoulders.
        oldTrailingYaw = trailingYaw;
        float turn = tickCount > 1 ? Mth.wrapDegrees(yBodyRot - yBodyRotO) : 0;
        trailingYaw = Math.clamp(0.74f * (trailingYaw + turn), -32, 32);
        float target = pose == DIVE ? 22 : pose == SAND || pose == BURROW || pose == EMERGE ? SAND_DEPTH : 0;
        depth = Mth.approach(depth, target, pose == DIVE ? 4 : depth > SAND_DEPTH ? 2.5f : 0.35f);
        if (tickCount == 1) {
            burial = oldBurial = progress;
            emerging = oldEmerging = pose == EMERGE ? 1 : 0;
            slump = oldSlump = pose == DORMANT ? 1 : 0;
            depth = oldDepth = target;
        }
        gripTicks = pose == GRAB ? gripTicks + 1 : 0;
        reach = Mth.approach(reach, pose == GRAB ? 1 : 0, 0.22f);
        // Keep the bent arms through the short release, but never treat a
        // Lost Soul's ordinary melee animation as a player grapple.
        embracing=holding() || embracing && reach>0;
    }

    private void animateClimb(int frame) {
        oldClimbFrame=climbFrame;
        if (frame==0) {
            if (climbFrame>0 && climbFrame<GhoulClimb.END) climbFrame=Math.min(GhoulClimb.END,climbFrame+2);
            else oldClimbFrame=climbFrame=0;
        } else {
            if (frame<climbFrame) oldClimbFrame=0;
            climbFrame=frame;
        }
    }

    void pilotClimb(net.minecraft.world.entity.player.Player player) {
        int frame=GhoulClimb.pilotFrame(player);
        // Other players are interpolated from their movement packets.
        if (!player.isLocalInstanceAuthoritative() && player.getY()-player.yo>.015)
            frame=Math.clamp((int)climbFrame+1,GhoulClimb.PLANT,GhoulClimb.LIFT);
        animateClimb(frame);
    }

    float climbing(float delta) { return Mth.lerp(delta,oldClimbFrame,climbFrame); }
    boolean embracing() { return embracing; }
    float depth(float delta) { return Mth.lerp(delta, oldDepth, depth); }
    float burial(float delta) { return tickCount == 0 ? (float)dug()/DIG_TICKS : Mth.lerp(delta, oldBurial, burial); }
    float emerging(float delta) { return Mth.lerp(delta, oldEmerging, emerging); }
    float slump(float delta) { return Mth.lerp(delta, oldSlump, slump); }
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
    private BlockPos footing() { return BlockPos.containing(getX(),getY()-0.2,getZ()); }

    @Override protected float getBlockSpeedFactor() { return inSand() ? 1 : super.getBlockSpeedFactor(); }

    @Override public void knockback(double strength, double x, double z, DamageSource source, float factor, boolean force) {
        if (!holding() && !inSand()) super.knockback(strength, x, z, source, factor, force);
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (dive > 0 && inSand() && source.getEntity() != null) return false;
        boolean hit = super.hurtServer(level, source, amount);
        if (hit) {
            climb=null;
            entityData.set(CLIMB,(byte)0);
            idle = 0;
            getNavigation().stop();
            if (grave || dug() > 0) wake();
            else if (!isNoAi() && victim == null && inSand() && cooldown == 0) dive = 14;
        }
        return hit;
    }

    static void checkGrip(ServerPlayer player) {
        var ghoul = player.getAttached(GRIP);
        if (ghoul != null && (!ghoul.isAlive() || ghoul.isNoAi() || ghoul.level() != player.level()
                || SoulWastes.ghost(player) || !WastesMobs.prey(player) || player.distanceToSqr(ghoul) > 25))
            release(player);
        else if (ghoul!=null) ghoul.followGrip();
    }

    LivingEntity held() {
        if (!holding()) return null;
        return level().getEntity(entityData.get(HELD)) instanceof LivingEntity e ? e : null;
    }

    float gripYaw(LivingEntity target,float delta) {
        return Mth.rotLerp(delta,target.yBodyRotO,target.yBodyRot)+entityData.get(GRIP_ANGLE);
    }

    static Vec3 anchor(LivingEntity target,Vec3 feet,float yaw) {
        return feet.add(0,Math.max(0,target.getBbHeight()*.57-.60),0)
                .subtract(Vec3.directionFromRotation(0,yaw).scale(target.getBbWidth()*.5+.40));
    }

    // Preserve the side that made contact. Slide around a corner if the
    // player turns against a wall. Never enlist the player as a vehicle.
    private static final int[] SIDES={0,45,-45,90,-90,135,-135,180};
    private void followGrip() {
        float yaw=gripYaw(victim,1);
        for (int side:SIDES) {
            var pos=anchor(victim,victim.position(),yaw+side);
            var box=getBoundingBox().move(pos.subtract(position())).deflate(.001);
            if (surface==null && !level().noBlockCollision(this,box)) continue;
            if (side!=0) entityData.set(GRIP_ANGLE,Mth.wrapDegrees(yaw+side-victim.yBodyRot));
            setPos(pos);
            WastesMobs.face(this,victim.position().subtract(pos));
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            return;
        }
        release(victim);
    }

    @Override public boolean isInWall() { return !holding() && super.isInWall(); }

    static void release(ServerPlayer p) {
        var ghoul = p.removeAttached(GRIP);
        if (ghoul == null) return;
        if (p.isAlive() && ghoul.surface != null && p.level() == ghoul.level() && p.distanceToSqr(ghoul) <= 25) {
            var top = ghoul.surface;
            if (p.level().noCollision(p, p.getBoundingBox().move(top.subtract(p.position())).deflate(0.001)))
                p.teleportTo(top.x, top.y, top.z);
        }
        if (ghoul.surface!=null && ghoul.isAlive()) {
            var top=ghoul.surface;
            for (int side:SIDES) {
                var pos=top.subtract(Vec3.directionFromRotation(0,ghoul.getYRot()+side).scale(.8)).add(0,.125,0);
                if (!ghoul.level().noBlockCollision(ghoul,ghoul.getBoundingBox().move(pos.subtract(ghoul.position())))) continue;
                ghoul.setPos(pos);
                break;
            }
            if (ghoul.getY()<top.y) ghoul.setPos(top);
        }
        ghoul.entityData.set(HELD,-1);
        ghoul.pose(CRAWL);
        ghoul.setDeltaMovement(Vec3.ZERO);
        ghoul.victim = null;
        ghoul.cooldown = 60;
        ghoul.surface = null;
        ghoul.locked = ghoul.taps = 0;
    }

    // Animate a pilot's melee attacks without applying the autonomous grab.
    void pilotAttack(boolean biting) { pose(biting ? GRAB : CRAWL); }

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
                followGrip();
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
        followGrip();
    }

    private ServerPlayer prey(ServerLevel level, double radius) {
        return level.players().stream().filter(p -> WastesMobs.prey(p) && !SoulWastes.ghost(p)
                && !p.hasAttached(GRIP) && distanceToSqr(p) < Math.pow(radius * PhaseEffect.visibility(p), 2)
                && hasLineOfSight(p)).min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    private void wake() {
        if (rising()) return;
        grave = false;
        idle = 0;
        playSound(SoundEvents.SOUL_ESCAPE,0.6f,0.7f);
        if (dug() > 0) pose(EMERGE);
        else {
            pose(CRAWL);
            cooldown = 10; // Unfold from a stone niche before grabbing.
        }
    }

    private void stroke(ServerLevel level, BlockPos bed, boolean up) {
        int next = Math.clamp(dug() + (up ? -2 : 1),0,DIG_TICKS);
        entityData.set(BURIAL,(byte)next);
        if (next == 0) pose(inSand() ? SAND : CRAWL);
        if (next % 4 != 0 || !soft(level,bed)) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,level.getBlockState(bed)),
                getX(),bed.getY()+1.05,getZ(),up ? 7 : 3,0.25,0.05,0.25,0.045);
        if (next % 12 == 0) SoundEvents.SOUL_SAND.hitSound().ifPresent(sound ->
                playSound(sound.value(),0.6f,up ? 1.15f : 0.8f));
    }

    private void rest(ServerLevel level) {
        var bed = footing();
        boolean sand = soft(level,bed);
        // Structure placement cannot safely query the live level. Check the floor
        // on the first AI tick, including for graves saved before sand burial.
        if (grave && sand && dug() == 0) conceal();
        setDeltaMovement(0,getDeltaMovement().y,0);
        if (!rising()) {
            boolean disturbed = (!sand && dug() > 0) || (grave && !level.getBlockState(bed.above()).is(SoulBlocks.BONES));
            boolean asleep = grave || buried();
            if (asleep && !disturbed && tickCount % 5 != 0) return;
            var nearby = prey(level,asleep ? 4 : 14);
            if (disturbed || nearby != null) {
                wake();
                if (nearby != null) WastesMobs.face(this,nearby.position().subtract(position()));
            }
        }
        if (rising()) stroke(level,bed,true);
        else if (dug() > 0 && !buried()) stroke(level,bed,false);
    }

    private void seekBed(ServerLevel level) {
        if (idle < QUIET_TICKS || !onGround() || isPassenger() || isVehicle()) return;
        var bed = footing();
        if (soft(level,bed)) {
            getNavigation().stop();
            // Clear the lip of the adjoining stone before sinking into a single tile.
            var offset = Vec3.atCenterOf(bed).subtract(position()).horizontal();
            if (offset.lengthSqr() > 0.05*0.05) {
                var step = offset.normalize().scale(Math.min(0.065,offset.length()));
                setDeltaMovement(step.x,getDeltaMovement().y,step.z);
                return;
            }
            if (getY() > bed.getY()+0.9) return;
            setDeltaMovement(0,getDeltaMovement().y,0);
            pose(BURROW);
            stroke(level,bed,false);
            return;
        }
        // Ask for one route to any nearby patch. Don't keep pathfinding in a
        // sealed stone room, or follow a partial path towards inaccessible sand.
        if (idle % 40 != 0 || !getNavigation().isDone()) return;
        var targets = new HashSet<BlockPos>();
        for (var pos : BlockPos.betweenClosed(bed.offset(-5,-1,-5),bed.offset(5,1,5))) {
            if (!level.hasChunkAt(pos) || !soft(level,pos)) continue;
            var at = pos.above();
            if (level.getFluidState(at).isEmpty() && level.getBlockState(at).getCollisionShape(level,at).isEmpty())
                targets.add(at.immutable());
        }
        if (targets.isEmpty()) return;
        var path = getNavigation().createPath(targets,0);
        if (path != null && path.canReach()) getNavigation().moveTo(path,0.7);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (grave || dug() > 0) {
            rest(level);
            return;
        }
        if (victim != null) { drag(level); return; }
        if (climb!=null) return;
        if (cooldown > 0) cooldown--;
        boolean digging = inSand();
        if (dive > 0) dive--;
        pose(digging ? dive > 0 ? DIVE : SAND : CRAWL);
        if (cooldown > 0) return;
        var p = prey(level,14);
        // With eyes below the rim the last block of an approach can hide
        // a player standing on the shelf. Finish that approach by memory.
        if (p!=null) {
            lastSeen=p.position();
            pursuit=lastSeen.y>getY()+.5 ? 36 : 0;
        } else if (pursuit==0 || lastSeen.y<=getY()+.5) {
            idle++;
            seekBed(level);
            return;
        } else pursuit--;
        idle = 0;
        getNavigation().stop();
        var dir = lastSeen.subtract(position()).horizontal().normalize();
        WastesMobs.face(this, dir);
        if (p!=null && distanceToSqr(p) < 2.4 && Math.abs(p.getY()-getY())<.85 && dive == 0) {
            pursuit=0;
            victim = p;
            p.setAttached(GRIP, this);
            entityData.set(GRIP_ANGLE,Mth.wrapDegrees(getYRot()-p.yBodyRot));
            entityData.set(HELD,p.getId());
            followGrip();
            if (victim==null) return;
            jumping = p.getLastClientInput().jump();
            sand = nearestSand(p);
            p.hurtServer(level, damageSources().mobAttack(this), 3);
            if (!p.isAlive() || !isAlive()) { release(p); return; }
            p.sendOverlayMessage(Component.translatable("soulwastes.struggle"));
            playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.35f, 1.45f);
            setDeltaMovement(Vec3.ZERO);
            pose(GRAB);
        } else {
            if (digging && dive == 0 && random.nextInt(90) == 0) dive = 14;
            double speed = digging ? 0.24 : 0.065;
            setDeltaMovement(dir.x * speed, getDeltaMovement().y, dir.z * speed);
        }
    }
}
