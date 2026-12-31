package dev.thaums.soulwastes;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One spine for the rendered Queen and the actual passengers on both sides.
 * Model pixels, Y down, Z aft. Each pivot is relative to the previous joint. */
record QueenPose(float lift, float shift, Bend shoulders, Bend collar, Bend head, Bend waist, Bend shell,
                 QueenLaying.Motion laying) {
    static final float TIP_Y=36, TIP_Z=4, TIP_PITCH=-Mth.PI/6;
    static final float Y=-29, Z=4;
    static final float WAIST_Y=5, WAIST_Z=-2;
    static final float HIP_Y=12.601394f, HIP_Z=.395163f;
    static final float HUMP_Y=-.90672f, HUMP_Z=.509612f, HUMP_PITCH=.904799f;
    static final float REST=-.499875f;

    record Bend(float pitch,float yaw,float roll) {
        Quaternionf apply(Quaternionf q) { return q.rotateZYX(roll,yaw,pitch); }
    }

    static QueenPose sample(FlightMotion flight,float delta,QueenLaying.Motion laying) {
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
        float rear=laying.rear(), heave=laying.heave();
        float load=rear+heave;
        if (load>0) {
            // Counterbalance the belly with the chest. Pitch is relative to
            // the parent, so steer the abdomen toward an absolute angle.
            shoulders=new Bend(chest*(1-load)-.46f*rear-.19f*heave,turn,shoulders.roll()*(1-load));
            head=new Bend(head.pitch()+.23f*rear-.1f*heave,head.yaw(),head.roll());
            waist=new Bend(waist.pitch()*(1-load)+.46f*rear-.2f*heave,
                    waist.yaw()*(1-load),waist.roll()*(1-load));
            shell=new Bend(shell.pitch()*(1-load)+.41f*rear-1.13f*heave,
                    shell.yaw()*(1-load),shell.roll()*(1-load));
        }
        return new QueenPose(.72f*breath+2.1f*swim-2*rear,-6.5f*Math.max(0,drive),
                shoulders,collar,head,waist,shell,laying);
    }

    float tipPitch() { return TIP_PITCH+.19f*laying.rear()-.20f*laying.heave(); }
    float tipWidth() { return 1+.19f*laying.squeeze(); }

    private void toShell(Vector3f origin,Quaternionf rotation) {
        origin.add(rotation.transform(new Vector3f(0,WAIST_Y,WAIST_Z)));
        waist.apply(rotation);
        origin.add(rotation.transform(new Vector3f(0,HIP_Y,HIP_Z)));
        shell.apply(rotation);
    }

    Vec3 eggOffset(float heading) {
        var rotation=shoulders.apply(new Quaternionf());
        var point=new Vector3f(0,Y+lift,Z+shift);
        toShell(point,rotation);
        point.add(rotation.transform(new Vector3f(0,TIP_Y,TIP_Z)));
        // The outlet is centred on the end face, four pixels forward of
        // the hinge. The egg starts just clear of that face.
        point.add(rotation.rotateX(tipPitch()).transform(new Vector3f(0,7,-4*tipWidth())));
        return new Vec3(point.x/16,(24-point.y)/16,-point.z/16).yRot(-heading*Mth.DEG_TO_RAD);
    }

    record Grip(Vec3 offset, Quaternionf rotation, float stride) {}

    Grip grip(BroodPatch patch,float heading,long time,float delta) {
        // Use the world clock so tracking a Queen mid-crawl does not restart
        // the animation. Ease to a pause, reach forward and draw the tail up.
        float t=Mth.TWO_PI*((Math.floorMod(time,patch.period())+patch.phase()+delta-1)/patch.period());
        float step=Mth.sin(t);
        float reach=step*(1.5f-.5f*step*step);
        float stride=Mth.sin(4*t)*Mth.cos(t);
        float along=(patch.thorax() ? .85f : 1.55f)*reach+.22f*stride;
        float angle=patch.angle()+.18f*Mth.cos(t)+.09f*Mth.sin(3*t);
        float u=patch.u()-along*Mth.sin(patch.angle());
        float v=patch.v()-along*Mth.cos(patch.angle());

        // Build one rigid frame for both the rider's position and its claws.
        // The thorax skips the waist and abdomen joints entirely.
        boolean side=Math.abs(patch.face())==1;
        // Thorax riders grip the mantle, one pixel outside the carapace.
        float depth=patch.thorax() ? (side ? 9.5f : 7) : (side ? 12 : 10.5f);
        var facing=new Quaternionf().rotationY(patch.face()*Mth.HALF_PI);
        var point=facing.transform(new Vector3f(u,v,depth+2.75f));
        var rotation=shoulders.apply(new Quaternionf());
        var origin=new Vector3f(0,Y+lift,Z+shift);
        if (patch.thorax()) {
            origin.add(rotation.transform(new Vector3f(0,HUMP_Y,HUMP_Z)));
            rotation.rotateX(HUMP_PITCH);
        } else {
            toShell(origin,rotation);
            point.add(0,15,4);
        }
        rotation.transform(point).add(origin);
        rotation.mul(facing).rotateX(-Mth.HALF_PI).rotateY(angle);
        // LarvaModel pivots three pixels above its feet.
        var offset=new Vec3(point.x/16,(21-point.y)/16,-point.z/16).yRot(-heading*Mth.DEG_TO_RAD);
        return new Grip(offset,rotation,stride);
    }
}
