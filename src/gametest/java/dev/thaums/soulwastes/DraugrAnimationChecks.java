package dev.thaums.soulwastes;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;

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
    }
}
