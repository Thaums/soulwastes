package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.tags.ItemTags;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.util.Mth;
import net.minecraft.core.Direction;
import java.util.Set;

final class DraugrModel extends EntityModel<WastesRenderer.State> implements ArmedModel<WastesRenderer.State> {
    private final ModelPart base, hips, chest, head, jaw, left, right, leftLeg, rightLeg;

    DraugrModel() {
        super(mesh());
        base=root().getChild("root");
        hips=base.getChild("abdomen");
        chest=hips.getChild("thorax");
        head=chest.getChild("head");
        jaw=head.getChild("jaw");
        left=chest.getChild("left_arm");
        right=chest.getChild("right_arm");
        leftLeg=base.getChild("left_leg");
        rightLeg=base.getChild("right_leg");
    }

    static void extract(LivingEntity entity,WastesRenderer.State state,int posture,float delta) {
        state.pose=posture;
        state.royalDress(entity);
        var headgear=entity.getItemBySlot(EquipmentSlot.HEAD);
        state.helmet=headgear.is(Draugr.HELMET);
        state.crowned=state.crowned && headgear.isEmpty();
        state.cuirass=entity.getItemBySlot(EquipmentSlot.CHEST).is(Draugr.CHEST);
        state.belt=entity.getItemBySlot(EquipmentSlot.LEGS).is(Draugr.LEGS);
        state.boots=entity.getItemBySlot(EquipmentSlot.FEET).is(Draugr.BOOTS);
        var weapon=entity.getMainHandItem();
        boolean loading=entity.getUseItem()==weapon && weapon.getItem() instanceof CrossbowItem;
        state.aim=loading || entity.getUseItem()==weapon && weapon.getItem() instanceof BowItem
                || CrossbowItem.isCharged(weapon);
        int duration=loading ? CrossbowItem.getChargeDuration(weapon,entity) : 20;
        state.draw=CrossbowItem.isCharged(weapon) ? 1 : Math.clamp(entity.getTicksUsingItem(delta)/Math.max(1,duration),0,1);
    }

    @Override public void translateToHand(WastesRenderer.State state,HumanoidArm arm,PoseStack stack) {
        boolean r=arm==HumanoidArm.RIGHT;
        base.translateAndRotate(stack);
        hips.translateAndRotate(stack);
        chest.translateAndRotate(stack);
        (r ? right : left).translateAndRotate(stack);
        stack.translate(0,18/16f,0);
        // Pivot about the actual grip, before compensating for ItemInHandLayer.
        if (restingSword(state,arm)) {
            // Fold the blade across the feet with the cutting edge just touching the floor.
            stack.rotateDegrees(Axis.XP,80);
            stack.rotateDegrees(Axis.YP,r ? -61 : 61);
        } else if (!state.aim) stack.rotateDegrees(Axis.YP,r ? -24 : 24);
        stack.translate((r ? -1 : 1)/16f,-10/16f,2/16f);
    }

    private static boolean restingSword(WastesRenderer.State state,HumanoidArm arm) {
        return state.pose==Draugr.SLUMPED && state.noble && state.mainArm==arm
                && state.getMainHandItemStack().is(ItemTags.SWORDS);
    }

    // Bake an upright rig. Apply the hunch and asymmetric stance after each
    // reset, before posture, locomotion or weapon animations modify the joints.
    private void stance() {
        hips.setRotation(0.05236f, 0f, 0f);
        chest.setRotation(0.139626f, 0f, -0.017453f);
        head.setRotation(-0.15708f, 0f, 0.18326f);
        jaw.setRotation(0.4f, 0f, 0f);
        left.setRotation(-0.715585f, -0.05236f, -0.261799f);
        right.setRotation(-0.523599f, 0.017453f, 0.244346f);
        leftLeg.setRotation(-0.10472f, -0.10472f, -0.116937f);
        rightLeg.setRotation(0.10472f, 0.10472f, 0.116937f);
        head.getChild("crown").setRotation(0f, -0.32f, 0.08f);
        chest.getChild("spine_caps").setRotation(-0.558505f, 0.314159f, 0.506145f);
        chest.getChild("pall").setRotation(0f, 0f, -0.034907f);
        right.getChild("shoulder_spouls").setRotation(0.122173f, 0.349066f, -0.261799f);
        hips.getChild("back_sprout").setRotation(-1.029744f, -0.10472f, -0.279253f);
        hips.getChild("tabard").setRotation(-0.226893f, 0f, 0f);
        chest.getChild("quiver").setRotation(.025f, 0f, -.44f);
    }

    @Override public void setupAnim(WastesRenderer.State s) {
        super.setupAnim(s);
        stance();
        head.getChild("armor").visible=s.helmet;
        head.getChild("diadem").visible=s.crowned && !s.helmet;
        head.getChild("crown").visible=!s.crowned && !s.queenCrown && !s.queenHood;
        chest.getChild("armor").visible=chest.getChild("pall").visible=s.cuirass;
        left.getChild("armor").visible=right.getChild("armor").visible=s.cuirass;
        right.getChild("shoulder_spouls").visible=s.cuirass && !s.noble;
        left.getChild("sleeve").visible=right.getChild("sleeve").visible=s.noble && !s.cuirass && !s.queenMantle;
        chest.getChild("quiver").visible=s.marksman;
        hips.getChild("back_sprout").visible=chest.getChild("spine_caps").visible=!s.noble;
        hips.getChild("regalia").visible=s.noble && !s.belt;
        hips.getChild("armor").visible=hips.getChild("tabard").visible=s.belt;
        leftLeg.getChild("armor").visible=rightLeg.getChild("armor").visible=s.boots;
        if (s.pose==Draugr.INTERRED) {
            base.xRot=-1.5708f;
            base.y=19.85f;
            base.z=-19.5f;
            base.xScale=base.yScale=base.zScale=.73f;
            hips.xRot=chest.xRot=chest.zRot=0;
            head.xRot=head.zRot=0;
            left.zRot=right.zRot=0;
            left.xRot=right.xRot=-.24f;
            leftLeg.zRot=rightLeg.zRot=leftLeg.xRot=rightLeg.xRot=0;
            jaw.xRot=.13f;
        } else if (s.pose==Draugr.SLUMPED) {
            base.y+=11;
            leftLeg.xRot=-1.43f;
            rightLeg.xRot=-1.39f;
            leftLeg.yRot=-.31f;
            rightLeg.yRot=.16f;
            hips.xRot=-.06f;
            chest.xRot=.26f;
            chest.zRot=.09f;
            head.xRot=.62f;
            head.zRot=.36f;
            jaw.xRot=.24f;
            left.xRot=-.98f;
            right.xRot=s.noble ? -1.39f : -1.04f;
            if (restingSword(s,HumanoidArm.RIGHT)) right.xRot=-1.25f;
            if (restingSword(s,HumanoidArm.LEFT)) left.xRot=-1.25f;
            left.zRot=-.09f;
            right.zRot=.03f;
            hips.getChild("tabard").xRot=-1.31f;
        } else {
            float stride=(float)Math.cos(s.walkAnimationPos*.6662f)*s.walkAnimationSpeed;
            leftLeg.xRot-=stride*1.24f;
            rightLeg.xRot+=stride*1.24f;
            chest.yRot+=stride*.15f;
            head.yRot+=s.yRot*.01745f-chest.yRot;
            head.xRot+=s.xRot*.01745f;
            jaw.xRot+=.04f*(float)Math.sin(s.ageInTicks*.14f);
            left.xRot+=.52f*stride;
            if (!s.rightHandItemState.isEmpty()) right.xRot-=.53f;
            if (!s.leftHandItemState.isEmpty()) left.xRot-=.53f;
            right.xRot-=.52f*stride;
            hips.getChild("tabard").xRot-=Math.abs(stride)*.76f;
            if (s.aim) {
                boolean rightHanded=s.mainArm==HumanoidArm.RIGHT;
                var bow=rightHanded ? right : left;
                var string=rightHanded ? left : right;
                float side=rightHanded ? 1 : -1;
                float raise=Math.min(1,s.draw*3);
                bow.xRot=Mth.lerp(raise,bow.xRot,-1.75f+head.xRot);
                string.xRot=Mth.lerp(raise,string.xRot,-1.75f+head.xRot-.22f*s.draw);
                bow.yRot=head.yRot-.2f*side;
                string.yRot=head.yRot+(.28f+.48f*s.draw)*side;
                chest.yRot-=.17f*side*s.draw;
            } else if (s.currentSwing!=null) {
                var arm=s.currentSwing.hand().asArm(s.mainArm)==HumanoidArm.RIGHT ? right : left;
                arm.xRot-=1.75f*(float)Math.sin(Math.sqrt(s.swingAnimation)*Math.PI);
            }
        }
        hips.getChild("regalia").xRot=hips.getChild("tabard").xRot;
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
        var root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0f, 24f, 0f));
        var abdomen = root.addOrReplaceChild("abdomen", CubeListBuilder.create()
                .texOffs(32,24).addBox(-3.5f, -7.4f, -2.5f, 7f, 8f, 5f)
                .texOffs(33,54).addBox(2.98f, -4.22f, -2.13f, 3f, 0f, 4f, shelf),
                PartPose.offset(0f, -13f, 0.45f));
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
        var head = thorax.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4f, -6f, -6f, 8f, 6f, 8f)
                .texOffs(32,0).addBox(-4f, -0.04f, -6f, 8f, 1f, 8f, new CubeDeformation(-0.024f))
                .texOffs(32,10).addBox(-3.5f, -0.077f, -1.5f, 7f, 3f, 2f, new CubeDeformation(-0.065f))
                .texOffs(10,38).addBox(1f, -4.1f, -7.5f, 4f, 0f, 3f, shelf)
                .texOffs(28,38).addBox(-5.25f, -3.45f, -7.25f, 3f, 0f, 2f, shelf),
                PartPose.offset(0f, -9.15f, -2.17f));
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
        var leftArm = thorax.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(0,38).addBox(-1f, -1f, -1f, 2f, 20f, 2f),
                PartPose.offset(5.86f, -5.25f, 0f));
        leftArm.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(22,80).addBox(-2.08f, -2.36f, -3f, 5f, 5f, 6f)
                .texOffs(44,118).addBox(-1.5f, 9.85f, -1.5f, 3f, 6f, 3f),
                PartPose.ZERO);
        var rightArm = thorax.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(0,38).addBox(-1f, -1f, -1f, 2f, 20f, 2f),
                PartPose.offset(-5.86f, -5.25f, 0f));
        rightArm.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(0,80).addBox(-2.92f, -2.36f, -3f, 5f, 5f, 6f)
                .texOffs(33,54).addBox(-5.49f, 0.95f, -2.2f, 3f, 0f, 4f, shelf)
                .texOffs(32,118).addBox(-1.5f, 9.85f, -1.5f, 3f, 6f, 3f),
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
                PartPose.offset(1.95f, -13f, 0.45f));
        leftLeg.addOrReplaceChild("armor", CubeListBuilder.create()
                .texOffs(46,92).addBox(-2f, 5.01f, -2.61f, 4f, 8f, 5f),
                PartPose.ZERO);
        var rightLeg = root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(9,47).addBox(-1.5f, -0.31f, -2f, 3f, 13f, 4f),
                PartPose.offset(-1.95f, -13f, 0.45f));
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
