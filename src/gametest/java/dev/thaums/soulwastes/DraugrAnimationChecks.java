package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.joml.Vector3f;

import java.util.List;

/** Compare the moving joints against the game's own model using the same input state. */
final class DraugrAnimationChecks {
    static void check() {
        var mesh=HumanoidModel.createMesh(CubeDeformation.NONE,0);
        var vanilla=new HumanoidModel<DraugrRenderer.State>(LayerDefinition.create(mesh,64,32).bakeRoot());
        var model=new DraugrModel();
        String[] joints={"head","body","left_arm","right_arm","left_leg","right_leg"};
        for (var arm : HumanoidArm.values()) for (var pose : ArmPose.values()) {
            var s=new DraugrRenderer.State();
            s.mainArm=arm;
            s.posture=Draugr.INTERRED;
            model.setupAnim(s);
            s.posture=Draugr.ACTIVE;
            s.xRot=19;
            s.yRot=-28;
            s.walkAnimationSpeed=.76f;
            s.rightArmPose=arm==HumanoidArm.RIGHT ? pose : ArmPose.EMPTY;
            s.leftArmPose=arm==HumanoidArm.LEFT ? pose : ArmPose.EMPTY;
            s.isUsingItem=pose!=ArmPose.EMPTY && pose!=ArmPose.ITEM && pose!=ArmPose.CROSSBOW_HOLD;
            s.maxCrossbowChargeDuration=25;
            for (int frame=0;frame<32;frame++) {
                s.ageInTicks=s.walkAnimationPos=s.ticksUsingItem=frame+.5f;
                s.isPassenger=frame>=16 && frame<20;
                s.isCrouching=frame>=20 && frame<24;
                s.swimAmount=frame>=24 ? 1 : 0;
                if (pose==ArmPose.ITEM) {
                    var hand=frame<8 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                    s.currentSwing=new LivingEntity.SwingDescription(hand,SwingAnimation.DEFAULT,6);
                    s.swingAnimation=(frame%8)/8f;
                }
                vanilla.setupAnim(s);
                model.setupAnim(s);
                for (String name:joints) {
                    var a=vanilla.root().getChild(name);
                    var b=model.root().getChild(name);
                    if (a.xRot!=b.xRot || a.yRot!=b.yRot || a.zRot!=b.zRot)
                        throw new AssertionError("Unexpected "+name+" rotation for "+arm+" "+pose+" at "+frame);
                }
                if (model.root().xScale!=1 || model.root().xRot!=0 || model.root().y!=0)
                    throw new AssertionError("Burial transform leaked into active pose");
            }
        }
        for (var side:HumanoidArm.values()) for (var hand:InteractionHand.values()) {
            checkGrip(model,side,hand,ArmPose.BOW_AND_ARROW,20,5.09f,8.12f);
            checkGrip(model,side,hand,ArmPose.CROSSBOW_CHARGE,25,5.53f,1.90f);
            checkGrip(model,side,hand,ArmPose.CROSSBOW_CHARGE,10,5.53f,1.90f);
            checkGrip(model,side,hand,ArmPose.CROSSBOW_HOLD,0,7.76f,7.76f);
        }
    }

    // Measure the ends of the rendered bones independently of the held item socket.
    private static Vector3f handCenter(DraugrModel model,HumanoidArm side) {
        var stack=new PoseStack();
        model.translateToShoulder(side,stack);
        model.getArm(side).getChild("limb").getChild("forearm").translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(0,9/16f,0));
    }

    private static void checkGrip(DraugrModel model,HumanoidArm side,InteractionHand hand,
                                  ArmPose pose,int duration,float start,float end) {
        var s=new DraugrRenderer.State();
        s.posture=Draugr.ACTIVE;
        s.mainArm=hand==InteractionHand.MAIN_HAND ? side : side.getOpposite();
        s.useItemHand=hand;
        s.isUsingItem=pose!=ArmPose.CROSSBOW_HOLD;
        if (side==HumanoidArm.RIGHT) s.rightArmPose=pose;
        else s.leftArmPose=pose;
        s.maxCrossbowChargeDuration=duration;
        for (int t=0;t<=duration;t++) {
            s.ticksUsingItem=t;
            Vector3f grip=null,assist=null;
            for (int angle : new int[]{0,30,-30,65,-65}) {
                s.xRot=angle;
                s.yRot=-angle;
                s.ageInTicks=t+70+angle;
                s.isCrouching=angle<0;
                model.setupAnim(s);
                var item=new PoseStack();
                model.translateToHand(s,side,item);
                var inverse=item.last().pose().invert();
                var a=inverse.transformPosition(handCenter(model,side)).mul(16);
                var b=inverse.transformPosition(handCenter(model,side.getOpposite())).mul(16);
                float distance=a.distance(b);
                if (!Float.isFinite(distance) || (t==0 && Math.abs(distance-start)>.05f)
                        || (t==duration && Math.abs(distance-end)>.05f))
                    throw new AssertionError("Incorrect "+pose+" hand spacing "+distance+" on "+side);
                if (grip==null) {
                    grip=a;
                    assist=b;
                } else if (grip.distance(a)>.05f || assist.distance(b)>.05f)
                    throw new AssertionError("Hand slipped relative to "+pose+" on "+side+" at "+t+" / "+angle);
            }
        }
        s.isUsingItem=false;
        s.rightArmPose=s.leftArmPose=ArmPose.ITEM;
        model.setupAnim(s);
        for (var arm:HumanoidArm.values()) {
            var upper=model.getArm(arm).getChild("limb");
            var lower=upper.getChild("forearm");
            var socket=lower.getChild("hand");
            for (var part:List.of(upper,lower,socket))
                if (part.xRot!=0 || part.yRot!=0 || part.zRot!=0)
                    throw new AssertionError("Bend persisted after "+pose);
            if (socket.x!=0 || socket.y!=9 || socket.z!=0)
                throw new AssertionError("Item offset persisted after "+pose);
        }
    }
}
