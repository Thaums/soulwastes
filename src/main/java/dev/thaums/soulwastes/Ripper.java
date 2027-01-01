package dev.thaums.soulwastes;

import net.minecraft.server.level.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.DynamicGameEventListener;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;

class Ripper extends Monster {
    static final int IDLE = 0, DETECTED = 1, WINDUP = 2, RAGE = 3, INSPECT = 4, STUNNED = 5, RUMMAGE = 6;
    static final int RIP_TICKS = 24, RIP_RECOVERY = 18;
    static final int STUN_TICKS = 55, BELL_COOLDOWN = 160, STUN_RADIUS = 6;
    int bellProtection;
    private int stunTicks;
    static final int FLEE_TICKS = 100;
    private int fleeing;
    private Entity threat;
    private Vec3 danger;
    static final String GUARD_LOOK = "RipperGuard";
    private static final EntityDataAccessor<Boolean> GUARD =
            SynchedEntityData.defineId(Ripper.class, EntityDataSerializers.BOOLEAN);
    private java.util.UUID commander;
    private int soothed;
    LivingEntity prey;
    private Vec3 roam;
    private int windup, cooldown;
    static final Component GUARD_NAME = Component.translatable("entity.soulwastes.ripper_guard");
    GuardPatrol patrol;
    NobleRipper noble;
    RipperAlarm alarm;
    Vec3 alarmPost;
    int quiet;
    private final DynamicGameEventListener<RipperHearing> hearing;
    private final RipperSteering steering = new RipperSteering();
    final RipperSounds sounds;
    final FlightMotion flight;

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GUARD, false);
    }

    boolean isGuard() { return entityData.get(GUARD); }

    void copySpiritAppearance(Ripper soul) {
        // The spirit keeps the guard's silhouette, never its patrol or equipment.
        soul.entityData.set(GUARD,isGuard());
        soul.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hit=super.hurtServer(level,source,damage);
        if (!hit || !isAlive() || getType()!=WastesMobs.RIPPER || isGuard() || isNoAi()
                || SoulWastes.occupied(this) || getAttachedOrElse(WastesMobs.POSE,IDLE)==RAGE) return hit;

        // Flee the shooter, not the point where the arrow struck. Fire ticks,
        // suffocation and other sourceless damage aren't attacks.
        var attacker=source.getEntity();
        var from=attacker!=null ? attacker.position() : source.getSourcePosition();
        if (from==null || attacker==this) return hit;
        if (alarm!=null) endInvestigation();
        else brake();
        alarmPost=roam=null;
        prey=null;
        windup=0;
        fleeing=FLEE_TICKS;
        threat=attacker;
        danger=from;
        if (stunTicks==0) pose(DETECTED);
        return true;
    }

    private void stopFleeing() {
        fleeing=0;
        threat=null;
        danger=roam=null;
    }

    private void flee(ServerLevel level) {
        if (roam==null || fleeing%10==0 || horizontalCollision || verticalCollision) {
            if (threat!=null && threat.level()==level && threat.isAlive() && hasLineOfSight(threat))
                danger=threat.position();
            roam=RipperSteering.escape(level,this,danger);
        }
        pose(DETECTED);
        glide(roam,distanceToSqr(danger)<16*16 ? .43 : .18);
        if (--fleeing==0) stopFleeing();
    }

    // Shared calls use a small independent jitter. Vanilla supplies its own variation for hurt sounds.
    float callPitch() { return 1.0f; }

    @Override public float getVoicePitch() { return super.getVoicePitch() * callPitch(); }

    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return RipperSounds.Cue.HURT.sound;
    }

    // Vanilla can skip the death sound when a stronger hit kills during damage
    // cooldown. Play it once on the actual death transition instead.
    @Override protected SoundEvent getDeathSound() {
        return null;
    }

    @Override public void die(DamageSource source) {
        boolean wasDead = dead;
        super.die(source);
        if (!wasDead && dead && level() instanceof ServerLevel) {
            // Keep the sound at the death position so it outlasts entity removal.
            var cry = RipperSounds.Cue.DEATH;
            playSound(cry.sound, cry.volume, callPitch());
        }
    }

    void guard(BlockPos post, List<BlockPos> route) {
        stopFleeing();
        patrol = new GuardPatrol(post, route);
        patrol.postYaw = getYRot();
        entityData.set(GUARD, true);
    }

    // Keep the clean guard silhouette and the return route independent of equipment.
    void noble(BlockPos post,BlockPos heart) {
        guard(post,List.of(post));
        noble=new NobleRipper(heart);
        equipCloak();
        setPersistenceRequired();
    }

    // Vanilla tripwire and pressure plates both consult this per occupant.
    @Override public boolean isIgnoringBlockTriggers() { return true; }

    @Override public void updateDynamicGameEventListener(BiConsumer<DynamicGameEventListener<?>, ServerLevel> update) {
        if (level() instanceof ServerLevel server) update.accept(hearing,server);
    }

    boolean patrolling() { return patrol!=null && patrol.fixedPost()==null; }
    boolean listening() {
        return noble==null && isAlive() && !isNoAi() && soothed==0 && stunTicks==0 && fleeing==0 && prey==null && quiet==0
                && (alarm==null || alarm.kind==RipperAlarm.Kind.NOISE);
    }

    void hearNoise(ServerLevel level, BlockPos source) {
        if (alarm!=null && alarm.source.distSqr(source)<=16) return;
        // Game events arrive once per listener. Share the first responder's
        // search spaces just as we do for a single ring of a bell.
        var group = new RipperAlarm.Group();
        for (var other : level.getEntitiesOfClass(Ripper.class,new AABB(source).inflate(RipperHearing.RANGE))) {
            if (other!=this && other.alarm!=null && other.alarm.kind==RipperAlarm.Kind.NOISE
                    && other.alarm.source.equals(source)) {
                group = other.alarm.group;
                break;
            }
        }
        hear(source,RipperAlarm.Kind.NOISE,group);
        quiet = 10; // Bound replanning for a moving source.
    }

    boolean vulnerable() {
        return stunTicks>0 && !isNoAi() && !SoulWastes.occupied(this);
    }

    void standDown() {
        if (alarm!=null) endInvestigation();
        alarmPost=null;
        prey=null;
        stopFleeing();
        if (noble!=null) noble.forget();
        stunTicks=windup=0;
        brake();
        pose(IDLE);
    }

    // The physical bell interrupts a strike. A guard's orders or a
    // tripwire's remote investigation point must never count as a ring.
    void closeBell() {
        // Pacification suppresses investigation, not the physical stun. The
        // same ring can dismiss the Regent's escort in either entity order.
        if (!isAlive() || isNoAi() || bellProtection>0) return;
        bellProtection=BELL_COOLDOWN;
        stunTicks=STUN_TICKS;
        prey=null;
        windup=0;
        brake();
        pose(STUNNED);
        playSound(RipperSounds.Cue.WHEEZE.sound,1,.8f * callPitch());
    }

    private void stunned(ServerLevel level) {
        brake();
        if (stunTicks%4==0)
            level.sendParticles(ParticleTypes.END_ROD,getX(),getY()+getBbHeight(),getZ(),3,.52,.12,.52,.01);
        // Guards ignore vanilla pushes. Avoid freezing two colliding flyers
        // inside one another for the whole stun, even at identical positions.
        for (var other : level.getEntitiesOfClass(Ripper.class,getBoundingBox(),r->r!=this && r.stunTicks>0)) {
            Vec3 away=position().subtract(other.position()).horizontal();
            if (away.lengthSqr()<1e-5) away=new Vec3(getId()<other.getId() ? -1 : 1,0,0);
            setDeltaMovement(away.normalize().scale(.085));
            break;
        }
        if (--stunTicks==0) pose(IDLE);
    }

    void pacify(int ticks) {
        if (alarm!=null) endInvestigation();
        prey=null;
        windup=0;
        if (noble!=null) noble.forget();
        soothed=ticks;
        brake();
        if (stunTicks==0) pose(IDLE);
    }

    void order(Regent leader,BlockPos post,RipperAlarm.Group group) {
        if (alarm!=null && alarm.kind==RipperAlarm.Kind.BROOD) return;
        if (noble!=null || !isGuard() || this instanceof Regent || stunTicks>0 || isNoAi() || !isAlive() || soothed>0) return;
        if (commander!=null && !commander.equals(leader.getUUID())) return;
        if (alarm!=null) endInvestigation();
        hear(post,RipperAlarm.Kind.ALARM,group);
        commander=leader.getUUID();
    }

    boolean commandedBy(Regent leader) { return leader.getUUID().equals(commander); }

    void dismiss(Regent leader) {
        if (commandedBy(leader)) pacify(30);
    }

    void hear(BlockPos source, RipperAlarm.Kind kind, RipperAlarm.Group group) {
        if (!isAlive() || isNoAi() || fleeing>0 || soothed>0 && kind!=RipperAlarm.Kind.BROOD) return;
        if (noble!=null && kind!=RipperAlarm.Kind.BROOD && kind!=RipperAlarm.Kind.THEFT) return;
        if (kind==RipperAlarm.Kind.BROOD) soothed=0;
        if (alarm!=null) {
            if (alarm.kind.compareTo(kind)>0 || alarm.kind==kind && alarm.source.equals(source)) return;
            endInvestigation();
        }
        // A distant alarm cannot interrupt an attack on a player.
        if (!(prey instanceof ServerPlayer)) {
            prey = null;
            windup = 0;
        }
        alarm = new RipperAlarm(source,kind,this,group);
        if (patrol!=null && patrol.fixedPost()!=null)
            group.posts.put(getId(),getBoundingBox().move(patrol.fixedPost().subtract(position())));
        alarmPost = Vec3.atCenterOf(source);
        roam = null;
    }

    boolean investigating() { return alarm!=null; }

    void endInvestigation() {
        commander=null;
        alarm.release(this);
        alarm = null;
        quiet = 10;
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
        if (issuedCloak()!=null) out.putBoolean("MantleIssued",true);
        if (patrol != null) patrol.save(out);
        if (noble!=null) noble.save(out);
        if (bellProtection>0) out.putInt("BellProtection",bellProtection);
        if (stunTicks>0) out.putInt("BellStun",stunTicks);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        patrol = GuardPatrol.load(in);
        if (getType()==WastesMobs.RIPPER && !level().isClientSide()) {
            noble=NobleRipper.load(in);
            if (noble!=null && patrol==null) guard(blockPosition(),List.of(blockPosition()));
        }
        // An empty slot on a saved or stowed body can be intentional. Only
        // outfit older bodies once, and never issue a second cloak to a soul.
        if (!level().isClientSide() && !in.getBooleanOr("MantleIssued",false)
                && getItemBySlot(EquipmentSlot.CHEST).isEmpty() && SoulWastes.form(this)!=SoulWastes.LOOSE)
            equipCloak();
        bellProtection=Math.clamp(in.getIntOr("BellProtection",0),0,BELL_COOLDOWN);
        stunTicks=Math.clamp(in.getIntOr("BellStun",0),0,STUN_TICKS);
        if (stunTicks>0) pose(STUNNED);
        // Possessed client models receive appearance data without the guard's route.
        entityData.set(GUARD, patrol != null || (level().isClientSide() && in.getBooleanOr(GUARD_LOOK, false)));
    }

    Ripper(EntityType<? extends Ripper> type, Level level) {
        super(type, level);
        flight = (level.isClientSide() || this instanceof RipperQueen) ? new FlightMotion() : null;
        sounds = level.isClientSide() ? null : new RipperSounds();
        hearing = level.isClientSide() ? null : new DynamicGameEventListener<>(new RipperHearing(this));
        setNoGravity(true);
        xpReward = 15;
        if (!level.isClientSide()) equipCloak();
    }

    // Queens and Collectors share this base class but have their own outfits.
    final Item issuedCloak() {
        if (getType()==WastesMobs.RIPPER) return noble!=null ? Regalia.NOBLE_CLOAK : Regalia.RIPPER_CLOAK;
        if (getType()==WastesMobs.REGENT) return Regalia.MANTLE;
        return null;
    }

    private void equipCloak() {
        var cloak=issuedCloak();
        if (cloak==null) return;
        setItemSlot(EquipmentSlot.CHEST,new ItemStack(cloak));
        setGuaranteedDrop(EquipmentSlot.CHEST);
    }

    boolean inCombat() { return prey != null; }

    @Override public void tick() {
        super.tick();
        if (this instanceof RipperQueen) flight.tickQueen(position(),getYRot(),getAttachedOrElse(WastesMobs.POSE,IDLE));
        else if (flight != null) flight.tick(position(), getYRot(), getAttachedOrElse(WastesMobs.POSE, IDLE), this instanceof Regent || this instanceof Collector);
        if (level() instanceof ServerLevel server) {
            // Empty hosts keep NoAI even when a Lost Soul takes over. Check
            // occupancy separately, including after a save or a pilot exit.
            if (hasAttached(SoulWastes.EMPTY)) pose(SoulWastes.occupied(this) ? IDLE : STUNNED);
            if (stunTicks==0) sounds.tick(server, this);
        }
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

    static boolean hasSoul(LivingEntity e) {
        if (e instanceof SoulLarva || LostSouls.brood(e)) return false;
        if (e instanceof ServerPlayer p) return WastesMobs.prey(p);
        if (e instanceof LostSoul || SoulWastes.form(e)==SoulWastes.LOOSE || LostSouls.occupied(e)) return true;
        return e instanceof Mob mob && !(mob instanceof Ripper) && LooseSouls.hasSoul(mob);
    }

    boolean hunts() { return noble==null || noble.alert(this); }

    boolean sees(LivingEntity e) {
        if (e==null || e==this || !e.isAlive() || e.level()!=level() || !hasSoul(e)) return false;
        if (noble!=null) return noble.sees(this,e);
        // Check the actual soul in sight. Changing pose never creates sound
        // or erases an existing chase. Cover still breaks visual contact.
        double distance = distanceToSqr(e);
        double range = 24 * PhaseEffect.visibility(e);
        if (distance>range*range) return false;
        if (alarm!=null && alarm.kind!=RipperAlarm.Kind.NOISE && !alarm.arrived() && !(e instanceof ServerPlayer))
            return false;
        if (e!=prey && !(e instanceof LostSoul) && SoulWastes.form(e)!=SoulWastes.LOOSE) {
            double sense = (SoulWastes.ghost(e) ? 10 : 6) * PhaseEffect.visibility(e);
            if (distance>sense*sense && (alarm==null || e.distanceToSqr(alarmPost)>4*4)) return false;
        }
        if (patrol!=null && !patrol.inRange(e) && (alarmPost==null || e.distanceToSqr(alarmPost)>20*20)) return false;
        return hasLineOfSight(e);
    }

    void pose(int pose) {
        if (getAttachedOrElse(WastesMobs.POSE, IDLE) != pose) setAttached(WastesMobs.POSE, pose);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (bellProtection>0) bellProtection--;
        if (noble!=null) noble.tick();
        // Keep the shared alarm and its reserved landing positions. Resume
        // the investigation after recovery instead of losing the patrol.
        if (stunTicks>0) {
            if (soothed>0) soothed--;
            stunned(level);
            return;
        }
        // A close bell still stuns the animal. Once free, finish escaping
        // before a sound or another visible soul can draw it back.
        if (fleeing>0) {
            if (soothed>0) soothed--;
            flee(level);
            return;
        }
        if (soothed>0) {
            soothed--;
            if (patrol!=null) patrol.tick(level,this);
            else brake();
            return;
        }
        if (quiet>0) quiet--;
        if (cooldown > 0) cooldown--;
        boolean searching = !sees(prey);
        if (searching) {
            prey = null;
            if (alarm==null) alarmPost = null;
            windup = 0;
            if (tickCount % 5 == 0 && hunts()) {
                prey = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(24),this::sees).stream()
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
            idle(level);
            return;
        }
        if (alarm!=null && !alarm.defer(this)) endInvestigation();
        if (patrol != null) patrol.chase(position());
        var aim = prey.getEyePosition().add(0, -1.25, 0);
        boolean exposed = SoulWastes.ghost(prey);
        glide(approach(level,aim), exposed ? 0.51 : 0.23);
        if (exposed) {
            pose(RAGE);
            windup = 0;
            if (cooldown == 0 && getBoundingBox().inflate(0.23).intersects(prey.getBoundingBox())) {
                if (SoulWastes.form(prey)==SoulWastes.LOOSE) {
                    if (LooseSouls.consume(prey)) {
                        heal(4);
                        sounds.strike(level, this);
                    }
                    prey = null;
                } else if (prey.hurtServer(level, damageSources().mobAttack(this), 5)) {
                    sounds.strike(level, this);
                }
                cooldown = 12;
            }
        } else if (position().distanceToSqr(aim) > 2.6 * 2.6 || cooldown > 0) {
            pose(DETECTED);
            windup = 0;
        } else if (prey instanceof LostSoul soul) {
            Spirits.burst(soul);
            sounds.strike(level, this);
            soul.discard();
            heal(4);
            cooldown = 20;
            prey = null;
        } else {
            pose(WINDUP);
            if (++windup >= RIP_TICKS) {
                strike(level);
                cooldown = RIP_RECOVERY;
                windup = 0;
            }
        }
        // An immediate hit takes precedence over a simultaneous recognition call.
        if (searching && prey != null) sounds.notice(level, this);
    }

    void idle(ServerLevel level) {
        if (noble!=null && !patrol.retracing()) { noble.rummage(level,this); return; }
        pose(IDLE);
        if (patrol != null) { patrol.tick(level, this); return; }
        if (roam == null || tickCount % 65 == 0 || horizontalCollision || verticalCollision)
            roam = RipperSteering.wander(this);
        glide(roam, 0.095);
    }

    // Both the AI and a pilot consume the soul immediately. A Soul Scythe
    // alone creates a loose copy that can return and reclaim the host.
    static boolean consumeSoul(LivingEntity victim) {
        if (SoulWastes.form(victim)==SoulWastes.LOOSE) return LooseSouls.consume(victim);
        if (victim instanceof LostSoul) {
            Spirits.burst(victim);
            victim.discard();
        } else if (LostSouls.occupied(victim)) LostSouls.consume(victim);
        else if (victim instanceof Mob mob && hasSoul(mob)) {
            LooseSouls.empty(mob);
            Spirits.burst(mob);
        } else return false;
        return true;
    }

    private void strike(ServerLevel level) {
        if (prey instanceof ServerPlayer target) {
            Vec3 away = target.position().subtract(position());
            if (away.horizontalDistanceSqr() < 0.01) away = target.getLookAngle().reverse();
            if (!Spirits.tearOut(target)) return;
            Phasing.launch(target, away);
            pose(RAGE);
        } else {
            if (consumeSoul(prey)) heal(4);
            prey = null;
            pose(IDLE);
        }
        sounds.strike(level, this);
    }
}
