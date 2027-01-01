package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The larvae on her carapace are live passengers,
 * saved once by vanilla, never replenished by a chunk reload. */
final class RipperQueen extends Ripper {
    static final int CLUTCH=BroodPatch.COUNT, REACH_TICKS=32;
    final ServerBossEvent bar;
    private final java.util.Set<ServerPlayer> tracking=new java.util.HashSet<>();
    private final List<ItemStack> pendingLoot=new ArrayList<>();
    private int pendingXp;
    private boolean collectingLoot;
    private BroodPatch[] brood;
    private BlockPos catacomb;
    BlockPos royalGate;
    private Vec3 nest, lastHit;
    private Entity attacker;
    private int hitMemory;
    private boolean lowVault;
    private QueenRetreat retreat;
    private final QueenHatching hatching=new QueenHatching();
    final BroodFlight schools=new BroodFlight();
    final QueenLaying laying=new QueenLaying();
    private double phase;
    private int hatched;
    private static final int DISTRESS_TICKS=160;
    private int danger, callDelay, reach, recovery;
    private LivingEntity intruder;

    RipperQueen(EntityType<? extends RipperQueen> type, Level level) {
        super(type,level);
        xpReward=1500;
        setPersistenceRequired();
        bar=level.isClientSide() ? null : new ServerBossEvent(getUUID(),getDisplayName(),
                BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.NOTCHED_20);
        if (bar!=null) bar.setVisible(false);
        laying.delay=90+random.nextInt(81);
    }

    void bind(BlockPos origin,int height) { bind(origin,height,false); }

    void bind(BlockPos origin,int height,boolean central) {
        catacomb=origin.immutable();
        nest=position();
        lowVault=height<=QueenChamber.LEGACY;
        retreat=height==QueenChamber.HEIGHT ? new QueenRetreat(central) : null;
    }

    boolean belongsTo(BlockPos floor) { return floor.equals(catacomb); }

    // Measure from the original nursery floor, even while fleeing through a shaft.
    boolean inWard(BlockPos pos) {
        if (catacomb==null || nest==null) return false;
        int x=pos.getX()-Mth.floor(nest.x), z=pos.getZ()-Mth.floor(nest.z);
        int floor=Mth.floor(nest.y)-2, y=pos.getY()-floor;
        if (Math.abs(x)>QueenWing.WIDTH+QueenWing.RADIUS || Math.abs(z)>QueenWing.DEPTH+QueenWing.RADIUS)
            return false;
        if (retreat==null) return Math.abs(x)<8 && Math.abs(z)<8 && y>0
                && y<(lowVault ? QueenChamber.LEGACY : QueenChamber.SINGLE);
        return QueenWing.contains(retreat.central(),floor-catacomb.getY(),x,y,z);
    }

    boolean ownsEgg(Vec3 at) {
        if (nest==null) return distanceToSqr(at)<=14*14;
        if (retreat==null && distanceToSqr(at)<=14*14) return true;
        return insideVault(at);
    }

    boolean insideVault(Vec3 at) {
        if (nest==null) return false;
        if (retreat==null) return Math.abs(at.x-nest.x)<=9 && Math.abs(at.z-nest.z)<=9 && Math.abs(at.y-nest.y)<=18;
        if (Math.abs(at.y-nest.y)>19) return false;
        for (var room : retreat.central() ? QueenWing.Vault.SANCTUM : QueenWing.Vault.RING) {
            var d=at.subtract(room.center(nest));
            if (Math.abs(d.x)<=9 && Math.abs(d.z)<=9) return true;
        }
        return false;
    }

    boolean sunken() { return retreat!=null && retreat.sunken(); }

    Vec3 home() {
        return nest==null ? position() : retreat==null ? nest : retreat.center(nest);
    }

    Vec3 broodWaypoint(Vec3 from) {
        return retreat==null ? null : retreat.follow(nest,from,position());
    }

    @Override boolean listening() { return false; }
    @Override void hear(BlockPos source,RipperAlarm.Kind kind,RipperAlarm.Group group) {}
    @Override void closeBell() {}
    @Override boolean vulnerable() { return false; }
    @Override public boolean isPushable() { return false; }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (catacomb!=null) out.store("Catacomb",BlockPos.CODEC,catacomb);
        if (royalGate!=null) out.store("RoyalGate",BlockPos.CODEC,royalGate);
        if (nest!=null) out.store("Nest",Vec3.CODEC,nest);
        out.putBoolean("LowVault",lowVault);
        if (retreat!=null) retreat.save(out);
        out.putDouble("FlightPhase",phase);
        out.putInt("ClutchSize",hatched);
        out.putInt("Distress",danger);
        out.putInt("CallDelay",callDelay);
        out.putInt("HatchDelay",hatching.delay);
        out.putInt("LayDelay",laying.delay);
        if (!pendingLoot.isEmpty()) out.store("PendingLoot",ItemStack.CODEC.listOf(),pendingLoot);
        if (pendingXp>0) out.putInt("PendingXP",pendingXp);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        brood=null;
        catacomb=in.read("Catacomb",BlockPos.CODEC).orElse(null);
        royalGate=in.read("RoyalGate",BlockPos.CODEC).orElse(null);
        nest=in.read("Nest",Vec3.CODEC).orElse(null);
        lowVault=in.getBooleanOr("LowVault",catacomb!=null);
        retreat=nest==null ? null : QueenRetreat.load(in);
        phase=in.getDoubleOr("FlightPhase",0);
        // Older queens already hatched six. Only add the new seats once,
        // even when some of the original brood are dead or out defending her.
        hatched=in.getIntOr("ClutchSize",in.getBooleanOr("Hatched",false) ? 6 : 0);
        danger=in.getIntOr("Distress",0);
        callDelay=in.getIntOr("CallDelay",0);
        hatching.delay=in.getIntOr("HatchDelay",0);
        laying.delay=in.getIntOr("LayDelay",laying.delay);
        pendingLoot.clear();
        in.read("PendingLoot",ItemStack.CODEC.listOf()).ifPresent(pendingLoot::addAll);
        pendingXp=in.getIntOr("PendingXP",0);
    }

    @Override protected boolean canAddPassenger(Entity entity) {
        return entity instanceof SoulLarva && getPassengers().size()<CLUTCH;
    }

    @Override protected void addPassenger(Entity rider) {
        super.addPassenger(rider);
        if (!level().isClientSide() && rider instanceof SoulLarva) assignPatch(rider);
    }

    private void assignPatch(Entity rider) {
        // Indices change when a neighbour detaches. Keep each survivor's saved
        // patch and find a vacancy for new or returning possessors.
        boolean[] used=new boolean[CLUTCH];
        for (var other : getPassengers()) if (other!=rider) {
            int slot=other.getAttachedOrElse(WastesMobs.BROOD_SLOT,-1);
            if (slot>=0 && slot<CLUTCH) used[slot]=true;
        }
        int saved=rider.getAttachedOrElse(WastesMobs.BROOD_SLOT,-1);
        if (saved>=0 && saved<CLUTCH && !used[saved]) return;
        for (int slot=0;slot<CLUTCH;slot++) if (!used[slot]) {
            rider.setAttached(WastesMobs.BROOD_SLOT,slot);
            return;
        }
    }

    QueenPose poseAt(float delta) {
        return QueenPose.sample(flight,delta,QueenLaying.motion(this,delta));
    }

    float heading() { return flight.initialized() ? flight.heading(1) : getYRot(); }

    Vec3 eggOrigin() { return position().add(poseAt(1).eggOffset(heading())); }

    QueenPose.Grip grip(Entity rider,float heading,float delta) {
        if (brood==null) brood=BroodPatch.scatter(getUUID());
        int slot=rider.getAttachedOrElse(WastesMobs.BROOD_SLOT,-1);
        // The ride packet can arrive just before the attachment.
        if (slot<0 || slot>=CLUTCH) slot=Math.clamp(getPassengers().indexOf(rider),0,CLUTCH-1);
        return poseAt(delta).grip(brood[slot],heading,level().getGameTime(),delta);
    }

    Vec3 landingPoint(SoulLarva larva) {
        assignPatch(larva);
        return position().add(grip(larva,heading(),1).offset());
    }

    @Override protected void positionRider(Entity rider, Entity.MoveFunction move) {
        if (!(rider instanceof SoulLarva)) { super.positionRider(rider,move); return; }
        float heading=heading();
        var offset=grip(rider,heading,1).offset();
        move.accept(rider,getX()+offset.x,getY()+offset.y,getZ()+offset.z);
        rider.setYRot(heading);
        rider.setYBodyRot(rider.getYRot());
        rider.setYHeadRot(rider.getYRot());
    }

    @Override float callPitch() { return 1.12f; }

    @Override boolean inCombat() { return threatened(); }

    boolean threatened() { return danger>0 && isAlive(); }
    LivingEntity intruder() {
        return valid(intruder) && !SoulWastes.ghost(intruder) ? intruder : null;
    }

    private boolean valid(LivingEntity e) {
        return e!=null && e.isAlive() && e.level()==level() && distanceToSqr(e)<=16*16
                && !(e instanceof Ripper || e instanceof SoulLarva || e instanceof LostSoul)
                && hasSoul(e) && hasLineOfSight(e);
    }

    private void warn(ServerLevel level,boolean hit) {
        // Sustained sight renews distress every tick, but only the initial
        // alarm and actual hits shake larvae off their individual patches.
        if (hit || danger==0) {
            // A newly spawned Queen can be struck before her first AI tick.
            if (isAlive()) mountClutch(level);
            int number=Math.min(getPassengers().size(),2+random.nextInt(3));
            for (int i=0;i<number;i++) {
                var riders=getPassengers();
                if (riders.get(random.nextInt(riders.size())) instanceof SoulLarva larva) larva.launch();
            }
        }
        danger=DISTRESS_TICKS;
        if (callDelay>0) return;
        callDelay=300;
        playSound(Regalia.SCREECH,2.2f,callPitch());
        var group=new RipperAlarm.Group(catacomb,royalGate);
        var bounds=catacomb==null ? getBoundingBox().inflate(48,24,48)
                : retreat!=null && retreat.central() ? new AABB(catacomb).inflate(CryptMaze.RADIUS,27,CryptMaze.RADIUS)
                : AABB.encapsulatingFullBlocks(catacomb.offset(-48,-5,-48),
                        catacomb.offset(retreat==null ? 68 : 48+QueenWing.EXTENSION,retreat==null ? 24 : 28,48));
        for (var r : level.getEntitiesOfClass(Ripper.class,bounds))
            if (r!=this) r.hear(blockPosition(),RipperAlarm.Kind.BROOD,group);
    }

    @Override public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        tracking.add(p);
        updateBar(p);
    }

    @Override public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        tracking.remove(p);
        bar.removePlayer(p);
    }

    private void updateBar(ServerPlayer p) {
        // Tracking extends through the walls and into unrelated burial shafts.
        // In the nine chambers the Queen can flee out of sight during a fight.
        if (isAlive() && (inWard(p.blockPosition()) || distanceToSqr(p)<=32*32
                && (threatened() || p.hasLineOfSight(this)))) bar.addPlayer(p);
        else bar.removePlayer(p);
    }

    @Override public void tick() {
        super.tick();
        if (bar==null || !isAlive()) return;
        bar.setProgress(Math.clamp(getHealth()/getMaxHealth(),0,1));
        if (tickCount%5==0 || tickCount==1) {
            bar.setName(getDisplayName());
            for (var p : tracking) updateBar(p);
            bar.setVisible(!bar.getPlayers().isEmpty());
        }
    }

    @Override public void onRemoval(RemovalReason reason) {
        tracking.clear();
        if (bar!=null) bar.removeAllPlayers();
        super.onRemoval(reason);
    }

    // Roll loot while vanilla still has the killer, their enchantments and
    // the damage source. Only defer spawning the resulting stacks and orbs.
    @Override protected void dropAllDeathLoot(ServerLevel level,DamageSource source) {
        collectingLoot=true;
        try {
            super.dropAllDeathLoot(level,source);
        } finally {
            collectingLoot=false;
        }
    }

    @Override public ItemEntity spawnAtLocation(ServerLevel level,ItemStack stack,Vec3 offset) {
        if (!collectingLoot) return super.spawnAtLocation(level,stack,offset);
        if (!stack.isEmpty() && !stack.isBroken()) pendingLoot.add(stack.copy());
        return null;
    }

    @Override protected void dropExperience(ServerLevel level,Entity killer) {
        // Vanilla's player credit can expire before the 110-tick burst.
        if (!wasExperienceConsumed() && (isAlwaysExperienceDropper() ||
                lastHurtByPlayerMemoryTime>0 && shouldDropExperience() && level.getGameRules().get(GameRules.MOB_DROPS)))
            pendingXp=getExperienceReward(level,killer);
    }

    private void releaseRewards(ServerLevel level) {
        for (var stack : pendingLoot) spawnAtLocation(level,stack,QueenEffects.BURST_HEIGHT);
        pendingLoot.clear();
        if (pendingXp>0) ExperienceOrb.award(level,position().add(0,QueenEffects.BURST_HEIGHT,0),pendingXp);
        pendingXp=0;
    }

    @Override protected void tickDeath() {
        setDeltaMovement(Vec3.ZERO);
        QueenEffects.death(this,++deathTime);
        if (deathTime==QueenEffects.BURST && level() instanceof ServerLevel server) releaseRewards(server);
        // Keep vanilla's final removal event after the particles disperse.
        if (deathTime>=QueenEffects.END && !isRemoved()) super.tickDeath();
    }

    @Override public void die(DamageSource source) {
        if (dead) return;
        super.die(source);
        if (dead && level() instanceof ServerLevel server) {
            bar.setProgress(0);
            bar.removeAllPlayers();
            bar.setVisible(false);
            setDeltaMovement(Vec3.ZERO);
            if (catacomb!=null) CatacombSpawns.defeated(server,catacomb);
            // Scatter from the old grip points before the carcass disappears.
            for (var rider : getPassengers()) if (rider instanceof SoulLarva larva) larva.launch();
        }
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hit=super.hurtServer(level,source,damage);
        if (hit && isAlive() && !isNoAi()) {
            // Even a shooter outside soul reach can drive her back.
            attacker=source.getEntity();
            lastHit=attacker!=null ? attacker.position() : source.getSourcePosition();
            hitMemory=lastHit==null ? 0 : 50;
            if (attacker instanceof LivingEntity living && valid(living) && living!=intruder) {
                intruder=living;
                reach=0;
            }
            warn(level,true);
        }
        return hit;
    }

    private void flyVault(ServerLevel level) {
        phase=(phase+.024)%(Math.PI*10);
        // The old low chamber has a fruit hanging directly above the nest.
        double radius=lowVault ? 1.5 : 3.25;
        double rise=lowVault ? -.28 : 3.1*(1-Math.cos(phase*1.2));
        Vec3 focus=intruder==null ? null : intruder.position();
        if (hitMemory>0) {
            if (attacker!=null && attacker.isAlive() && attacker.level()==level() && hasLineOfSight(attacker))
                lastHit=attacker.position();
            focus=lastHit;
            if (--hitMemory==0) attacker=null;
        }
        boolean travelling=retreat!=null && retreat.travelling();
        Vec3 escape=retreat==null || hatching.active() ? null : retreat.tick(level,this,nest,focus,danger==DISTRESS_TICKS-1);
        // A long crossing can use up the entire original distress timer.
        // Give her one chance to tend the new room before the brood settles.
        if (travelling && escape==null) danger=Math.max(danger,110);
        Vec3 home=home();
        Vec3 perch=hatching.tick(level,this,home,escape==null && reach==0);
        laying.tick(level,this,home,!threatened() && escape==null && perch==null && reach==0);
        if (laying.bracing() && !threatened() && escape==null && perch==null) {
            setDeltaMovement(getDeltaMovement().scale(.73));
            return;
        }
        Vec3 goal;
        if (perch!=null) {
            goal=perch;
            focus=hatching.focus();
        } else if (escape!=null) {
            goal=escape;
        } else if (focus==null) {
            if (retreat!=null) {
                radius=4.45;
                rise=retreat.sunken() ? 1.65-6.1*Math.cos(phase*1.2) : 4.6*(1-Math.cos(phase*1.2));
            }
            goal=home.add(-radius*Math.sin(phase),rise,radius*.9*Math.cos(phase));
        } else {
            Vec3 away=position().subtract(focus).horizontal();
            if (away.lengthSqr()<.01) away=new Vec3(0,0,-1).yRot(-getYRot()*Mth.DEG_TO_RAD);
            // Back up within the nest, then sidestep along the perimeter.
            away=away.normalize().yRot((float)(.48*Math.sin(phase*1.6)));
            if (!lowVault) rise=focus.y<position().y+1 ? 4.2+rise*.35 : .4+rise*.33;
            goal=home.add(away.scale(radius+.25)).add(0,rise,0);
        }

        var path=steering.waypoint(this,goal).subtract(position());
        double speed=escape!=null ? .31 : perch!=null ? .26 : focus==null ? .14 : .19;
        if (reach>0 && hitMemory==0) speed=.035;
        var wish=path.scale(Math.min(.21,speed/Math.max(.001,path.length())));
        var motion=getDeltaMovement().lerp(wish,focus==null ? .19 : .28);
        // Keep the component along a wall. Dropping both horizontal axes
        // on a glancing hit used to leave only the vertical part of an orbit.
        if (!clear(level,motion)) {
            var x=new Vec3(motion.x,0,0);
            var z=new Vec3(0,0,motion.z);
            var y=new Vec3(0,motion.y,0);
            if (clear(level,motion.horizontal())) motion=motion.horizontal();
            else {
                var slide=motion.x!=0 && clear(level,x) ? x : clear(level,z) ? z : Vec3.ZERO;
                motion=clear(level,slide.add(y)) ? slide.add(y) : slide;
            }
        }
        setDeltaMovement(motion);
        var facing=focus==null ? motion : focus.subtract(position());
        if (facing.horizontalDistanceSqr()>.0001) {
            float yaw=Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-facing.x,facing.z)),focus==null ? 3 : 6);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
    }

    private boolean clear(ServerLevel level,Vec3 move) {
        return RipperSteering.clear(level,this,getBoundingBox().expandTowards(move.scale(3)));
    }

    private void mountClutch(ServerLevel level) {
        if (hatched>=CLUTCH) return;
        int first=Math.max(hatched,getPassengers().size());
        hatched=CLUTCH;
        for (int i=first;i<CLUTCH;i++) SoulLarva.spawn(level,position(),getUUID(),this);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (nest==null) nest=position();
        mountClutch(level);
        if (danger>0) danger--;
        if (callDelay>0) callDelay--;
        if (recovery>0) recovery--;
        if (!valid(intruder)) { intruder=null; reach=0; }
        if (tickCount%5==0 && (intruder==null || hitMemory==0)) {
            var nearest=level.getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(9),
                    p->distanceToSqr(p)<=100 && valid(p)).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (nearest!=null && nearest!=intruder) { intruder=nearest; reach=0; }
        }
        if (intruder!=null) warn(level,false);
        flyVault(level);
        // A long telegraph and a short reach. Never lunge, chase or follow
        // an extraction with a melee hit against the unprotected spirit.
        if (intruder==null || SoulWastes.ghost(intruder) || recovery>0 ||
                !getBoundingBox().inflate(1.65,1.2,1.65).intersects(intruder.getBoundingBox())) {
            reach=0;
            pose(threatened() ? DETECTED : IDLE);
            return;
        }
        pose(WINDUP);
        if (++reach>=REACH_TICKS) {
            if (intruder instanceof ServerPlayer p) {
                if (Spirits.tearOut(p)) Phasing.launch(p,p.position().subtract(position()));
            } else consumeSoul(intruder);
            sounds.strike(level,this);
            reach=0;
            recovery=90;
        }
    }
}
