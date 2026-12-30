package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/** A stationary mother. The six occupants of her abdomen are live passengers,
 * saved once by vanilla, never replenished by a chunk reload. */
final class RipperQueen extends Ripper {
    static final int CLUTCH=6, REACH_TICKS=32;
    private BlockPos catacomb;
    private Vec3 perch;
    private boolean hatched;
    private int danger, callDelay, reach, recovery;
    private LivingEntity intruder;

    RipperQueen(EntityType<? extends RipperQueen> type, Level level) {
        super(type,level);
        setPersistenceRequired();
    }

    void bind(BlockPos origin) { catacomb=origin.immutable(); }

    @Override boolean listening() { return false; }
    @Override void hear(BlockPos source,RipperAlarm.Kind kind,RipperAlarm.Group group) {}
    @Override void closeBell() {}
    @Override boolean vulnerable() { return false; }
    @Override public boolean isPushable() { return false; }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (catacomb!=null) out.store("Catacomb",BlockPos.CODEC,catacomb);
        out.putBoolean("Hatched",hatched);
        out.putInt("Distress",danger);
        out.putInt("CallDelay",callDelay);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        catacomb=in.read("Catacomb",BlockPos.CODEC).orElse(null);
        hatched=in.getBooleanOr("Hatched",false);
        danger=in.getIntOr("Distress",0);
        callDelay=in.getIntOr("CallDelay",0);
    }

    @Override protected boolean canAddPassenger(Entity entity) {
        return entity instanceof SoulLarva && getPassengers().size()<CLUTCH;
    }

    @Override protected void positionRider(Entity rider, Entity.MoveFunction move) {
        int i=getPassengers().indexOf(rider);
        if (i<0 || !(rider instanceof SoulLarva)) { super.positionRider(rider,move); return; }
        // Flank, crown and tail pairs. Keep these in the abdomen's local frame.
        int pair=i/2, side=i%2==0 ? 1 : -1;
        double x=side*(pair==1 ? .48 : pair==0 ? 1.02 : .92);
        double y=pair==1 ? 2.34 : pair==0 ? 1.83 : 1.50;
        var offset=new Vec3(x,y,-.32-pair*.65).yRot((float)-Math.toRadians(getYRot()));
        move.accept(rider,getX()+offset.x,getY()+offset.y,getZ()+offset.z);
        rider.setYRot(getYRot()+side*(pair==1 ? 15 : 17));
        rider.setYBodyRot(rider.getYRot());
        rider.setYHeadRot(rider.getYRot());
    }

    boolean threatened() { return danger>0 && isAlive(); }
    LivingEntity intruder() {
        return valid(intruder) && !SoulWastes.ghost(intruder) ? intruder : null;
    }

    private boolean valid(LivingEntity e) {
        return e!=null && e.isAlive() && e.level()==level() && distanceToSqr(e)<=16*16
                && !(e instanceof Ripper || e instanceof SoulLarva || e instanceof LostSoul)
                && hasSoul(e) && hasLineOfSight(e);
    }

    private void warn(ServerLevel level) {
        if (!getPassengers().isEmpty()) {
            for (var rider : List.copyOf(getPassengers()))
                if (rider instanceof SoulLarva larva) larva.launch();
        }
        danger=160;
        if (callDelay>0) return;
        callDelay=300;
        playSound(Regalia.SCREECH,2.2f,1);
        var group=new RipperAlarm.Group();
        var bounds=catacomb==null ? getBoundingBox().inflate(48,24,48)
                : AABB.encapsulatingFullBlocks(catacomb.offset(-48,-5,-48),
                        catacomb.offset(48+QueenChamber.EXTENSION,24,48));
        for (var r : level.getEntitiesOfClass(Ripper.class,bounds))
            if (r!=this) r.hear(blockPosition(),RipperAlarm.Kind.BROOD,group);
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hit=super.hurtServer(level,source,damage);
        if (hit && !isNoAi()) {
            if (source.getEntity() instanceof LivingEntity attacker && valid(attacker)) intruder=attacker;
            warn(level);
        }
        return hit;
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (perch==null) perch=position();
        if (!hatched) {
            hatched=true;
            for (int i=getPassengers().size();i<CLUTCH;i++)
                SoulLarva.spawn(level,position(),getUUID(),danger>0 ? null : this);
        }
        setDeltaMovement(perch.subtract(position()).scale(.08));
        if (danger>0) danger--;
        if (callDelay>0) callDelay--;
        if (recovery>0) recovery--;
        if (!valid(intruder)) { intruder=null; reach=0; }
        if (tickCount%5==0) {
            var nearest=level.getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(9),
                    p->distanceToSqr(p)<=100 && valid(p)).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (nearest!=null && nearest!=intruder) { intruder=nearest; reach=0; }
        }
        if (intruder!=null) {
            warn(level);
            var delta=intruder.position().subtract(position());
            float yaw=net.minecraft.util.Mth.approachDegrees(getYRot(),
                    (float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),4);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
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
