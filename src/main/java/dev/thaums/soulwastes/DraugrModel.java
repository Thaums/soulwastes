package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Set;

final class DraugrModel extends HumanoidModel<DraugrRenderer.State> {
    private final ModelPart hips, chest, jaw, left, right;

    DraugrModel() {
        super(mesh());
        hips=body.getChild("abdomen");
        chest=hips.getChild("thorax");
        jaw=head.getChild("jaw");
        left=leftArm.getChild("limb");
        right=rightArm.getChild("limb");
    }

    void translateToChest(PoseStack stack) {
        body.translateAndRotate(stack);
        hips.translateAndRotate(stack);
        chest.translateAndRotate(stack);
    }

    void translateToShoulder(HumanoidArm arm,PoseStack stack) {
        getArm(arm).translateAndRotate(stack);
        getArm(arm).getChild("limb").translateAndRotate(stack);
    }

    @Override public void translateToHand(HumanoidRenderState state,HumanoidArm arm,PoseStack stack) {
        super.translateToHand(state,arm,stack);
        var limb=getArm(arm).getChild("limb");
        var forearm=limb.getChild("forearm");
        limb.translateAndRotate(stack);
        forearm.translateAndRotate(stack);
        forearm.getChild("hand").translateAndRotate(stack);
        boolean r=arm==HumanoidArm.RIGHT;
        if (state instanceof DraugrRenderer.State d && restingSword(d,arm)) {
            stack.rotateDegrees(Axis.XP,80);
            stack.rotateDegrees(Axis.YP,r ? -61 : 61);
        }
        stack.translate((r ? -1 : 1)/16f,-10/16f,2/16f);
    }

    private static boolean restingSword(DraugrRenderer.State state,HumanoidArm arm) {
        return state.posture==Draugr.SLUMPED && state.noble && state.mainArm==arm
                && state.getMainHandItemStack().is(ItemTags.SWORDS);
    }

    @Override public void setupAnim(DraugrRenderer.State s) {
        // The six main joints belong to HumanoidModel. Only the two inert
        // postures bypass the animation pass, including its idle arm bob.
        if (s.posture==Draugr.ACTIVE) super.setupAnim(s);
        else resetPose();
        head.getChild("armor").visible=s.helmet;
        head.getChild("diadem").visible=s.crowned && !s.helmet && !s.queenCrown;
        head.getChild("crown").visible=(!s.crowned || s.helmet) && !s.queenCrown && !s.queenHood;
        chest.getChild("armor").visible=chest.getChild("pall").visible=s.cuirass;
        left.getChild("armor").visible=right.getChild("armor").visible=s.cuirass;
        left.getChild("forearm").getChild("bracer").visible=right.getChild("forearm").getChild("bracer").visible=s.cuirass;
        right.getChild("shoulder_spouls").visible=s.cuirass && !s.noble;
        left.getChild("sleeve").visible=right.getChild("sleeve").visible=s.noble && !s.cuirass && !s.queenMantle;
        chest.getChild("quiver").visible=s.marksman;
        hips.getChild("back_sprout").visible=chest.getChild("spine_caps").visible=!s.noble;
        hips.getChild("regalia").visible=s.noble && !s.belt;
        hips.getChild("armor").visible=hips.getChild("tabard").visible=s.belt;
        leftLeg.getChild("armor").visible=rightLeg.getChild("armor").visible=s.boots;
        head.getChild("crown").setRotation(0f, -0.32f, 0.08f);
        chest.getChild("spine_caps").setRotation(-0.558505f, 0.314159f, 0.506145f);
        chest.getChild("pall").setRotation(0f, 0f, -0.034907f);
        right.getChild("shoulder_spouls").setRotation(0.122173f, 0.349066f, -0.261799f);
        hips.getChild("back_sprout").setRotation(-1.029744f, -0.10472f, -0.279253f);
        hips.getChild("tabard").setRotation(-0.226893f, 0f, 0f);
        chest.getChild("quiver").setRotation(.025f, 0f, -.44f);
        if (s.posture==Draugr.ACTIVE) {
            jaw.xRot=.4f+.04f*(float)Math.sin(s.ageInTicks*.14f);
            hips.getChild("tabard").xRot+=Math.min(0,Math.min(leftLeg.xRot,rightLeg.xRot))*.55f;
            DraugrAim.apply(this,s);
        } else rest(s);
        hips.getChild("regalia").xRot=hips.getChild("tabard").xRot;
    }

    // Preserve the burial poses in the original ribcage's coordinate system.
    // The head and arms are now siblings of the body, as on every humanoid.
    private void rest(DraugrRenderer.State s) {
        body.z=leftLeg.z=rightLeg.z=.45f;
        left.x=right.x=0;
        boolean buried=s.posture==Draugr.INTERRED;
        if (buried) {
            root().setPos(0,19.85f,-19.5f);
            root().xRot=-1.5708f;
            root().xScale=root().yScale=root().zScale=.73f;
            body.y-=24;
            leftLeg.y-=24;
            rightLeg.y-=24;
            leftLeg.yRot=-.10472f;
            rightLeg.yRot=.10472f;
            jaw.xRot=.13f;
        } else {
            root().y+=11;
            leftLeg.setRotation(-1.43f,-.31f,-.116937f);
            rightLeg.setRotation(-1.39f,.16f,.116937f);
            hips.xRot=-.06f;
            chest.setRotation(.26f,0,.09f);
            jaw.xRot=.24f;
            hips.getChild("tabard").xRot=-1.31f;
        }
        var ribcage=new Matrix4f().translation(0,body.y+hips.y,body.z).rotateX(hips.xRot)
                .translate(0,chest.y,0).rotateZYX(chest.zRot,chest.yRot,chest.xRot);
        attach(head,ribcage,0,-9.15f,-2.17f,buried ? 0 : .62f,0,buried ? 0 : .36f);
        float lx=restingSword(s,HumanoidArm.LEFT) ? -1.25f : -.98f;
        float rx=restingSword(s,HumanoidArm.RIGHT) ? -1.25f : s.noble ? -1.39f : -1.04f;
        attach(leftArm,ribcage,5.86f,-5.25f,0,buried ? -.24f : lx,-.05236f,buried ? 0 : -.09f);
        attach(rightArm,ribcage,-5.86f,-5.25f,0,buried ? -.24f : rx,.017453f,buried ? 0 : .03f);
    }

    private static void attach(ModelPart part,Matrix4f parent,float x,float y,float z,float pitch,float yaw,float roll) {
        var pos=parent.transformPosition(new Vector3f(x,y,z));
        var angles=parent.getNormalizedRotation(new Quaternionf()).rotateZYX(roll,yaw,pitch)
                .getEulerAnglesZYX(new Vector3f());
        part.setPos(pos.x,pos.y,pos.z);
        part.setRotation(angles.x,angles.y,angles.z);
    }

    private static PartDefinition arm(PartDefinition root,String name,float sign,int bracerU) {
        // Split the existing 20-pixel texture strip at the elbow. Preserve
        // the hand's original end cap and all the straight bind positions.
        var limb=root.addOrReplaceChild(name,CubeListBuilder.create(),PartPose.offset(sign*5,-1,0))
                .addOrReplaceChild("limb",CubeListBuilder.create()
                        .texOffs(0,38).addBox(-1,-1,-1,2,10,2),PartPose.offset(sign*.86f,0,0));
        var forearm=limb.addOrReplaceChild("forearm",CubeListBuilder.create()
                .texOffs(0,48).addBox(-1,0,-1,2,10,2,java.util.EnumSet.complementOf(java.util.EnumSet.of(Direction.DOWN)))
                .texOffs(0,38).addBox(-1,0,-1,2,10,2,Set.of(Direction.DOWN)),PartPose.offset(0,DraugrAim.BONE,0));
        forearm.addOrReplaceChild("bracer",CubeListBuilder.create()
                .texOffs(bracerU,118).addBox(-1.5f,.85f,-1.5f,3,6,3),PartPose.ZERO);
        forearm.addOrReplaceChild("hand",CubeListBuilder.create(),PartPose.offset(0,DraugrAim.BONE,0));
        return limb;
    }

    // Box UVs and pivots in model pixels. Armour is a separate child of
    // each moving bone so the fungal growths follow the correct piece.
    private static ModelPart mesh() {
        // The entity material is two-sided. Submit each cloth and fungal
        // plane once to keep the opposing UVs from fighting at a distance.
        var front=Set.of(Direction.NORTH);
        var back=Set.of(Direction.SOUTH);
        var side=Set.of(Direction.WEST);
        var shelf=Set.of(Direction.DOWN);
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create(),PartPose.offset(0,-3,0));
        var abdomen = body.addOrReplaceChild("abdomen", CubeListBuilder.create()
                .texOffs(32,24).addBox(-3.5f, -7.4f, -2.5f, 7f, 8f, 5f)
                .texOffs(33,54).addBox(2.98f, -4.22f, -2.13f, 3f, 0f, 4f, shelf),
                PartPose.offset(0,14,0));
        abdomen.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(0,92).addBox(-4f, -3.04f, -3f, 8f, 4f, 6f),
                PartPose.ZERO);
        var thorax = abdomen.addOrReplaceChild("thorax", CubeListBuilder.create()
                .texOffs(0,24).addBox(-5f, -7.25f, -3f, 10f, 8f, 6f)
                .texOffs(0,112).addBox(-5f, -7.25f, -3f, 10f, 8f, 6f, new CubeDeformation(0.46f)),
                PartPose.offset(0f, -6.75f, 0f));
        thorax.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(32,64).addBox(-5f, -7.16f, -3f, 10f, 8f, 6f, new CubeDeformation(0.65f)),
                PartPose.ZERO);
        var head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4f, -6f, -6f, 8f, 6f, 8f)
                .texOffs(32,0).addBox(-4f, -0.04f, -6f, 8f, 1f, 8f, new CubeDeformation(-0.024f))
                .texOffs(32,10).addBox(-3.5f, -0.077f, -1.5f, 7f, 3f, 2f, new CubeDeformation(-0.065f))
                .texOffs(10,38).addBox(1f, -4.1f, -7.5f, 4f, 0f, 3f, shelf)
                .texOffs(28,38).addBox(-5.25f, -3.45f, -7.25f, 3f, 0f, 2f, shelf),
                PartPose.offset(0,-4.9f,-2.17f));
        head.addOrReplaceChild("hat",CubeListBuilder.create(),PartPose.ZERO);
        // One shared strip of cutout gold around the brow, open on top.
        head.addOrReplaceChild("diadem",CubeListBuilder.create()
                .texOffs(13,104).addBox(-4.5f,-10f,-6.5f,9f,6f,0f,front)
                .texOffs(22,104).addBox(-4.5f,-10f,2.5f,9f,6f,0f,front)
                .texOffs(22,95).addBox(-4.5f,-10f,-6.5f,0f,6f,9f,side)
                .texOffs(22,95).addBox(4.5f,-10f,-6.5f,0f,6f,9f,side),
                PartPose.ZERO);
        head.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(0,64).addBox(-4f, -6f, -6f, 8f, 6f, 8f, new CubeDeformation(0.46f)),
                PartPose.ZERO);
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0,15).addBox(-3.5f, 1f, -7f, 7f, 1f, 7f)
                .texOffs(30,15).addBox(-3.5f, 0.04f, -7f, 7f, 1f, 7f, new CubeDeformation(-0.024f)),
                PartPose.offset(0f, 0.3f, 1f));
        head.addOrReplaceChild("crown", CubeListBuilder.create()
                .texOffs(12,42).addBox(-2.5f, -5f, 0f, 5f, 5f, 0f, front)
                .texOffs(24,43).addBox(0f, -5f, -2.5f, 0f, 5f, 5f, side),
                PartPose.offset(-1.85f, -5.9f, -2.8f));
        thorax.addOrReplaceChild("spine_caps", CubeListBuilder.create()
                .texOffs(12,42).addBox(-2.5f, -5f, 0f, 5f, 5f, 0f, front)
                .texOffs(24,43).addBox(0f, -5f, -2.5f, 0f, 5f, 5f, side),
                PartPose.offset(3.25f, -6.69f, 1.54f));
        var pall = thorax.addOrReplaceChild("pall", CubeListBuilder.create(),
                PartPose.offset(0f, -6.9f, 3.68f));
        pall.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(32,105).addBox(-4f, 0f, 0f, 8f, 13f, 0f, back),
                PartPose.ZERO);
        var leftArm=arm(root,"left_arm",1,44);
        leftArm.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(22,80).addBox(-2.08f, -2.36f, -3f, 5f, 5f, 6f),
                PartPose.ZERO);
        var rightArm=arm(root,"right_arm",-1,32);
        rightArm.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(0,80).addBox(-2.92f, -2.36f, -3f, 5f, 5f, 6f)
                .texOffs(33,54).addBox(-5.49f, 0.95f, -2.2f, 3f, 0f, 4f, shelf),
                PartPose.ZERO);
        var shoulderSpouls = rightArm.addOrReplaceChild("shoulder_spouls", CubeListBuilder.create(),
                PartPose.offset(-1.23f, -2.11f, 0.33f));
        shoulderSpouls.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(36,43).addBox(-2.5f, -4f, 0f, 5f, 4f, 0f, front)
                .texOffs(48,43).addBox(0f, -4f, -2.5f, 0f, 4f, 5f, side),
                PartPose.ZERO);
        abdomen.addOrReplaceChild("back_sprout", CubeListBuilder.create()
                .texOffs(36,43).addBox(-2.5f, -4f, 0f, 5f, 4f, 0f, front)
                .texOffs(48,43).addBox(0f, -4f, -2.5f, 0f, 4f, 5f, side),
                PartPose.offset(-1.85f, -4.04f, 2.12f));
        var tabard = abdomen.addOrReplaceChild("tabard", CubeListBuilder.create(),
                PartPose.offset(0f, 0.55f, -3.18f));
        tabard.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(0,103).addBox(-3f, 0f, 0f, 6f, 8f, 0f, front),
                PartPose.ZERO);
        var leftLeg = root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(9,47).addBox(-1.5f, -0.31f, -2f, 3f, 13f, 4f),
                PartPose.offset(1.95f,11,0));
        leftLeg.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(46,92).addBox(-2f, 5.01f, -2.61f, 4f, 8f, 5f),
                PartPose.ZERO);
        var rightLeg = root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(9,47).addBox(-1.5f, -0.31f, -2f, 3f, 13f, 4f),
                PartPose.offset(-1.95f,11,0));
        rightLeg.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(28,92).addBox(-2f, 5.01f, -2.61f, 4f, 8f, 5f),
                PartPose.ZERO);
        // The Ward livery follows the host. None of these pieces occupies a gear slot.
        for (var arm : new PartDefinition[]{leftArm,rightArm})
            arm.addOrReplaceChild("sleeve",CubeListBuilder.create()
                    .texOffs(32,40).addBox(-2f,-1.7f,-2f,4f,10f,4f),PartPose.ZERO);
        abdomen.addOrReplaceChild("regalia",CubeListBuilder.create()
                .texOffs(24,52).addBox(-3.5f,0f,0f,7f,11f,0f,front),
                PartPose.offset(0f,-.5f,-3.26f));
        thorax.addOrReplaceChild("quiver",CubeListBuilder.create()
                .texOffs(48,38).addBox(-2f,0f,-2f,4f,11f,4f)
                .texOffs(48,54).addBox(-3f,-6f,0f,6f,6f,0f,front)
                .texOffs(42,54).addBox(0f,-6f,-3f,0f,6f,6f,side),
                PartPose.offset(-2.5f, -8.5f, 5.52f));
        return LayerDefinition.create(mesh,64,128).bakeRoot();
    }
}
