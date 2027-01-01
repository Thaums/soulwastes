package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class Regent extends Ripper {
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
        // Start the air cut on the forward stroke. Only the free pair swings
        // while carrying a captive.
        boolean swingsAt(int age) {
            return switch (this) {
                case GRASP, SWEEP -> age==rush().contact-4;
                case FLURRY -> {
                    int offset=age-(rush().contact-4);
                    yield offset>=0 && offset<=33 && offset%11==0;
                }
                case DIVE -> age==18;
                case CARRY -> age%36==22;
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
    private Move move=Move.REST;
    private int age, delay, nextCommand, combo, respite;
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
        age=0;
        move=next;
        rushAim=null;
        if (next==Move.STUN || next==Move.CARRY || prey==null) {
            pursuit=null;
            chained=false;
        }
        // One update per transition. Evaluate the animation on each client
        // against the shared world clock rather than sending each frame.
        int start=(int)level().getGameTime() & 0xffffff;
        setAttached(WastesMobs.ACTION,(start<<4)|next.ordinal());
        pose(furious ? RAGE : switch(next) {
            case REST, STUN -> IDLE;
            case GRASP -> WINDUP;
            default -> DETECTED;
        });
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

    boolean freeFromBehind(ServerPlayer p) {
        if (procession==null || SoulWastes.form(p)!=SoulWastes.FREE || p.level()!=level()
                || distanceToSqr(p)>16 || !p.hasLineOfSight(this)) return false;
        if (front(p.position())<-.2) stagger();
        else p.sendOverlayMessage(Component.translatable("soulwastes.procession"));
        return true;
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
            float yaw=previous+Math.clamp(Mth.wrapDegrees(getYRot()-previous),-6,6);
            setYRot(yaw);
            setYHeadRot(yaw);
            setYBodyRot(yaw);
        }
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
        // AI chooses velocity before travel. Seat the mannequin after travel.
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
        boolean hit=super.hurtServer(level,source,blocked ? amount*.18f : amount);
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
        if (e==null || e==this || !e.isAlive() || level()!=e.level() || !hasSoul(e)) return false;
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

    private void start(Move next) {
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

    private void strike(ServerLevel level,double reach,float damage,double arc) {
        var center=getBoundingBox().getCenter();
        for (var victim:level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(reach),Ripper::hasSoul)) {
            if (victim==this || center.distanceToSqr(victim.getBoundingBox().getCenter())>reach*reach
                    || front(victim.position())<arc || !hasLineOfSight(victim)) continue;
            if (SoulWastes.form(victim)==SoulWastes.LOOSE) LooseSouls.consume(victim);
            else victim.hurtServer(level,damageSources().mobAttack(this),damage);
        }
        sounds.strike(level,this);
    }

    private void grasp(ServerLevel level) {
        if (!detects(prey) || prey.distanceToSqr(this)>10 || front(prey.position())<-.05) return;
        if (prey instanceof ServerPlayer p) {
            boolean original=Spirits.of(p)==null;
            if (!Spirits.tearOut(p)) return;
            Phasing.launch(p,p.position().subtract(position()));
            if (original) procession=FuneralProcession.begin(this,Spirits.of(p));
        } else if (prey instanceof LostSoul soul) {
            Spirits.burst(soul);
            soul.discard();
        } else if (LostSouls.occupied(prey)) LostSouls.consume(prey);
        else if (prey instanceof Mob mob) LooseSouls.empty(mob);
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

    private void fight(ServerLevel level) {
        age++;
        if (move.swingsAt(age) && (move!=Move.CARRY || procession!=null)) {
            boolean upper = move!=Move.GRASP && (move!=Move.FLURRY || age<30);
            RipperSounds.swish(this, upper ? RipperSounds.REGENT_UPPER_PITCH : RipperSounds.REGENT_LOWER_PITCH);
        }
        var rush=move.rush();
        boolean advancing=rush!=null && age<=rush.contact;
        if (advancing) rush.advance(this,age,prey);
        else if ((move==Move.GUARD || move==Move.FLURRY || rush!=null && age>rush.contact+3)
                && detects(prey)) press(move==Move.FLURRY ? .48 : .32);
        else if (move!=Move.CARRY) brake();
        if (move==Move.STUN || move==Move.ROAR) {
            if (move==Move.STUN && age%4==0)
                level.sendParticles(ParticleTypes.END_ROD,getX(),getY()+2.5,getZ(),4,.68,.12,.68,.01);
            if (age>=move.duration) { change(Move.REST); delay=10; }
            return;
        }
        if (move==Move.CARRY) {
            if (procession==null) { change(Move.REST); delay=60; return; }
            procession.tick(level);
            if (age%36==26) strike(level,3.25,4,.15);
            if (age%72==12) playSound(RipperSounds.Cue.FLUTTER_SHORT.sound,1,.7f);
            return;
        }
        if (!advancing && prey!=null && prey.isAlive() && (age<9 || move==Move.FLURRY || move==Move.GUARD))
            WastesMobs.face(this,prey.position().subtract(position()));
        switch(move) {
            case SWEEP -> { if (age==rush.contact) strike(level,4.35,8,-.25); }
            case FLURRY -> {
                // The opening mandible rattle already spans all four impacts.
                if (age>=rush.contact && age<=46 && (age-rush.contact)%11==0) strike(level,3.7,4,.05);
            }
            case GRASP -> { if (age==rush.contact) grasp(level); }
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

    @Override protected void customServerAiStep(ServerLevel level) {
        if (throne==null || patrol==null) bind(blockPosition().below(2));
        if (quiet>0) quiet--;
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
                        .min(Comparator.comparingDouble(e->distanceToSqr(e)+(e instanceof ServerPlayer ? 0 : 300))).orElse(null);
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
            patrol.tick(level,this);
            if (furious) pose(RAGE);
            return;
        }
        if (alarm!=null) endInvestigation();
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
            if (next==Move.GRASP && SoulWastes.ghost(prey)) next=Move.SWEEP;
            if (next==Move.GUARD && dist>36) next=Move.SWEEP;
            if (next==Move.DIVE && !RipperSteering.clear(level,this,getBoundingBox().expandTowards(0,3,0))) next=Move.SWEEP;
            WastesMobs.face(this,prey.position().subtract(position()));
            start(next);
        } else press(furious ? .64 : .54);
    }
}
