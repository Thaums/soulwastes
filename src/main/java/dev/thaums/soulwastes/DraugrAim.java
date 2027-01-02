package dev.thaums.soulwastes;

import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Fit the long bones to a single, rigid held item after the humanoid pose pass.
 * All positions here are in model pixels, before the renderer's root transform. */
final class DraugrAim {
    static final float BONE=9;
    private static final float REACH=2*BONE-.04f;

    private static boolean ranged(ArmPose pose) {
        return pose==ArmPose.BOW_AND_ARROW || pose==ArmPose.CROSSBOW_CHARGE || pose==ArmPose.CROSSBOW_HOLD;
    }

    static void apply(DraugrModel model,DraugrRenderer.State state) {
        var side=state.isUsingItem ? state.useItemHand.asArm(state.mainArm) : state.mainArm;
        if (!ranged(state.getArmPose(side))) {
            if (state.isUsingItem || !ranged(state.getArmPose(side.getOpposite()))) return;
            side=side.getOpposite();
        }
        var pose=state.getArmPose(side);
        boolean bow=pose==ArmPose.BOW_AND_ARROW, loading=pose==ArmPose.CROSSBOW_CHARGE;
        float sign=side==HumanoidArm.RIGHT ? 1 : -1;
        var main=model.getArm(side);
        var other=model.getArm(side.getOpposite());

        // Vanilla pitches the arms forward and toes them in towards one another.
        // Use the weapon arm's aim, with the convergence removed for the item.
        float yaw=main.yRot+sign*(bow ? .1f : loading ? .38f : .3f);
        float pitch=main.xRot-(state.isCrouching ? .4f : 0)+(bow ? 0 : loading ? -.27f : -.1f);
        var frame=new Quaternionf().rotationYXZ(yaw,pitch,0);
        var along=frame.transform(new Vector3f(0,1,0));
        float duration=bow ? 20 : Math.max(1,state.maxCrossbowChargeDuration);
        float pull=Math.clamp(state.ticksUsingItem/duration,0,1);
        float advance;
        Vector3f grip,assist;
        if (bow) {
            // The arrow nock moves back through the three bow draw stages.
            advance=15.35f+pull;
            grip=new Vector3f(.75f*sign,0,.65f);
            assist=new Vector3f(.18f*sign,-5.05f-1.15f*pull-1.9f*ease((pull-.65f)/.35f),-.58f);
        } else if (loading) {
            // Slide along the rail towards the latch, above the stock.
            advance=8.1f;
            grip=new Vector3f(-2.5f*sign,0,2.4f);
            assist=new Vector3f(.65f*sign,5.45f-3.8f*ease(pull),-.68f);
        } else {
            // The trigger stays close to the chest. Support the forward stock from below.
            advance=8.25f;
            grip=new Vector3f(-1.6f*sign,0,1.8f);
            assist=new Vector3f(.6f*sign,7.7f,.72f);
        }
        frame.transform(grip).add((main.x+other.x)*.5f,(main.y+other.y)*.5f,(main.z+other.z)*.5f);
        frame.transform(assist).add(grip);

        // At steep aim angles, bring both contacts back together along the line
        // of fire. Clamping the two arms separately would leave one hand in air.
        var start=shoulder(main);
        var opposite=shoulder(other);
        advance=Math.min(advance,Math.min(limit(grip,start,along),limit(assist,opposite,along)));
        grip.fma(advance,along);
        assist.fma(advance,along);
        var wrist=reach(main,start,grip,-sign,1);
        reach(other,opposite,assist,sign,loading || bow ? -.22f : 1.4f);

        // Register the third-person item display transform at the grip. Its
        // orientation follows the aim frame independently of the elbow bend.
        var hand=main.getChild("limb").getChild("forearm").getChild("hand");
        var offset=bow ? new Vector3f(.78f*sign,0,-1.8f) : new Vector3f(3.08f*sign,3.2f,.1f);
        var relative=wrist.conjugate().mul(frame);
        relative.transform(offset);
        hand.offsetPos(offset);
        if (bow) relative.rotateY(sign*.174533f).rotateX(.0872665f);
        else relative.rotateZ(-sign*.261799f);
        rotate(hand,relative);
    }

    private static float ease(float value) {
        float t=Math.clamp(value,0,1);
        return t*t*(3-2*t);
    }

    private static float limit(Vector3f origin,Vector3f shoulder,Vector3f direction) {
        var delta=new Vector3f(origin).sub(shoulder);
        float d=delta.dot(direction);
        return (float)Math.sqrt(Math.max(0,REACH*REACH-delta.lengthSquared()+d*d))-d;
    }

    static Quaternionf rotation(ModelPart part) {
        return new Quaternionf().rotationZYX(part.zRot,part.yRot,part.xRot);
    }

    private static Vector3f shoulder(ModelPart arm) {
        var limb=arm.getChild("limb");
        return rotation(arm).transform(new Vector3f(limb.x,limb.y,limb.z)).add(arm.x,arm.y,arm.z);
    }

    private static void rotate(ModelPart part,Quaternionf q) {
        var angles=q.getEulerAnglesZYX(new Vector3f());
        part.setRotation(angles.x,angles.y,angles.z);
    }

    private static Quaternionf reach(ModelPart arm,Vector3f start,Vector3f target,float out,float drop) {
        // Equal-length bones put the elbow on a circle around the midpoint.
        var span=new Vector3f(target).sub(start);
        var midpoint=new Vector3f(span).mul(.5f);
        float radius=(float)Math.sqrt(Math.max(0,BONE*BONE-midpoint.lengthSquared()));
        var pole=new Vector3f(out,drop,.28f);
        var axis=span.normalize();
        pole.fma(-pole.dot(axis),axis);
        if (pole.lengthSquared()<1e-5f) pole.set(0,0,1).fma(-axis.z,axis);
        var upper=new Vector3f(midpoint).add(pole.normalize(radius));
        var lower=midpoint.mul(2).sub(upper);
        var limb=arm.getChild("limb");
        var inverse=rotation(arm).conjugate();
        inverse.transform(upper);
        inverse.transform(lower);
        var bend=new Quaternionf().rotationTo(0,1,0,upper.x,upper.y,upper.z);
        var forearm=new Quaternionf().rotationTo(0,1,0,lower.x,lower.y,lower.z);
        rotate(limb,bend);
        rotate(limb.getChild("forearm"),bend.conjugate().mul(forearm));
        return inverse.conjugate().mul(forearm);
    }
}
