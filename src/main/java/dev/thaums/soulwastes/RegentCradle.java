package dev.thaums.soulwastes;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared lower-arm pose in model pixels. Both forearms have the same pitch,
 * so their midpoint is the same joint chain evaluated on the midline. */
record RegentCradle(float rootY, float roll, float shoulder, float elbow, float wrist) {
    static final double HALF_HEIGHT=.34;
    static final float SHOULDER_X=6.75f, SHOULDER_Y=3.2f, SHOULDER_Z=-2.65f;
    static final float UPPER=9.5f, LOWER=9.15f;
    private static final float SUPPORT=LOWER-3, BACK=4.1f;

    static RegentCradle at(float age) {
        float t=age*.15f;
        float lift=1-Math.clamp(age/10,0,1);
        lift=lift*lift*(3-2*lift);
        float shoulder=-.38f+.055f*(float)Math.sin(t-.55f);
        float forearm=-.98f+.095f*(float)Math.sin(t-1.1f)+.55f*lift;
        float hook=-2.99f+.07f*(float)Math.sin(t-1.6f)+.68f*lift;
        return new RegentCradle(-10+.72f*(float)Math.sin(t),.068f*(float)Math.sin(t*.72f),
                shoulder,forearm-shoulder,hook-forearm);
    }

    Vec3 center(Vec3 origin,float yaw) {
        // Model Y points down and the Regent faces -Z. The captive rests
        // across the padded part of both forearms, just behind the hooks.
        double y=SHOULDER_Y+UPPER*Math.cos(shoulder)+SUPPORT*Math.cos(shoulder+elbow)-BACK;
        double z=SHOULDER_Z+UPPER*Math.sin(shoulder)+SUPPORT*Math.sin(shoulder+elbow);
        var offset=new Vec3(-y*Math.sin(roll)/16,1.501-(rootY+y*Math.cos(roll))/16,-z/16);
        return origin.add(offset.yRot((float)-Math.toRadians(yaw)));
    }

    AABB bounds(Vec3 origin,float yaw) {
        double c=Math.abs(Math.cos(Math.toRadians(yaw))), s=Math.abs(Math.sin(Math.toRadians(yaw)));
        return AABB.ofSize(center(origin,yaw),1.9*c+.94*s,2*HALF_HEIGHT,1.9*s+.94*c);
    }
}
