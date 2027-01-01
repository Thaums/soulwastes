package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Plant the hands, pull vertically against the face, then drag the hips over
 * the lip. The box stays outside solid blocks throughout the stroke. */
public final class GhoulClimb {
    static final int PLANT=8, LIFT=16, END=24;
    private static final double REACH=.73;
    private final Vec3 start, forward;
    private final double rise;
    private int tick;

    private GhoulClimb(Vec3 start,Vec3 forward,double rise) {
        this.start=start;
        this.forward=forward;
        this.rise=rise;
    }

    static GhoulClimb find(LivingEntity e,Vec3 motion) {
        if (!e.onGround() || e.isPassenger() || e.isInLiquid() || motion.horizontalDistanceSqr()<1e-6) return null;
        var dir=motion.horizontal().normalize();
        var box=e.getBoundingBox().deflate(.001);
        // Start reaching while the long arms still clear the wall.
        var probe=box.expandTowards(dir.scale(REACH));
        var level=e.level();
        double rise=0;
        for (var shape:level.getBlockCollisions(e,probe))
            rise=Math.max(rise,shape.max(Direction.Axis.Y)-e.getY());
        // Soul sand's collision surface sits 1/8 block below its top.
        if (rise<=e.maxUpStep() || rise>1.1251) return null;
        var top=box.move(0,rise,0);
        if (!level.noCollision(e,box.expandTowards(0,rise,0))
                || !level.noCollision(e,top.expandTowards(dir.scale(REACH+.08)))) return null;
        return new GhoulClimb(e.position(),dir,rise);
    }

    int tick() { return tick; }

    boolean pull(LivingEntity e) {
        // A shove, a teleport or a mined ledge interrupts the climb.
        if (e.position().subtract(start).horizontalDistanceSqr()>2 || Math.abs(e.getY()-start.y)>1.2
                || e.isPassenger() || !e.isAlive()) return false;
        var base=e.getBoundingBox().move(start.subtract(e.position())).deflate(.002);
        var lip=base.move(0,rise-.06,0).expandTowards(forward.scale(REACH+.01));
        if (e.level().noBlockCollision(e,lip)) return false;
        tick++;
        if (e instanceof SpoulGhoul ghoul) WastesMobs.face(ghoul,forward);
        float f=Math.clamp((tick-PLANT)/(float)(LIFT-PLANT),0,1);
        double dy=start.y+rise*f*f*(3-2*f)-e.getY();
        var advance=tick<=PLANT ? forward.scale(.075) : tick>LIFT ? forward.scale(.095) : Vec3.ZERO;
        e.move(MoverType.SELF,advance.add(0,dy,0));
        e.setDeltaMovement(Vec3.ZERO);
        e.resetFallDistance();
        return tick<END && Math.abs(e.getY()-start.y-rise*f*f*(3-2*f))<.01;
    }

    // Locally controlled bodies use the player's travel loop. Keep the same
    // collision checks as a wild ghoul, without changing ordinary players.
    private static final AttachmentType<GhoulClimb> PULL=AttachmentRegistry.create(SoulWastes.id("ghoul_pull"));

    public static boolean possessed(LivingEntity e) {
        return e instanceof Player && e.getAttached(SoulWastes.HOST)==WastesMobs.GHOUL;
    }

    public static boolean travel(LivingEntity e,Vec3 input) {
        if (!(e instanceof Player) || !e.level().isClientSide() || !e.isLocalInstanceAuthoritative()) return false;
        var climb=e.getAttached(PULL);
        if (!possessed(e)) {
            if (climb!=null) e.removeAttached(PULL);
            return false;
        }
        if (climb==null) {
            climb=find(e,input.yRot(-e.getYRot()*Mth.DEG_TO_RAD));
            if (climb==null) return false;
            e.setAttached(PULL,climb);
        }
        if (!climb.pull(e)) e.removeAttached(PULL);
        return true;
    }

    static int pilotFrame(Player p) {
        var climb=p.getAttached(PULL);
        return climb==null ? 0 : climb.tick;
    }
}
