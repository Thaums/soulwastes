package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

final class SpoulGhoulModel extends EntityModel<WastesRenderer.State> {
    private static final float ARM_LENGTH = 19; // One pixel of the arm sits behind the shoulder pivot.
    private static final float SAND_SURFACE = 2; // Soul sand renders two pixels above its collision box.
    private final ModelPart body, head, jaw, left, right;

    SpoulGhoulModel() {
        super(make());
        body = root.getChild("body");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        left = body.getChild("left");
        right = body.getChild("right");
    }

    private static ModelPart make() {
        var mesh = new MeshDefinition();
        var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0,24).addBox(-4,-2.5f,-2,8,5,7)
                .texOffs(30,24).addBox(-2.5f,0,4,6,4,4)
                .texOffs(51,24).addBox(0,1.7f,7,3,3,3)
                .texOffs(52,31).addBox(-2.2f,1.5f,6.5f,2,3,3)
                .texOffs(44,38).addBox(3.2f,1.7f,4.5f,3,0,2),
                PartPose.offset(0,19.2f,0));
        // The tooth row on each jaw is cut out. Keep the roof and floor of the mouth
        // on the solid parts so the gaps between the teeth stay open from both sides.
        var head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4,-6,-6,8,6,8)
                .texOffs(32,0).addBox(-4,0,-6,8,1,8)
                .texOffs(32,10).addBox(-3.5f,0,-1.5f,7,3,2)
                .texOffs(10,38).addBox(1,-4.1f,-7.5f,4,0,3)
                .texOffs(28,38).addBox(-5.25f,-3.45f,-7.25f,3,0,2),
                PartPose.offset(0,-2.2f,-3.5f));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0,15).addBox(-3.5f,1,-7,7,1,7)
                .texOffs(30,15).addBox(-3.5f,0,-7,7,1,7), PartPose.offset(0,0.3f,1));

        // Crossed sprites grow out of the skull and the remains behind the shoulders.
        growth(head, "crown", -1.85f,-5.9f,-2.8f, -0.32f,0.08f);
        growth(body, "back", 1.35f,-2.35f,2.5f, 0.52f,-0.19f);
        body.addOrReplaceChild("sprout", CubeListBuilder.create()
                .texOffs(36,43).addBox(-2.5f,-4,0,5,4,0)
                .texOffs(48,43).addBox(0,-4,-2.5f,0,4,5),
                PartPose.offsetAndRotation(-1.15f,0.4f,6,-0.62f,0.3f,0.42f));
        for (int side : new int[]{-1,1}) {
            body.addOrReplaceChild(side == 1 ? "left" : "right", CubeListBuilder.create()
                    .texOffs(0,38).addBox(-1,-1,-1,2,ARM_LENGTH+1,2),
                    PartPose.offset(4.8f*side,0,0));
        }
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    private static void growth(PartDefinition parent, String name, float x, float y, float z, float yaw, float tilt) {
        parent.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(12,43).addBox(-2.5f,-5,0,5,5,0)
                .texOffs(24,43).addBox(0,-5,-2.5f,0,5,5),
                PartPose.offsetAndRotation(x,y,z,0,yaw,tilt));
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        if (state.pose == SpoulGhoul.DORMANT) {
            body.y += 3;
            body.zRot = 0.20f;
            head.xRot = 0.52f;
            head.zRot = -0.45f;
            jaw.xRot = 0.09f;
            left.xRot = right.xRot = -1.5f;
            left.yRot = -0.88f;
            right.yRot = 0.48f;
            return;
        }

        float sand = Math.min(1, state.depth / SpoulGhoul.SAND_DEPTH);
        float reach = state.reach * state.reach * (3 - 2 * state.reach);
        float sway = Mth.sin(state.ageInTicks * 0.135f + state.swayPhase);
        float cycle = state.walkAnimationPos * 0.72f;
        float stride = Math.min(1, state.walkAnimationSpeed * 3.7f) * (1 - reach);
        float pull = Mth.sin(cycle);
        float lift = Mth.cos(cycle);
        float bite = state.bite * reach;

        // Drag the stump behind the planted arm, then heave forward as the other arm reaches.
        body.y += state.depth - SAND_SURFACE * sand + 0.16f * sway - 1.5f * reach - 0.45f * stride * lift * lift;
        body.x += 0.72f * stride * pull;
        body.z += 0.6f * stride * Mth.sin(2 * cycle) - 1.4f * reach - 0.65f * bite;
        head.y -= sand;
        head.yRot = Math.clamp(state.yRot,-48,48) * Mth.DEG_TO_RAD - 0.09f * stride * pull;
        head.zRot = (0.17f + 0.38f * sand) * sway + 0.13f * stride * pull - 0.32f * reach;
        head.xRot = Math.clamp(state.xRot,-22,12) * Mth.DEG_TO_RAD
                - 0.14f * sand - 0.21f * reach + 0.17f * bite + 0.04f * sway;
        jaw.xRot = 0.40f + 0.055f * sway + 0.05f * stride * lift + 0.17f * reach - 0.51f * bite;
        arm(left, 1, stride, pull, lift, sand, reach, bite);
        arm(right, -1, stride, pull, lift, sand, reach, bite);
    }

    private void arm(ModelPart arm, int side, float stride, float pull, float lift, float sand, float reach, float bite) {
        // Each arm is straight. Lift only on recovery and solve its pitch for ground
        // contact during the pull. Keep the tips above the sand until the dive starts.
        float recovery = Math.max(0, side * lift);
        float clearance = 3.4f * stride * recovery * recovery;
        float drop = Math.max(0, 23 - SAND_SURFACE * sand - body.y) - clearance;
        float spread = 0.15f + 0.42f * sand + stride * (0.24f - 0.24f * side * pull);
        arm.xRot = -Mth.HALF_PI + Mth.lerp(reach, (float)Math.asin(drop / ARM_LENGTH), -0.26f + 0.09f * bite);
        arm.yRot = -side * (Mth.lerp(reach, spread, 0.03f) + 1.15f * reach * (1 - reach));
    }
}
