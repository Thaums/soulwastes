package dev.thaums.soulwastes;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One spine for the rendered Queen and the actual passengers on both sides.
 * Model pixels, Y down, Z aft. Each pivot is relative to the previous joint. */
record QueenPose(float lift, float shift, Bend shoulders, Bend collar, Bend head, Bend waist, Bend shell) {
    static final float Y=-29, Z=4;
    static final float WAIST_Y=5, WAIST_Z=-2;
    static final float HIP_Y=12.601394f, HIP_Z=.395163f;
    static final float REST=-.499875f;

    record Bend(float pitch,float yaw,float roll) {
        Quaternionf apply(Quaternionf q) { return q.rotateZYX(roll,yaw,pitch); }
    }

    static QueenPose sample(FlightMotion flight,float delta) {
        var spine=flight.spine;
        float t=flight.stroke(delta), reach=flight.windup(delta);
        float swim=(1-flight.hover(delta))*(1-.65f*reach);
        float drive=flight.drive(delta)*(1-.8f*reach);
        float pitch=flight.pitch(delta), bank=flight.bank(delta);
        // One swimming stroke travels from muzzle to tail. The head leads
        // steering, while the trailing links remember the actual path taken.
        float breath=Mth.sin(t);
        float chest=.32f*drive+.38f*pitch+.16f*reach+.035f*breath+.10f*swim*Mth.sin(t+.6f);
        float turn=.13f*swim*Mth.sin(t+1.2f);
        var shoulders=new Bend(chest,turn,bank+.055f*swim*breath);
        var collar=new Bend(.16f*pitch-.09f*drive+.065f*swim*Mth.sin(t+1.6f),
                .52f*spine.head.yaw(delta)+.09f*swim*Mth.sin(t+2),-.32f*bank);
        var head=new Bend(.24f*pitch+spine.head.pitch(delta)-.24f*drive-.25f*reach
                +.045f*breath+.055f*swim*Mth.sin(t+2.4f),
                .65f*spine.head.yaw(delta)+.08f*flight.hover(delta)*breath-.6f*turn,-.56f*bank);

        // Aim each section relative to its parent so the bends don't add up
        // to a full fold on a steep climb. Let the belly unfold behind her
        // in forward flight and hang under her again when backing away.
        float trail=spine.back.yaw(delta), tail=spine.train.yaw(delta);
        float waistPitch=.48f*drive+.26f*pitch+.43f*spine.back.pitch(delta)
                +.16f*swim*Mth.sin(t-.65f)+.05f*breath;
        var waist=new Bend(Math.clamp(waistPitch-chest,-.42f,.48f),
                .66f*trail+.18f*swim*Mth.sin(t-.45f)-turn,
                -.6f*bank-.34f*trail-.12f*swim*Mth.sin(t-.4f));
        float hang=REST+.81f*Math.max(0,drive)+.14f*Math.min(0,drive)
                +.19f*pitch+.4f*spine.train.pitch(delta)+.17f*spine.fringe.pitch(delta)
                +.05f*breath+.22f*swim*Mth.sin(t-2.05f);
        // Roll moves the end of the long downward-pointing abdomen sideways.
        // Merely yawing this joint would spin the brood around a fixed axis.
        var shell=new Bend(Math.clamp(hang-chest-waist.pitch,-.89f,.32f),
                .62f*tail+.24f*spine.fringe.yaw(delta)+.16f*swim*Mth.sin(t-2.1f),
                -.43f*tail-.17f*spine.fringe.yaw(delta)-.32f*swim*Mth.sin(t-2.5f));
        return new QueenPose(.72f*breath+2.1f*swim,-6.5f*Math.max(0,drive),
                shoulders,collar,head,waist,shell);
    }

    // Fill a left, right and rear seat in turn, alternating between the
    // two rows. Returning survivors spread out even with a depleted brood.
    private static int side(int slot) {
        return switch (slot%3) { case 0 -> 1; case 1 -> -1; default -> 0; };
    }

    Quaternionf grip(int slot) {
        var frame=shell.apply(waist.apply(shoulders.apply(new Quaternionf())));
        // +Y points the claws into the shell, +Z trails down its length.
        return frame.rotateX(-Mth.HALF_PI).rotateZ(side(slot)*Mth.HALF_PI)
                .rotateY(.075f*Mth.sin(slot*2.4f));
    }

    Vec3 seat(int slot,float heading) {
        int side=side(slot), row=slot/3%2, column=slot/6-1;
        // Stagger the heads slightly. The shell spans x ±12 and z -6.5 to 14.5.
        float y=6+row*15.5f+1.05f*Mth.sin(.8f+slot*1.7f);
        var v=side==0 ? new Vector3f(column*8,y,17.25f)
                : new Vector3f(side*14.75f,y,4+column*7.15f);
        var q=shell.apply(new Quaternionf());
        q.transform(v).add(0,HIP_Y,HIP_Z);
        waist.apply(q.identity()).transform(v).add(0,WAIST_Y,WAIST_Z);
        shoulders.apply(q.identity()).transform(v).add(0,Y+lift,Z+shift);
        // LarvaModel pivots three pixels above its feet.
        return new Vec3(v.x/16,(21-v.y)/16,-v.z/16).yRot(-heading*Mth.DEG_TO_RAD);
    }
}
