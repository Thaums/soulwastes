package dev.thaums.soulwastes;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Shared model-space pivots for the animated shell and its living passengers.
 * Model units are pixels, positive Y down and positive Z towards the tail. */
record QueenPose(float lift,float lean,float bank,float hang,float sway) {
    static final float Y=-18, Z=-5, HIP_Y=6, HIP_Z=5;

    static QueenPose sample(FlightMotion flight,float delta) {
        float t=flight.stroke(delta), pitch=flight.pitch(delta), reach=flight.windup(delta);
        float lean=-.24f+.20f*pitch+.05f*Mth.sin(t-.3f)+.27f*reach;
        float tilt=.55f+.11f*flight.speed(delta)+.06f*Mth.sin(t-1.5f)
                +.16f*flight.spine.back.pitch(delta);
        float sway=.56f*flight.spine.back.yaw(delta)+.23f*flight.spine.train.yaw(delta);
        return new QueenPose(.63f*Mth.sin(t),lean,.8f*flight.bank(delta),tilt-lean,sway);
    }

    private Quaternionf thorax() { return new Quaternionf().rotationZYX(bank,0,lean); }
    private Quaternionf shell() { return thorax().rotateY(sway).rotateX(hang); }

    Quaternionf grip(int slot) {
        return shell().rotateX(-1.48f).rotateZ((slot%2==0 ? 1 : -1)*1.46f);
    }

    Vec3 seat(int slot,float heading) {
        int row=slot/2;
        var v=shell().transform(new Vector3f(slot%2==0 ? 15.5f : -15.5f,5+row*11.5f,row==1 ? -5 : 3));
        v.add(thorax().transform(new Vector3f(0,HIP_Y,HIP_Z))).add(0,Y+lift,Z);
        // LarvaModel pivots three pixels above its feet.
        return new Vec3(v.x/16,(21-v.y)/16,-v.z/16).yRot(-heading*Mth.DEG_TO_RAD);
    }
}
