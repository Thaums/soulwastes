package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

final class SpoulGhoulModel extends EntityModel<WastesRenderer.State> {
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
                .texOffs(0,16).addBox(-4,-2.5f,-2,8,6,7)
                .texOffs(32,16).addBox(-2.5f,-0.5f,5,5,5,4)
                .texOffs(32,26).addBox(-1.5f,1,9,3,4,3)
                .texOffs(46,26).addBox(-2,3,12,2,2,2)
                .texOffs(46,26).addBox(0.5f,2,12,2,2,2), PartPose.offset(0,18.2f,0));
        var head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4,-5,-6,8,6,8)
                .texOffs(32,0).addBox(-3.5f,1,-4.8f,7,3,6)
                .texOffs(48,11).addBox(-3,1,-5.9f,1,1,1)
                .texOffs(48,11).addBox(1,1,-5.9f,2,1,1), PartPose.offset(0,-1.5f,-3));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0,31).addBox(-3.5f,1,-7,7,2,7)
                .texOffs(48,11).addBox(-1,0,-6.9f,2,1,1), PartPose.offset(0,1,1));

        shroom(head, "crown", -2.2f,-4.8f,-1.4f, 0.34f, 0.26f);
        shroom(head, "bud", 2.3f,-4.8f,-3, -0.27f, -0.36f);
        shroom(body, "spine", 1.2f,-2,3.7f, -0.61f, -0.39f);
        shroom(body, "rib", -3,0,3, -0.53f, 1.09f);
        for (int side : new int[]{-1,1}) {
            var arm = body.addOrReplaceChild(side == 1 ? "left" : "right", CubeListBuilder.create()
                    .texOffs(0,42).addBox(-1.5f,-1,-1.5f,3,9,3), PartPose.offset(4.9f*side,0,0));
            arm.addOrReplaceChild("forearm", CubeListBuilder.create()
                    .texOffs(14,42).addBox(-1,-1,-1,2,12,2)
                    .texOffs(24,42).addBox(-1,11,-1,2,2,2), PartPose.offset(0,7,0));
        }
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    private static void shroom(PartDefinition parent, String name, float x, float y, float z, float pitch, float roll) {
        parent.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(34,38).addBox(-0.5f,-3,-0.5f,1,4,1)
                .texOffs(40,38).addBox(-1.5f,-4,-1.5f,3,1,3)
                .texOffs(54,38).addBox(-0.5f,-4.5f,-0.5f,1,1,1),
                PartPose.offsetAndRotation(x,y,z,pitch,0,roll));
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        if (state.pose==SpoulGhoul.DORMANT) {
            body.y+=3;
            body.zRot=0.25f;
            head.xRot=0.52f;
            head.zRot=-0.45f;
            arm(left,1,0,0,1,0);
            arm(right,-1,0,0,1,0);
            return;
        }
        float t = state.ageInTicks;
        float buried = Math.min(1, state.depth / 1.7f);
        float sway = (float)Math.sin(t * 0.14);
        float stride = Math.min(1, state.walkAnimationSpeed * 3);
        float cycle = state.walkAnimationPos * 0.85f;
        body.y += state.depth - state.reach * 1.8f + 0.22f * sway;
        body.zRot = 0.07f * sway + stride * 0.08f * (float)Math.sin(cycle);
        head.yRot = Math.clamp(state.yRot, -48, 48) * Mth.DEG_TO_RAD;
        head.zRot = 0.25f * sway - state.reach * 0.28f;
        head.xRot = Math.clamp(state.xRot, -28, 28) * Mth.DEG_TO_RAD - 0.18f * buried - 0.15f * state.reach;
        jaw.xRot = 0.195f + 0.095f * sway + state.reach * (0.15f + 0.23f * (float)Math.sin(t * 0.9));
        arm(left, 1, cycle, stride, buried, state.reach);
        arm(right, -1, cycle, stride, buried, state.reach);
    }

    private static void arm(ModelPart arm, int side, float cycle, float stride, float buried, float reach) {
        float pull = side * stride * (float)Math.sin(cycle);
        float lift = Math.max(0, side * stride * (float)Math.cos(cycle));
        arm.xRot = -0.9f - 0.49f * buried - 0.25f * reach + 0.34f * pull;
        arm.zRot = -side * (0.28f + 0.69f * buried + 0.65f * reach);
        var forearm = arm.getChild("forearm");
        forearm.xRot = -1.57f - arm.xRot - 0.23f * lift - 0.48f * reach + 0.12f * pull;
        forearm.yRot = side * 0.29f * reach;
    }
}
