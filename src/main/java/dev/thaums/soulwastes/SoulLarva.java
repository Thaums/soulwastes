package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
    private UUID mother;
    private int cooldown;
    private LivingEntity target;

    SoulLarva(EntityType<? extends SoulLarva> type,Level level) {
        super(type,level);
        setNoGravity(true);
        setPersistenceRequired();
    }

    static void spawn(ServerLevel level,Vec3 at,UUID mother,RipperQueen mount) {
        var larva=WastesMobs.LARVA.create(level,EntitySpawnReason.TRIGGERED);
        if (larva==null) return;
        larva.mother=mother;
        larva.snapTo(at,0,0);
        larva.cooldown=mount==null ? 60 : 0;
        if (level.addFreshEntity(larva) && mount!=null) larva.cling(mount);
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
        setDeltaMovement(away.scale(.22));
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
        return !(e instanceof Ripper || e instanceof SoulLarva) && HostControl.available(e)
                && !Spirits.occupied(e) && !ghost(e);
    }

    private boolean visible(LivingEntity e) {
        return e!=null && e!=this && e.isAlive() && e.level()==level() && distanceToSqr(e)<=144 && hasLineOfSight(e);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (isPassenger()) return;
        if (cooldown>0) cooldown--;
        var queen=mother!=null && level.getEntity(mother) instanceof RipperQueen q && q.isAlive() ? q : null;
        boolean defend=queen!=null && queen.threatened();
        if (!visible(target) || !(exposed(target) || defend && vessel(target))) target=null;
        if (tickCount%5==0) {
            var nearby=level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(12),
                    e->(exposed(e) || defend && cooldown==0 && vessel(e)) && visible(e));
            target=nearby.stream().min(Comparator.comparingDouble(e->distanceToSqr(e)+(exposed(e) ? 0 : 150))).orElse(null);
        }
        if (target!=null) {
            var aim=target.getBoundingBox().getCenter();
            WastesMobs.fly(this,aim,.29);
            if (!getBoundingBox().inflate(.35).intersects(target.getBoundingBox())) return;
            if (exposed(target)) {
                if (tickCount%16==0) {
                    if (form(target)==LOOSE) LooseSouls.consume(target);
                    else target.hurtServer(level,damageSources().mobAttack(this),2);
                }
            } else if (defend && cooldown==0 && vessel(target)) LostSouls.invade(this,target,mother);
            return;
        }
        if (queen!=null && distanceToSqr(queen)>36) {
            var waypoint=queen.broodWaypoint(position());
            if (waypoint!=null) {
                WastesMobs.fly(this,waypoint,.34);
                return;
            }
        }
        if (queen==null || distanceToSqr(queen)>24*24) {
            setDeltaMovement(getDeltaMovement().scale(.75));
            return;
        }
        if (!defend && queen.canAddPassenger(this)) {
            var perch=queen.landingPoint(this);
            WastesMobs.fly(this,perch,.22);
            if (distanceToSqr(perch)<.36 && hasLineOfSight(queen)) cling(queen);
        } else {
            double t=tickCount*.065+getId()*2.4;
            WastesMobs.fly(this,queen.position().add(3*Math.cos(t),1+.8*Math.sin(t*2),3*Math.sin(t)),.20);
        }
    }
}
