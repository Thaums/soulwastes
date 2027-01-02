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
    LivingEntity prey, aggressor;
    Vec3 rushAim;
    private Vec3 lastSeen;
    private int provoked;
    private Vec3 roam;
    private int windup, cooldown, cutAt;
    private Vec3 cutDirection;
    // A counter starts with a single hook, then both claws. A third
    // opening can extract a soul if the victim actually has one.
    private RipperRush attack=RipperRush.RIP;
    private int opponent=-1, sequence, hook=1;
    static final int CUT_TICKS = 4, FOLLOW_THROUGH = 6;
    static final double CLAW_REACH = 2.6;
    static final Component GUARD_NAME = Component.translatable("entity.soulwastes.ripper_guard");
    GuardPatrol patrol;
    NobleRipper noble;
    RipperAlarm alarm;
    Vec3 alarmPost;
    int quiet;
    private final DynamicGameEventListener<RipperHearing> hearing;
    final FlightSteering steering = new FlightSteering();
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
        if (!hit || !isAlive() || isNoAi() || SoulWastes.occupied(this)) return hit;
        boolean defend=source.getEntity() instanceof LivingEntity attacker && !hasSoul(attacker) && canCounter(attacker);
        if (this instanceof Regent || getType()==WastesMobs.RIPPER &&
                (isGuard() || defend || getAttachedOrElse(WastesMobs.POSE,IDLE)==RAGE)) {
            // DamageSource resolves projectile owners. A personal attack
            // provokes only this noble, unlike theft or a Queen's alarm.
            if (source.getEntity() instanceof LivingEntity shooter && canCounter(shooter)
                    && distanceToSqr(shooter)<=48*48) {
                if (defend) stopFleeing();
                if (noble!=null) noble.offendedBy(shooter);
                aggressor=shooter;
                provoked=200;
                lastSeen=shooter.position();
            }
            return hit;
        }
        if (getType()!=WastesMobs.RIPPER) return hit;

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
        forgetAttacker();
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
        if (roam==null || distanceToSqr(roam)<.25 || horizontalCollision || verticalCollision) {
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
        forgetAttacker();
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
        forgetAttacker();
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
        forgetAttacker();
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
        if (!(prey instanceof ServerPlayer) && windup==0) {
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
    Vec3 approach(ServerLevel level, Vec3 aim, boolean launching) {
        if (patrol==null || !launching && position().distanceToSqr(aim)>36) return aim;
        for (var other : level.getEntitiesOfClass(Ripper.class,getBoundingBox().inflate(3),
                r -> r!=this && r.isAlive() && r.prey==prey)) {
            var gap = position().subtract(other.position());
            double sign = getId()<other.getId() ? -1 : 1;
            // Pick opposite sides of the line from the pair's midpoint to
            // the victim. Keep the lanes apart even on a diagonal approach.
            var forward=aim.subtract(position()).add(gap.scale(.5)).horizontal().normalize();
            var side=new Vec3(-forward.z,0,forward.x);
            if (side.lengthSqr()==0) side=new Vec3(1,0,0);
            double offset=gap.dot(side);
            var flank=aim.add(side.scale(Math.copySign(launching ? 1.65 : 1.18,
                    Math.abs(offset)<.05 ? sign : offset)));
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
            SoulFeast.expire(this);
            // Empty hosts keep NoAI even when a Lost Soul takes over. Check
            // occupancy separately, including after a save or a pilot exit.
            if (hasAttached(SoulWastes.EMPTY)) pose(SoulWastes.occupied(this) ? IDLE : STUNNED);
            if (getType()==WastesMobs.RIPPER && windup==0 && hasAttached(WastesMobs.ACTION)) {
                int action=getAttachedOrThrow(WastesMobs.ACTION);
                int age=((int)server.getGameTime()-(action>>>4)) & 0xffffff;
                if ((action&15)!=Regent.Move.SWEEP.ordinal() || age>=CUT_TICKS+FOLLOW_THROUGH
                        || stunTicks>0 || fleeing>0 || soothed>0) removeAttached(WastesMobs.ACTION);
            }
            if (stunTicks==0) sounds.tick(server, this);
        }
    }

    @Override public boolean onClimbable() { return false; }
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

    // Only the actual attacker bypasses normal soul detection. In particular,
    // losing a soul must end the fight with the newly vacant host.
    private boolean canCounter(LivingEntity e) {
        if (e==this || !e.isAlive() || e.level()!=level() || isAlliedTo(e)) return false;
        if (hasSoul(e)) return true;
        return e instanceof Mob && !(e instanceof Ripper || e instanceof SoulLarva)
                && !e.hasAttached(SoulWastes.EMPTY) && !Spirits.carried(e) && !Burial.resting(e);
    }

    boolean targetable(LivingEntity e) {
        return e==aggressor ? canCounter(e) : hasSoul(e);
    }

    void forgetAttacker() {
        aggressor=null;
        lastSeen=null;
        provoked=0;
        rushAim=null;
    }

    void trackAttacker() {
        if (aggressor==null) return;
        if (--provoked<=0 || !canCounter(aggressor)
                || distanceToSqr(aggressor)>48*48) {
            // Do not erase a lunge that has already left the ground.
            aggressor=null;
            lastSeen=null;
        } else if (hasLineOfSight(aggressor)) lastSeen=aggressor.position();
    }

    boolean pursueAttacker() {
        if (lastSeen==null || position().distanceToSqr(lastSeen)<2.25) return false;
        if (patrol!=null) patrol.chase(position());
        glide(lastSeen,.44);
        return true;
    }

    boolean hunts() { return noble==null || noble.alert(this); }

    static boolean looseSpirit(LivingEntity e) {
        return SoulWastes.form(e)==SoulWastes.LOOSE || e instanceof LostSoul soul && soul.ejected;
    }

    boolean sees(LivingEntity e) {
        if (e==null || e==this || !e.isAlive() || e.level()!=level() || !targetable(e)) return false;
        if (e==aggressor) return distanceToSqr(e)<=48*48 && hasLineOfSight(e);
        if (noble!=null) return noble.sees(this,e);
        // Check the actual soul in sight. Changing pose never creates sound
        // or erases an existing chase. Cover still breaks visual contact.
        double distance = distanceToSqr(e);
        double range = 24 * PhaseEffect.visibility(e);
        if (distance>range*range) return false;
        if (alarm!=null && alarm.kind!=RipperAlarm.Kind.NOISE && !alarm.arrived() && !(e instanceof ServerPlayer) && !looseSpirit(e))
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
        trackAttacker();
        // A missed lunge may leave the claws ready during a visible pursuit.
        // Once the flight ends, cover or leaving detection range breaks that hold.
        if (windup>0 && (prey==null || !prey.isAlive() || prey.level()!=level || !targetable(prey)
                || windup>=attack.contact && cutAt==0 && !sees(prey))) windup=0;
        boolean committed=windup>0;
        boolean searching = !committed && !sees(prey);
        if (!committed && aggressor!=null && sees(aggressor) && (searching || !looseSpirit(prey))) {
            prey=aggressor;
        } else if (searching) {
            prey = null;
            if (alarm==null) alarmPost = null;
            windup = 0;
            if (tickCount % 5 == 0 && hunts()) {
                prey = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(24),this::sees).stream()
                        .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            }
        }
        if (prey == null) {
            if (pursueAttacker()) { pose(DETECTED); return; }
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
        boolean exposed = SoulWastes.ghost(prey) || looseSpirit(prey);
        double distance=position().distanceToSqr(aim);
        if (exposed) {
            glide(approach(level,aim,false),.51);
            pose(RAGE);
            windup = 0;
            if (cooldown == 0 && getBoundingBox().inflate(0.23).intersects(prey.getBoundingBox())) {
                if (looseSpirit(prey)) {
                    if (ripSoul(prey,this)) {
                        heal(4);
                        sounds.strike(level, this);
                    }
                    prey = null;
                } else if (hitSpirit(level,prey,5)) {
                    sounds.strike(level, this);
                }
                cooldown = 12;
            }
        } else if (cooldown>0 && attack!=RipperRush.RIP && distance<9) {
            // Keep room for the other claw instead of crossing through the
            // victim during recovery and having to turn all the way around.
            var gap=aim.subtract(position());
            var forward=gap.horizontal().normalize();
            var next=forward.scale(Math.clamp((gap.horizontalDistance()-2)*.24,-.18,.18))
                    .add(-forward.z*hook*.08,Math.clamp(gap.y*.2,-.12,.12),forward.x*hook*.08);
            setDeltaMovement(getDeltaMovement().lerp(next,.45));
            WastesMobs.face(this,gap);
            pose(DETECTED);
        } else if (cooldown>0 || windup==0 && (prey instanceof LostSoul ? distance>CLAW_REACH*CLAW_REACH
                : distance>RipperRush.RIP.range*RipperRush.RIP.range)) {
            glide(approach(level,aim,false),prey==aggressor ? .48 : .32);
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
            readyClaws(level,aim,distance);
        }
        // An immediate hit takes precedence over a simultaneous recognition call.
        if (searching && prey != null) sounds.notice(level, this);
    }

    private void readyClaws(ServerLevel level, Vec3 aim, double distanceSqr) {
        if (++windup==1) {
            if (opponent!=prey.getId()) {
                opponent=prey.getId();
                // Preserve the long ripping lunge against distant souls. At
                // close range, counter armed resistance before the extraction.
                boolean fighting=!hasSoul(prey) || !LostSouls.occupied(prey) && distanceSqr<=4.5*4.5
                        && (prey==aggressor || prey.getArmorValue()>0 || prey instanceof Mob mob && mob.getTarget()==this);
                sequence=fighting ? 0 : 2;
            }
            attack=switch (sequence) {
                case 0 -> RipperRush.FLURRY;
                case 1 -> RipperRush.SWEEP;
                default -> hasSoul(prey) ? RipperRush.RIP : RipperRush.FLURRY;
            };
            if (attack==RipperRush.FLURRY) hook=-hook;
            rushAim=null;
            cutAt=0;
            clawAction(level,Regent.Move.GRASP);
        }
        pose(WINDUP);
        boolean inReach=distanceSqr<=CLAW_REACH*CLAW_REACH && hasLineOfSight(prey);
        // Launching commits the flight line, not the blades. Only the server
        // releases the hooks, so even a long pursuit cannot play a phantom cut.
        if (cutAt==0 && windup>=attack.contact-CUT_TICKS && inReach) {
            cutAt=windup;
            cutDirection=aim.subtract(position());
            clawAction(level,Regent.Move.SWEEP);
            RipperSounds.swish(this,1.0f);
        }
        if (cutAt==0) {
            if (windup<=attack.contact) attack.advance(this,windup,prey);
            else glide(approach(level,aim,false),.44);
            return;
        }
        // Ease out of the lunge along the original cut. Leave room for the
        // curved blades to cross the target instead of flying through it.
        int remaining=CUT_TICKS-(windup-cutAt);
        advanceCut(cutDirection,remaining,1.72);
        if (remaining>0) return;
        // The victim can still dodge away, pass behind us or duck behind cover.
        if (inReach && cutDirection.horizontal().dot(aim.subtract(position()))>=0) strike(level);
        else pose(DETECTED);
        cooldown=attack==RipperRush.FLURRY ? 7 : RIP_RECOVERY;
        sequence=attack==RipperRush.FLURRY ? 1 : attack==RipperRush.SWEEP ? 2 : 0;
        windup=0;
    }

    void advanceCut(Vec3 direction,int remaining,double standOff) {
        double travel=Math.max(0,direction.length()-standOff);
        double step=travel*2*remaining/(CUT_TICKS*(CUT_TICKS+1));
        setDeltaMovement(direction.normalize().scale(step));
        WastesMobs.face(this,direction);
    }

    private void clawAction(ServerLevel level, Regent.Move phase) {
        int start=(int)level.getGameTime() & 0xffffff;
        int claw=attack==RipperRush.FLURRY ? (hook<0 ? 1 : 2) : attack==RipperRush.SWEEP ? 3 : 0;
        setAttached(WastesMobs.ACTION,(claw<<28)|(start<<4)|phase.ordinal());
    }

    void idle(ServerLevel level) {
        if (noble!=null && !patrol.retracing()) { noble.rummage(level,this); return; }
        pose(IDLE);
        if (patrol != null) { patrol.tick(level, this); return; }
        if (roam == null || tickCount % 65 == 0 || horizontalCollision || verticalCollision)
            roam = FlightSteering.wander(this,8,3);
        glide(roam, 0.095);
    }

    static void noticeSoul(ServerLevel level, Mob soul, LivingEntity attacker) {
        for (var r : level.getEntitiesOfClass(Ripper.class, soul.getBoundingBox().inflate(24))) {
            if (r.getType()!=WastesMobs.RIPPER || !r.isAlive() || r.isNoAi() || SoulWastes.occupied(r)
                    || r.stunTicks>0 || r.soothed>0 || r.fleeing>0) continue;
            if (r!=attacker && (r.windup>0 || !r.sees(soul))) continue;
            r.prey=soul;
            r.pose(RAGE);
            // Give the spirit time to separate even if a second hunter
            // already overlaps the host when the claws land.
            r.cooldown=Math.max(r.cooldown,10);
        }
    }

    static boolean exposedSpirit(LivingEntity e) {
        return e instanceof LostSoul || SoulWastes.ghost(e);
    }

    boolean hitSpirit(ServerLevel level, LivingEntity victim, float damage) {
        if (!victim.isAlive() || !exposedSpirit(victim)) return false;
        if (!(victim instanceof ServerPlayer)) return ripSoul(victim,this);
        // The death callback clears the player's spirit form and may move them.
        var center=victim.getEyePosition();
        boolean hit=victim.hurtServer(level,damageSources().mobAttack(this),damage);
        if (hit && victim.isDeadOrDying()) SoulFeast.eaten(this,center);
        return hit;
    }

    static boolean ripSoul(LivingEntity victim, LivingEntity attacker) {
        if (!victim.isAlive()) return false;
        var center=victim.getBoundingBox().getCenter();
        if (SoulWastes.form(victim)==SoulWastes.LOOSE) {
            if (!LooseSouls.consume(victim)) return false;
        } else if (victim instanceof LostSoul) {
            if (SoulFeast.feeds(attacker)) victim.playSound(net.minecraft.sounds.SoundEvents.SOUL_ESCAPE,.8f,1.2f);
            else Spirits.burst(victim);
            victim.discard();
        } else if (LostSouls.occupied(victim)) return LostSouls.eject(victim,attacker);
        else return victim instanceof Mob mob && hasSoul(mob) && LooseSouls.eject(mob,attacker,true);
        SoulFeast.eaten(attacker,center);
        return true;
    }

    private void strike(ServerLevel level) {
        if (attack!=RipperRush.RIP || !hasSoul(prey)) {
            boolean quick=attack==RipperRush.FLURRY;
            if (prey.hurtServer(level,damageSources().mobAttack(this),quick ? 4 : 7))
                sounds.strike(level,this);
            pose(DETECTED);
            return;
        }
        if (prey==aggressor) forgetAttacker();
        if (prey instanceof ServerPlayer target) {
            Vec3 away = target.position().subtract(position());
            if (away.horizontalDistanceSqr() < 0.01) away = target.getLookAngle().reverse();
            if (!Spirits.tearOut(target)) return;
            Phasing.launch(target, away);
            // Finish the physical strike before switching to the chase voice.
            sounds.strike(level, this);
            pose(RAGE);
        } else {
            var victim = prey;
            prey = null;
            pose(IDLE);
            // An ordinary extraction sets prey to the escaping spirit.
            // Heal only once, when it is actually caught.
            if (ripSoul(victim,this) && prey==null) heal(4);
            sounds.strike(level, this);
        }
    }
}
