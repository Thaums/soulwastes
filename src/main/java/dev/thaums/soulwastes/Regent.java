package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class Regent extends Ripper {
    private static final TagKey<DamageType> NON_PHYSICAL =
            TagKey.create(Registries.DAMAGE_TYPE,SoulWastes.id("non_physical"));

    enum Move {
        REST(0), SWEEP(30), FLURRY(56), GRASP(34), DIVE(45), GUARD(23), CARRY(0), STUN(STUN_TICKS), ROAR(32);
        RipperRush rush() {
            return switch (this) {
                case SWEEP -> RipperRush.SWEEP;
                case GRASP -> RipperRush.GRASP;
                case FLURRY -> RipperRush.FLURRY;
                default -> null;
            };
        }
        // Each cut has four ticks of committed travel before contact.
        // The next cut cannot begin until the server releases that arm.
        int cutFrame(int index) {
            return rush().contact-CUT_TICKS+11*index;
        }

        int cuts() { return this==FLURRY ? 4 : 1; }

        boolean swingsAt(int age) {
            if (rush()!=null) {
                for (int i=0;i<cuts();i++) if (age==cutFrame(i)) return true;
                return false;
            }
            return switch (this) {
                case DIVE -> age==18;
                default -> false;
            };
        }
        final int duration;
        Move(int duration) { this.duration=duration; }
        static final Move[] ALL=values();
    }

    private final ServerBossEvent bar;
    private final List<Ripper> escort=new ArrayList<>();
    BlockPos throne;
    Rotation shaftTurn=Rotation.NONE;
    FuneralProcession procession;
    private LivingEntity collection;
    private final Map<UUID,Integer> failedPickups=new HashMap<>();
    private Vec3 pickupPoint;
    private int searchDelay,approachTicks;
    private Move move=Move.REST;
    private int age, delay, nextCommand, combo, respite;
    private int released, flightAge;
    private LivingEntity swatTarget;
    private int swatAge;
    private Vec3 swatDirection;
    static final int SWAT_CONTACT=7, SWAT_END=14;
    private static final double SWAT_REACH=3.25;
    private Vec3 stroke;
    private static final double SWEEP_REACH=4.35, FLURRY_REACH=3.7;
    private boolean furious, chained;
    private float pursuitWeight, oldPursuitWeight;
    private Vec3 dive, pursuit;
    private int lostSight;

    Regent(EntityType<? extends Regent> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        xpReward=60;
        bar=level.isClientSide() ? null : new ServerBossEvent(getUUID(),Component.translatable("entity.soulwastes.regent"),
                BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.NOTCHED_10);
        if (bar!=null) bar.setVisible(false);
    }

    void bind(BlockPos origin) { bind(origin,Rotation.NONE); }

    private BlockPos inShaft(int x,int y,int z) {
        return throne.offset(new BlockPos(x,y,z).rotate(shaftTurn));
    }

    void bind(BlockPos origin,Rotation turn) {
        throne=origin.immutable();
        shaftTurn=turn;
        var route=List.of(throne.above(10),inShaft(0,3,-3),inShaft(0,2,2),
                inShaft(0,11,3),inShaft(0,19,1),inShaft(0,18,-3),throne.above(10));
        guard(route.getFirst(),route);
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (throne!=null) out.store("Throne",BlockPos.CODEC,throne);
        out.store("ShaftTurn",Rotation.CODEC,shaftTurn);
        out.putBoolean("Desecrated",furious);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        throne=in.read("Throne",BlockPos.CODEC).orElse(null);
        shaftTurn=in.read("ShaftTurn",Rotation.CODEC).orElse(Rotation.NONE);
        furious=in.getBooleanOr("Desecrated",false);
        if (furious) pose(RAGE);
    }

    @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); bar.addPlayer(p); }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }

    @Override public void die(DamageSource source) {
        if (bar!=null) standDown();
        super.die(source);
    }

    @Override public void onRemoval(RemovalReason reason) {
        if (bar!=null) { standDown(); bar.removeAllPlayers(); }
        super.onRemoval(reason);
    }

    @Override void standDown() {
        if (procession!=null) procession.release();
        if (investigating()) endInvestigation();
        clearOrders();
        prey=null;
        forgetAttacker();
        bar.setVisible(false);
        change(Move.REST);
    }

    private void clearOrders() {
        for (var ally:escort) if (ally.isAlive()) ally.dismiss(this);
        escort.clear();
    }

    private void change(Move next) {
        age=released=flightAge=0;
        stroke=null;
        if (move==Move.CARRY) stopSwat();
        move=next;
        rushAim=null;
        if (next!=Move.REST) collection=null;
        if (next==Move.STUN || next==Move.CARRY || prey==null) {
            pursuit=null;
            chained=false;
        }
        syncAction();
        pose(furious ? RAGE : switch(next) {
            case REST, STUN -> IDLE;
            case GRASP -> WINDUP;
            default -> DETECTED;
        });
    }

    // ACTION uses four bits for the move, 24 for the world clock and the
    // remaining four for released cuts. A listener joining during a hold
    // sees the same loaded pose without a stream of per-tick packets.
    private void syncAction() {
        int start=((int)level().getGameTime()-age) & 0xffffff;
        setAttached(WastesMobs.ACTION,(released<<28)|(start<<4)|move.ordinal());
    }

    Move action() { return move; }
    @Override boolean vulnerable() { return furious && move==Move.STUN && !isNoAi() && !SoulWastes.occupied(this); }

    private void stagger() {
        if (procession!=null) procession.release();
        if (investigating()) endInvestigation();
        clearOrders();
        bellProtection=BELL_COOLDOWN;
        prey=null;
        brake();
        forgetAttacker();
        change(Move.STUN);
        playSound(RipperSounds.Cue.WHEEZE.sound,1.5f,.6f);
    }

    private double front(Vec3 at) {
        return getForward().horizontal().normalize().dot(at.subtract(position()).horizontal().normalize());
    }

    @Override void glide(Vec3 goal,double speed) {
        boolean patrolling=move==Move.REST && prey==null && alarm==null;
        float previous=getYRot();
        super.glide(goal,patrolling && !furious ? speed*.73 : speed);
        if (move==Move.CARRY) {
            // Turn the burden gradually, including at the top of the shaft.
            carryYaw(previous+Math.clamp(Mth.wrapDegrees(getYRot()-previous),-6,6));
        }
    }

    void carryYaw(float yaw) {
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
    }

    float pursuitWeight(float delta) { return Mth.lerp(delta,oldPursuitWeight,pursuitWeight); }

    @Override public void tick() {
        super.tick();
        // Rage persists through patrol and reload. Use the synced aggression
        // flag to tell clients when the Regent actually has someone to chase.
        if (level().isClientSide()) {
            oldPursuitWeight=pursuitWeight;
            pursuitWeight=Mth.approach(pursuitWeight,isAggressive() ? 1 : 0,.12f);
        } else if (furious && !isNoAi()) {
            setAggressive(prey!=null && prey.isAlive() && move!=Move.CARRY && move!=Move.STUN);
        }
        // AI chooses velocity before travel. Seat the captive after travel.
        if (procession!=null) procession.follow();
    }

    @Override boolean listening() { return move==Move.REST && super.listening(); }

    void bell(BlockPos pos,BlockPos source,RipperAlarm.Group group) {
        if (!isAlive() || isNoAi() || move==Move.STUN) return;
        double d=distanceToSqr(Vec3.atCenterOf(pos));
        if (d<=STUN_RADIUS*STUN_RADIUS) {
            if (bellProtection==0) stagger();
        } else if (d<=48*48 && move==Move.REST && prey==null) {
            hear(source,RipperAlarm.Kind.ALARM,group);
        }
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        var from=source.getSourcePosition();
        boolean blocked=move==Move.GUARD && age>=5 && from!=null && front(from)>.25
                && !source.is(DamageTypeTags.BYPASSES_ARMOR);
        float before=getHealth()+getAbsorptionAmount();
        boolean hit=super.hurtServer(level,source,blocked ? amount*.18f : amount);
        // Check the impact itself. A trap or stray projectile may have no attacker.
        if (hit && procession!=null && !source.is(NON_PHYSICAL) && getHealth()+getAbsorptionAmount()<before) {
            procession.release();
            searchDelay=60;
            change(Move.REST);
        }
        if (hit && blocked && isAlive()) {
            playSound(net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,1,.67f);
            if (detects(aggressor)) {
                prey=aggressor;
                if (combo%5==3) combo++;
                start(Move.FLURRY);
            }
        }
        return hit;
    }

    private boolean detects(LivingEntity e) {
        if (e==null || e==this || !e.isAlive() || level()!=e.level() || !targetable(e)) return false;
        // The patrol boundary governs acquisition only. A fight can move
        // down a gallery without the Regent breaking off at the doorway.
        if (e==aggressor || e==prey) return distanceToSqr(e)<=48*48 && hasLineOfSight(e);
        double range=(SoulWastes.ghost(e) || e instanceof LostSoul ? 17 : 10)
                *PhaseEffect.visibility(e);
        if (alarm!=null && e.distanceToSqr(alarmPost)<25) range=25;
        return distanceToSqr(e)<=range*range && (patrol.inRange(e) || alarm!=null && e.distanceToSqr(alarmPost)<225)
                && hasLineOfSight(e);
    }

    @Override float callPitch() { return .84f; }

    @Override boolean inCombat() { return move != Move.REST || super.inCombat(); }

    private void call(ServerLevel level) {
        nextCommand=furious ? 120 : 180;
        clearOrders();
        var guards=level.getEntitiesOfClass(Ripper.class,getBoundingBox().inflate(56),
                r->r.isAlive() && !(r instanceof Regent) && r.isGuard() && r.noble==null && !r.isNoAi());
        guards.sort(Comparator.comparingDouble(this::distanceToSqr));
        if (guards.isEmpty()) return;
        playSound(Regalia.COMMAND,1.5f,callPitch());
        var group=new RipperAlarm.Group();
        var intercept=prey.position().add(prey.getDeltaMovement().horizontal().scale(10));
        var exits=List.of(inShaft(-7,1,0),inShaft(-7,patrolDeck(level),0));
        for (var r:guards) {
            int i=escort.size();
            var post=i==0 ? prey.blockPosition() : i==1 ? BlockPos.containing(intercept) : exits.get(i-2);
            r.order(this,post,group);
            if (r.commandedBy(this)) escort.add(r);
            if (escort.size()==(furious ? 4 : 3)) break;
        }
    }

    private int patrolDeck(ServerLevel level) {
        for (int y : new int[]{16,14,12}) {
            var p=inShaft(-8,y,0);
            if (level.hasChunkAt(p) && level.getBlockState(p).isSolid()) return y+1;
        }
        return 13;
    }

    void start(Move next) {
        change(next);
        if (next==Move.DIVE) dive=null;
        var cue=switch(next) {
            case GRASP -> RipperSounds.Cue.NOTICE;
            case DIVE -> RipperSounds.Cue.FLUTTER_LONG;
            case FLURRY -> RipperSounds.Cue.MANDIBLE;
            case GUARD -> RipperSounds.Cue.WHEEZE;
            default -> RipperSounds.Cue.FLUTTER_SHORT;
        };
        playSound(cue.sound,1.2f,.72f);
    }

    private boolean inArc(LivingEntity victim,double reach,double arc) {
        return getBoundingBox().getCenter().distanceToSqr(victim.getBoundingBox().getCenter())<=reach*reach
                && front(victim.position())>=arc && hasLineOfSight(victim);
    }

    private void strike(ServerLevel level,double reach,float damage,double arc) {
        boolean hit=false;
        for (var victim:level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(reach),this::targetable)) {
            if (victim==this || Spirits.carried(victim) || !inArc(victim,reach,arc)) continue;
            if (exposedSpirit(victim)) hitSpirit(level,victim,damage);
            else victim.hurtServer(level,damageSources().mobAttack(this),damage);
            hit=true;
        }
        if (hit) sounds.strike(level,this);
    }

    void stopSwat() {
        swatTarget=null;
        swatAge=0;
        swatDirection=null;
        removeAttached(WastesMobs.SWAT);
    }

    private boolean withinReach(LivingEntity e) {
        return e!=this && e.isAlive() && e.level()==level() && targetable(e) && !Spirits.carried(e)
                && inArc(e,SWAT_REACH,exposedSpirit(e) ? -1.001 : .15);
    }

    // Attack with one free arm. Neither aiming nor recovery changes the
    // procession clock, heading, lower arms, velocity or destination.
    private void defendCaptive(ServerLevel level) {
        if (swatTarget==null) {
            // Keep the old forward defense against physical threats. A
            // visible spirit on either flank or behind us takes priority.
            boolean physical=age%36==SWAT_CONTACT;
            if (!physical && age%2!=0) return;
            swatTarget=level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(SWAT_REACH),
                    e->(physical || exposedSpirit(e)) && withinReach(e)).stream()
                    .min(Comparator.comparingDouble(e->distanceToSqr(e)+(exposedSpirit(e) ? 0 : 64))).orElse(null);
            if (swatTarget==null) return;
            var gap=swatTarget.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
            swatDirection=gap.normalize();
            var local=gap.yRot((float)Math.toRadians(getYRot()));
            // Low byte encodes 32 bearings and eight elevations. Separate
            // from ACTION so a new swing never restarts the pickup animation.
            int yaw=(int)Math.floor(Math.atan2(local.x,local.z)*16/Math.PI)&31;
            int pitch=Math.clamp((int)Math.round(Math.atan2(gap.y-.55,gap.horizontalDistance())*3)+4,0,7);
            setAttached(WastesMobs.SWAT,((int)level.getGameTime()<<8)|(pitch<<5)|yaw);
            return;
        }
        if (++swatAge==SWAT_CONTACT-CUT_TICKS) {
            if (!withinReach(swatTarget)) { stopSwat(); return; }
            RipperSounds.swish(this,RipperSounds.REGENT_UPPER_PITCH);
        }
        if (swatAge==SWAT_CONTACT && withinReach(swatTarget)) {
            var gap=swatTarget.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
            if (swatDirection.dot(gap.normalize())>=.35 || gap.lengthSqr()<1) {
                if (exposedSpirit(swatTarget)) {
                    if (hitSpirit(level,swatTarget,4)) {
                        if (swatTarget instanceof ServerPlayer p && p.isAlive()) {
                            var shove=gap.horizontal().normalize().scale(.65);
                            p.push(shove.x,.15,shove.z);
                            p.syncVelocity=true;
                        }
                        sounds.strike(level,this);
                    }
                } else if (swatTarget.hurtServer(level,damageSources().mobAttack(this),4)) {
                    sounds.strike(level,this);
                }
            }
        }
        if (swatAge>=SWAT_END) stopSwat();
    }

    private boolean canGrasp() {
        return detects(prey) && hasSoul(prey) && prey.distanceToSqr(this)<=10 && front(prey.position())>=-.05;
    }

    private void grasp(ServerLevel level) {
        if (!canGrasp()) return;
        LivingEntity empty=null;
        if (prey instanceof ServerPlayer p) {
            var session=Spirits.of(p);
            var host=session==null ? null : session.host;
            if (!Spirits.tearOut(p)) return;
            Phasing.launch(p,p.position().subtract(position()));
            // Ejecting a pilot leaves the host here, not their distant body.
            empty=host==null ? Spirits.of(p).body : host.target;
        } else if (ripSoul(prey,this) && prey.isAlive()) {
            empty=prey;
        }
        if (prey==aggressor) forgetAttacker();
        procession=FuneralProcession.begin(this,empty);
        sounds.strike(level,this);
        prey=null;
        clearOrders();
        if (procession!=null) change(Move.CARRY);
    }

    // Keep moving between blows without steering a released lunge. A
    // flurry follows the quarry between cuts, and guarding closes distance.
    private void press(double speed) {
        var gap=prey.position().add(0,.18,0).subtract(position());
        if (gap.lengthSqr()>2.5*2.5) glide(position().add(gap),speed);
        else {
            var side=new Vec3(-gap.z,0,gap.x).normalize().scale((combo&1)==0 ? .13 : -.13);
            setDeltaMovement(getDeltaMovement().lerp(side,.42));
        }
        WastesMobs.face(this,gap);
    }

    private boolean readyToCut() {
        return switch (move) {
            case GRASP -> canGrasp();
            case SWEEP -> inArc(prey,SWEEP_REACH,-.25);
            case FLURRY -> inArc(prey,FLURRY_REACH,.05);
            default -> false;
        };
    }

    private void closeForCut(RipperRush rush) {
        if (released==0 && flightAge+1<rush.contact && (flightAge<rush.launch || rushAim!=null))
            rush.advance(this,++flightAge,prey);
        else if (detects(prey)) press(furious ? .64 : .54);
        else brake();
    }

    private boolean lowerLeads(int index) {
        return move==Move.GRASP || move==Move.FLURRY && index>=2;
    }

    private void claws(ServerLevel level,RipperRush rush) {
        // The flight clock continues while the arm clock is held. Recheck
        // each individual flurry cut, even if a previous one connected.
        if (move.swingsAt(age+1)) {
            if (!detects(prey)) {
                change(Move.REST);
                delay=4;
                return;
            }
            if (!readyToCut()) {
                closeForCut(rush);
                return;
            }
            stroke=prey.position().add(0,.18,0).subtract(position());
            RipperSounds.swish(this,lowerLeads(released) ? RipperSounds.REGENT_LOWER_PITCH : RipperSounds.REGENT_UPPER_PITCH);
            age++;
            released++;
            syncAction();
        } else age++;

        if (released==0) {
            closeForCut(rush);
            return;
        }
        int remaining=move.cutFrame(released-1)+CUT_TICKS-age;
        if (remaining<0) {
            if (detects(prey) && (move==Move.FLURRY || remaining < -3)) press(move==Move.FLURRY ? .48 : .32);
            else brake();
            return;
        }
        // Commit to the original line. A side-step can evade the grasp and
        // a missed sweep still covers its original arc, never a new heading.
        advanceCut(stroke,remaining,lowerLeads(released-1) ? 1.72 : 2.04);
        if (remaining>0) return;
        switch (move) {
            case GRASP -> grasp(level);
            case SWEEP -> strike(level,SWEEP_REACH,8,-.25);
            case FLURRY -> strike(level,FLURRY_REACH,4,.05);
            default -> {}
        }
    }

    private void fight(ServerLevel level) {
        var rush=move.rush();
        if (rush!=null) {
            claws(level,rush);
            if (move==Move.REST || move==Move.CARRY) return;
        } else {
            age++;
            if (move.swingsAt(age))
                RipperSounds.swish(this,RipperSounds.REGENT_UPPER_PITCH);
            if (move==Move.GUARD && detects(prey)) press(.32);
            else if (move!=Move.CARRY) brake();
        }
        if (move==Move.STUN || move==Move.ROAR) {
            if (move==Move.STUN && age%4==0)
                level.sendParticles(ParticleTypes.END_ROD,getX(),getY()+2.5,getZ(),4,.68,.12,.68,.01);
            if (age>=move.duration) { change(Move.REST); delay=10; }
            return;
        }
        if (move==Move.CARRY) {
            if (procession==null) { change(Move.REST); searchDelay=60; delay=60; return; }
            procession.tick();
            if (procession!=null) defendCaptive(level);
            if (age%72==12) playSound(RipperSounds.Cue.FLUTTER_SHORT.sound,1,.7f);
            return;
        }
        if (rush==null && prey!=null && prey.isAlive() && (age<9 || move==Move.GUARD))
            WastesMobs.face(this,prey.position().subtract(position()));
        switch(move) {
            case DIVE -> {
                if (age<20) {
                    var toward=detects(prey) ? prey.position().subtract(position()).horizontal() : Vec3.ZERO;
                    var drift=toward.lengthSqr()>9 ? toward.normalize().scale(.26) : Vec3.ZERO;
                    setDeltaMovement(drift.add(0,verticalCollision ? 0 : .34,0));
                    WastesMobs.face(this,toward);
                } else {
                    if (age==20 && detects(prey)) {
                        dive=prey.position().add(0,.3,0);
                        playSound(RipperSounds.Cue.STRIKE.sound,1,.8f);
                    }
                    if (dive!=null) {
                        var diff=dive.subtract(position());
                        if (diff.lengthSqr()<1.1 || verticalCollision && age>21 || horizontalCollision) {
                            strike(level,4.35,10,-1);
                            dive=null;
                            level.sendParticles(ParticleTypes.SOUL,getX(),getY(),getZ(),20,1,.1,1,.05);
                        } else {
                            WastesMobs.face(this,diff);
                            setDeltaMovement(diff.normalize().scale(1.06));
                        }
                    }
                }
            }
            default -> {}
        }
        if (move!=Move.CARRY && age>=move.duration) {
            if (!chained && detects(prey) && distanceToSqr(prey)<=121
                    && (furious || move==Move.GRASP || move==Move.GUARD)) {
                chained=true;
                start(move==Move.SWEEP || move==Move.GUARD ? Move.FLURRY : Move.SWEEP);
            } else {
                chained=false;
                delay=furious ? 3 : 7;
                change(Move.REST);
            }
        }
    }

    // A failed approach or blocked carry should not monopolize the patrol.
    // Keep this local to the Regent, leaving possession and combat unaffected.
    void defer(LivingEntity body) {
        failedPickups.put(body.getUUID(),tickCount+600);
    }

    boolean deferred(LivingEntity body) {
        return failedPickups.getOrDefault(body.getUUID(),0)>tickCount;
    }

    private boolean skipPickup() {
        defer(collection);
        collection=null;
        searchDelay=5;
        return false;
    }

    private boolean collect() {
        if (collection==null) {
            if (searchDelay>0) return false;
            searchDelay=20;
            failedPickups.values().removeIf(until->until<=tickCount);
            collection=FuneralProcession.findBody(this);
            if (collection==null) return false;
            approachTicks=0;
            pickupPoint=null;
        }
        var body=collection;
        if (!FuneralProcession.available(body) || body.level()!=level() || distanceToSqr(body)>28*28) {
            collection=null;
            return false;
        }
        if (++approachTicks>160) return skipPickup();
        patrol.chase(position());
        if (pickupPoint!=null && position().distanceToSqr(pickupPoint)>.04) {
            glide(pickupPoint,.28);
            return true;
        }
        if (distanceToSqr(body)>6.25 || !hasLineOfSight(body)) {
            if (pickupPoint!=null) return skipPickup();
            glide(body.position().add(0,.18,0),.35);
            return true;
        }
        WastesMobs.face(this,body.position().subtract(position()));
        procession=FuneralProcession.begin(this,body);
        if (procession==null) {
            if (pickupPoint!=null || FuneralProcession.canLift(body,position(),getYRot())) return skipPickup();
            pickupPoint=FuneralProcession.pickupPoint(this,body);
            if (pickupPoint==null) return skipPickup();
            glide(pickupPoint,.28);
            return true;
        }
        // Travel runs before follow(). Do not coast into the wall after
        // checking the lift at this position.
        brake();
        setDeltaMovement(Vec3.ZERO);
        change(Move.CARRY);
        return true;
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (throne==null || patrol==null) bind(blockPosition().below(2));
        if (quiet>0) quiet--;
        if (searchDelay>0) searchDelay--;
        if (delay>0) delay--;
        if (bellProtection>0) bellProtection--;
        if (nextCommand>0) nextCommand--;
        trackAttacker();
        if (move!=Move.REST && detects(prey)) {
            pursuit=prey.position();
            lostSight=0;
        }
        if (!furious && getHealth()<=getMaxHealth()*.4f) {
            furious=true;
            pose(RAGE);
            playSound(Regalia.RAGE,1.6f,callPitch());
            if (move!=Move.CARRY && move!=Move.STUN) change(Move.ROAR);
        }
        bar.setProgress(Math.clamp(getHealth()/getMaxHealth(),0,1));
        bar.setColor(furious ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE);
        if (move!=Move.REST) {
            patrol.chase(position());
            fight(level);
            return;
        }
        if (prey!=aggressor && detects(aggressor)) {
            prey=aggressor;
            sounds.notice(level,this);
        } else if (!detects(prey)) {
            // Follow the last visible position for up to four seconds. Keep
            // the target through a brief occlusion without seeing through walls.
            if (prey!=null && pursuit!=null && prey.level()==level && prey.isAlive() && hasSoul(prey)
                    && distanceToSqr(prey)<=48*48 && ++lostSight<=80) {
                patrol.chase(position());
                if (position().distanceToSqr(pursuit)>1) glide(pursuit,.46);
                else brake();
                return;
            }
            pursuit=null;
            prey=null;
            if (tickCount%5==0)
                prey=level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(26),this::detects).stream()
                        .min(Comparator.comparingDouble(e->distanceToSqr(e)+(e instanceof ServerPlayer || exposedSpirit(e) ? 0 : 300))).orElse(null);
            if (prey!=null) sounds.notice(level,this);
        }
        if (prey==null) {
            if (pursueAttacker()) { pose(furious ? RAGE : DETECTED); return; }
            if (++respite==60) { clearOrders(); bar.setVisible(false); }
            if (alarm!=null) {
                patrol.chase(position());
                if (alarm.tick(level,this)) { pose(furious ? RAGE : DETECTED); return; }
                endInvestigation();
            }
            pose(furious ? RAGE : IDLE);
            if (collect()) return;
            patrol.tick(level,this);
            if (furious) pose(RAGE);
            return;
        }
        if (alarm!=null) endInvestigation();
        collection=null;
        pursuit=prey.position();
        lostSight=0;
        respite=0;
        bar.setVisible(prey instanceof ServerPlayer);
        patrol.chase(position());
        if (nextCommand==0 && prey instanceof ServerPlayer) call(level);
        pose(furious ? RAGE : DETECTED);
        double dist=distanceToSqr(prey);
        if (delay==0 && dist<=RipperRush.GRASP.range*RipperRush.GRASP.range) {
            Move next=switch(combo++%5) {
                case 0 -> Move.GRASP;
                case 1 -> Move.SWEEP;
                case 2 -> Move.GUARD;
                case 3 -> Move.FLURRY;
                default -> Move.DIVE;
            };
            if (next==Move.GRASP && (SoulWastes.ghost(prey) || !hasSoul(prey))) next=Move.SWEEP;
            if (next==Move.GUARD && dist>36) next=Move.SWEEP;
            if (next==Move.DIVE && !RipperSteering.clear(level,this,getBoundingBox().expandTowards(0,3,0))) next=Move.SWEEP;
            WastesMobs.face(this,prey.position().subtract(position()));
            start(next);
        } else press(furious ? .64 : .54);
    }
}
