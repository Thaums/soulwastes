package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.UUID;

import static dev.thaums.soulwastes.SoulWastes.*;

/** A juvenile has no physical attack. Only an inhabited body can fight flesh. */
final class SoulLarva extends PathfinderMob {
    FlightMotion flight;
    private UUID mother;
    private int cooldown;
    private LivingEntity target;
    ServerPlayer enemy;
    private Vec3 escape, wander;
    private int pursuit;
    private Vec3 steering=Vec3.ZERO;
    private int steerTicks;
    private int roamUntil, nextRoamScan;

    SoulLarva(EntityType<? extends SoulLarva> type,Level level) {
        super(type,level);
        setNoGravity(true);
        steerTicks=1+random.nextInt(5);
        setPersistenceRequired();
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        if (isPassenger()) flight=null;
        else {
            if (flight==null) flight=new FlightMotion();
            flight.tick(position(),getYRot(),Ripper.IDLE);
        }
    }

    static void spawn(ServerLevel level,Vec3 at,UUID mother,RipperQueen mount) {
        var larva=WastesMobs.LARVA.create(level,EntitySpawnReason.TRIGGERED);
        if (larva==null) return;
        larva.mother=mother;
        larva.snapTo(at,0,0);
        larva.cooldown=mount==null ? 60 : 0;
        if (level.addFreshEntity(larva) && mount!=null) larva.cling(mount);
    }

    static void escape(ServerLevel level,LivingEntity host,UUID mother,LivingEntity threat) {
        var larva=WastesMobs.LARVA.create(level,EntitySpawnReason.TRIGGERED);
        if (larva==null) return;
        larva.mother=mother;
        larva.cooldown=100;
        var away=threat==null ? Vec3.ZERO : host.position().subtract(threat.position()).horizontal().normalize();
        if (away.lengthSqr()<.1) away=new Vec3(1,0,0).yRot(larva.random.nextFloat()*Mth.TWO_PI);
        larva.snapTo(host.getEyePosition(),0,0);
        larva.escape=larva.position().add(away.scale(9)).add(0,1.5,0);
        larva.setDeltaMovement(away.scale(.28).add(0,.12,0));
        level.addFreshEntity(larva);
    }

    static void hatch(ServerLevel level,Vec3 center,Vec3 normal,RipperQueen queen) {
        var larva=WastesMobs.LARVA.create(level,EntitySpawnReason.TRIGGERED);
        if (larva==null) return;
        larva.mother=queen==null ? null : queen.getUUID();
        larva.snapTo(center.add(0,-larva.getBbHeight()/2,0),level.getRandom().nextFloat()*360,0);
        larva.setDeltaMovement(normal.scale(.16));
        level.addFreshEntity(larva);
    }

    private void cling(RipperQueen queen) {
        if (queen.canAddPassenger(this) && startRiding(queen,true,false)) {
            target=null;
            setDeltaMovement(Vec3.ZERO);
            queen.positionRider(this);
        }
    }

    void launch() {
        var from=position();
        var away=from.subtract(getVehicle().position()).horizontal().normalize();
        stopRiding();
        setPos(from);
        setDeltaMovement(away.scale(.22).add(0,random.nextDouble()*.22-.08,0));
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (mother!=null) out.store("Mother",UUIDUtil.CODEC,mother);
        out.putInt("PossessionDelay",cooldown);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        mother=in.read("Mother",UUIDUtil.CODEC).orElse(null);
        cooldown=in.getIntOr("PossessionDelay",0);
    }

    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override protected void checkFallDamage(boolean grounded,BlockState surface,BlockPos pos) { resetFallDistance(); }

    static boolean exposed(LivingEntity e) {
        return e instanceof LostSoul || ghost(e) && (!(e instanceof ServerPlayer p) || WastesMobs.prey(p));
    }

    static boolean vessel(LivingEntity e) {
        return !(e instanceof Ripper || e instanceof SoulLarva) && !ghost(e) && HostControl.vacant(e);
    }

    private boolean visible(LivingEntity e) {
        return e!=null && e!=this && e.isAlive() && e.level()==level() && distanceToSqr(e)<=144 && hasLineOfSight(e);
    }

    // Rotate the velocity itself. A linear blend through a U-turn would
    // simply stop, flip the body 180 degrees, and accelerate backwards.
    static Vec3 bend(Vec3 velocity,Vec3 wish,double limit) {
        double speed=velocity.length(), desired=wish.length();
        if (desired<.001) return velocity.scale(.72);
        if (speed<.012) return velocity.lerp(wish,.3);
        var forward=velocity.scale(1/speed);
        var direction=wish.scale(1/desired);
        double dot=Math.clamp(forward.dot(direction),-1,1);
        if (dot<Math.cos(limit)) {
            var tangent=direction.subtract(forward.scale(dot));
            if (tangent.lengthSqr()<1e-8)
                tangent=forward.cross(Math.abs(forward.y)<.9 ? new Vec3(0,1,0) : new Vec3(1,0,0));
            direction=forward.scale(Math.cos(limit)).add(tangent.normalize().scale(Math.sin(limit)));
        }
        // Bleed speed on tight bends to stay inside the passage.
        desired*=.68+.32*dot;
        return direction.scale(speed+.27*(desired-speed));
    }

    private void swim(Vec3 wish,double turn) {
        var motion=bend(getDeltaMovement(),wish,turn);
        setDeltaMovement(motion);
        if (motion.horizontalDistanceSqr()>.0001) {
            var yaw=Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-motion.x,motion.z)),16);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
    }

    private void approach(Vec3 goal,double speed) {
        var path=goal.subtract(position());
        // Brake on the last body length, particularly for a moving perch.
        var wish=path.scale(Math.min(.43,speed/Math.max(.001,path.length())));
        if (horizontalCollision && mother!=null) wish=wish.add(0,.12,0);
        swim(wish,.25);
    }

    void steer(ServerLevel level,Vec3 goal,double speed) {
        steer(level,goal,speed,false);
    }

    private void steer(ServerLevel level,Vec3 goal,double speed,boolean roaming) {
        // Stagger local flock queries, and retain the last steering influence
        // between samples. Never include passengers in the school.
        if (--steerTicks<=0) {
            steerTicks=5;
            var apart=Vec3.ZERO;
            var alignment=Vec3.ZERO;
            var center=Vec3.ZERO;
            int count=0;
            for (var other : level.getEntitiesOfClass(SoulLarva.class,getBoundingBox().inflate(3),
                    e->e!=this && !e.isPassenger() && e.isAlive())) {
                var gap=position().subtract(other.position());
                double distance=gap.length();
                if (distance<1.35) apart=apart.add(gap.normalize().scale(1.35-distance));
                if (roaming || (getId()&3)==0 || (other.getId()&3)!=(getId()&3) || other.target!=null
                        || !java.util.Objects.equals(mother,other.mother)) continue;
                alignment=alignment.add(other.getDeltaMovement());
                center=center.add(other.position());
                count++;
            }
            steering=apart.scale(.27);
            if (count>0) steering=steering.add(alignment.scale(.38/count))
                    .add(center.scale(1.0/count).subtract(position()).scale(.046));
        }
        var course=goal.subtract(position()).normalize();
        double t=tickCount*.105+(getUUID().hashCode()&255);
        var weave=course.cross(new Vec3(0,1,0)).scale(.31*Math.sin(t));
        // Independent routes can pull in opposite directions after the Queen
        // dies. Deflect around a neighbour without cancelling forward motion.
        var drift=steering;
        if (roaming && drift.lengthSqr()>speed*speed*.25)
            drift=drift.normalize().scale(speed*.5);
        var wish=course.add(weave).add(0,.19*Math.sin(t*.73),0).scale(speed).add(drift);
        if (mother!=null && (horizontalCollision || verticalCollision)) {
            var out=wish.horizontal().normalize().yRot((getId()&1)==0 ? 1.2f : -1.2f);
            wish=out.scale(speed).add(0,verticalCollision ? -Math.copySign(.12,wish.y) : .12,0);
        }
        if (wish.lengthSqr()>.3*.3) wish=wish.normalize().scale(.3);
        swim(wish,.14+.05*((getUUID().hashCode()>>>24)&255)/255.0);
    }

    // The outside galleries run along the block axes. Prefer long clear runs,
    // with a bias for carrying on through a junction over immediately reversing.
    private void exploreHall(ServerLevel level) {
        if (wander==null || tickCount>=nextRoamScan && (tickCount>=roamUntil || distanceToSqr(wander)<1
                || horizontalCollision || verticalCollision)) {
            nextRoamScan=tickCount+8;
            roamUntil=tickCount+65;
            var here=blockPosition();
            int floor=0, ceiling=0;
            while (floor<14 && level.getBlockState(here.below(floor+1)).getCollisionShape(level,here.below(floor+1)).isEmpty()) floor++;
            while (ceiling<5 && level.getBlockState(here.above(ceiling+1)).getCollisionShape(level,here.above(ceiling+1)).isEmpty()) ceiling++;
            double y=here.getY()-floor+Math.min(1.2+random.nextDouble()*1.6,(floor+ceiling+1)*.46);
            y=Math.clamp(y,getY()-4,getY()+2);
            var start=new Vec3(getX(),y,getZ());
            if (!BroodFlight.open(level,this,start)) start=position();
            wander=start;
            double best=0;
            var heading=getDeltaMovement().horizontal().normalize();
            for (var side : Direction.Plane.HORIZONTAL) {
                var axis=Vec3.atLowerCornerOf(side.getUnitVec3i());
                double bias=heading.dot(axis)*2.5+random.nextDouble()*4;
                for (int run=10;run>=2;run-=2) {
                    if (run+bias<=best) break;
                    var to=start.add(axis.scale(run));
                    if (!BroodFlight.open(level,this,to)) continue;
                    wander=to;
                    best=run+bias;
                    break;
                }
            }
            if (best==0) roamUntil=nextRoamScan;
        }
        steer(level,wander,.15+(getId()&3)*.011,true);
    }

    // A missing Queen may just be in an unloaded chunk. Retain her UUID
    // and fly short, unobstructed passes until she can be followed again.
    private void roamWard(ServerLevel level) {
        // Limit clearance scans when many larvae scatter against the same surface.
        if (wander==null || tickCount>=nextRoamScan && (tickCount>=roamUntil || distanceToSqr(wander)<1
                || horizontalCollision || verticalCollision)) {
            nextRoamScan=tickCount+8;
            roamUntil=tickCount+46+random.nextInt(34);
            wander=null;
            var ahead=getDeltaMovement().horizontal();
            boolean moving=ahead.lengthSqr()>.001;
            double heading=Math.atan2(ahead.z,ahead.x);
            for (int i=0;i<8;i++) {
                double angle=moving && i<4 ? heading+(random.nextDouble()-.5)*2.6
                        : random.nextDouble()*Math.PI*2;
                double radius=i<5 ? 4+random.nextDouble()*4 : 2;
                var to=position().add(radius*Math.cos(angle),random.nextDouble()*6-3,radius*Math.sin(angle));
                if (BroodFlight.open(level,this,to)) {
                    wander=to;
                    break;
                }
            }
            if (wander==null) {
                // Work out of a recess even from a dead stop.
                var away=getDeltaMovement().normalize().scale(-2);
                if (away.lengthSqr()<1) away=new Vec3(2,0,0).yRot(random.nextFloat()*Mth.TWO_PI);
                wander=position().add(away);
                roamUntil=nextRoamScan;
            }
        }
        steer(level,wander,.155+(getId()&3)*.015,true);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (isPassenger()) return;
        if (cooldown>0) cooldown--;
        if (escape!=null && cooldown>60) {
            steer(level,escape,.3);
            return;
        }
        var queen=mother!=null && level.getEntity(mother) instanceof RipperQueen q && q.isAlive() ? q : null;
        if (mother==null) {
            if (pursuit>0) pursuit--;
            if (enemy!=null && (!MaggotPilot.enemy(enemy) || enemy.level()!=level || pursuit==0)) enemy=null;
            if (tickCount%5==0) {
                var seen=level.getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(12),
                        p->MaggotPilot.enemy(p) && visible(p)).stream().min(Comparator.comparingDouble(this::distanceToSqr));
                if (seen.isPresent()) {
                    enemy=seen.get();
                    pursuit=80;
                }
            }
        }
        boolean defend=enemy!=null || queen!=null && queen.threatened();
        boolean seek=defend && cooldown==0;
        if (!visible(target) || !(exposed(target) || seek && vessel(target))) target=null;
        if (tickCount%5==0) {
            var nearby=level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(12),
                    e->(exposed(e) || seek && vessel(e)) && visible(e));
            // Hall sentries take the closest usable body first. The Queen's
            // nursery keeps its preference for biting an exposed soul.
            boolean preferSouls=enemy==null;
            target=nearby.stream().min(Comparator.<LivingEntity,Boolean>comparing(e->exposed(e)!=preferSouls)
                    .thenComparingDouble(this::distanceToSqr)).orElse(null);
        }
        if (target!=null) {
            var aim=target.getBoundingBox().getCenter();
            approach(aim,.29);
            if (!getBoundingBox().inflate(.35).intersects(target.getBoundingBox())) return;
            if (exposed(target)) {
                if (tickCount%16==0) {
                    if (form(target)==LOOSE) LooseSouls.consume(target);
                    else target.hurtServer(level,damageSources().mobAttack(this),2);
                }
            } else if (seek) LostSouls.invade(this,target,mother);
            return;
        }
        if (queen!=null && distanceToSqr(queen)>36) {
            var waypoint=queen.broodWaypoint(position());
            if (waypoint!=null) {
                approach(waypoint,.34);
                return;
            }
        }
        if (mother==null) {
            exploreHall(level);
            return;
        }
        if (queen==null || distanceToSqr(queen)>24*24) {
            roamWard(level);
            return;
        }
        if (!defend && queen.canAddPassenger(this)) {
            var perch=queen.landingPoint(this);
            approach(perch,.22);
            if (distanceToSqr(perch)<.36 && hasLineOfSight(queen)) cling(queen);
        } else queen.schools.swim(level,queen,this);
    }
}
