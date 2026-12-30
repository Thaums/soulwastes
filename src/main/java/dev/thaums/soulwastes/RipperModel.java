package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

final class RipperModel extends EntityModel<WastesRenderer.State> {
    private final ModelPart flight, body, head, back, train, fringe;
    private final Arm left, right;

    RipperModel() {
        super(make());
        flight = root.getChild("flight");
        body = flight.getChild("mantle");
        head = body.getChild("hood");
        back = body.getChild("back");
        train = back.getChild("train");
        fringe = train.getChild("fringe");
        left = new Arm(body.getChild("left"), 1);
        right = new Arm(body.getChild("right"), -1);
    }

    private static ModelPart make() {
        var mesh = new MeshDefinition();
        var flight = mesh.getRoot().addOrReplaceChild("flight", CubeListBuilder.create(), PartPose.offset(0,-8,0));
        var body = flight.addOrReplaceChild("mantle", CubeListBuilder.create()
                .texOffs(80,0).addBox(-5,-5,-3,10,8,12), PartPose.ZERO);
        // The cutout hood is half a pixel proud of the face. Both layers turn together.
        body.addOrReplaceChild("hood", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4.5f,-4,-8.5f,9,8,9)
                .texOffs(0,18).addBox(-4.5f,4,-8.5f,9,2,0)
                .texOffs(38,0).addBox(-5,-4.5f,-9,10,11,10), PartPose.offset(0,0,-2.8f));

        // Keep the overlapping sections on the existing spine and drape the torn hem around the last joint.
        var back = body.addOrReplaceChild("back", CubeListBuilder.create()
                .texOffs(0,23).addBox(-4.5f,-4.5f,-2,9,7,10), PartPose.offset(0,0,RipperSpine.SHOULDERS));
        var train = back.addOrReplaceChild("train", CubeListBuilder.create()
                .texOffs(40,23).addBox(-5,-5,-2,10,10,9), PartPose.offset(0,0,RipperSpine.BACK));
        // An open-ended sleeve overlaps the train even as the hem swings out of line.
        train.addOrReplaceChild("fringe", CubeListBuilder.create()
                .texOffs(0,42).addBox(-5,-5,-3,10,10,12, new CubeDeformation(-0.02f, -0.02f, 0)), PartPose.offset(0,0,RipperSpine.TRAIN));

        for (int side : new int[]{-1, 1}) {
            var arm = body.addOrReplaceChild(side == 1 ? "left" : "right", CubeListBuilder.create()
                    .texOffs(0,64).addBox(-1,-1,-1,2,12,2), PartPose.offset(5.75f*side,0,-1.8f));
            var forearm = arm.addOrReplaceChild("forearm", CubeListBuilder.create()
                    .texOffs(14,64).addBox(-1.5f,-1.5f,-1.5f,3,11,3), PartPose.offset(0,10.5f,0));
            var wrist = forearm.addOrReplaceChild("wrist", CubeListBuilder.create(), PartPose.offset(0,9.5f,0));
            // The hook is the alpha mask of a single plane, with mirrored UVs on the reverse.
            wrist.addOrReplaceChild("blade", CubeListBuilder.create()
                    .texOffs(32,64).addBox(0,-0.5f,-5,0,18,9), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    private static float sin(float angle) { return (float)Math.sin(angle); }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        float t = state.stroke;
        float speed = state.speed;
        float rest = state.hover;
        flight.y += sin(t) * (0.4f + 0.75f * rest) - 0.9f * rest;
        flight.xRot = state.pitch;
        body.zRot = state.bank;
        body.xRot = 0.36f * rest + sin(t + 1.2f) * (0.028f + 0.05f * speed);
        head.y += 1.15f * rest;
        head.z -= 0.7f * rest;
        head.xRot = state.hoodPitch - body.xRot * 0.7f + 0.09f * rest - 0.12f * state.windup;
        head.yRot = state.hoodYaw + 0.12f * rest * sin(t);

        // The idle drape unfurls in flight, leaving room for the joints to bend on dives.
        float wave = 0.07f + speed * 0.11f;
        back.xRot = state.backPitch - 0.88f * rest + wave * sin(t - 0.45f);
        train.xRot = state.trainPitch - 0.14f - 0.74f * rest + wave * sin(t - 1.35f);
        fringe.xRot = state.fringePitch - 0.14f - 0.32f * rest + 1.3f * wave * sin(t - 2.35f);
        back.yRot = state.backYaw;
        train.yRot = state.trainYaw;
        fringe.yRot = state.fringeYaw + 0.06f * sin(t - 2.8f);
        left.animate(state);
        right.animate(state);
    }

    private static final class Arm {
        final ModelPart upper, forearm, wrist, blade;
        final int side;

        Arm(ModelPart upper, int side) {
            this.upper = upper;
            this.side = side;
            forearm = upper.getChild("forearm");
            wrist = forearm.getChild("wrist");
            blade = wrist.getChild("blade");
        }

        void animate(WastesRenderer.State state) {
            float t = state.stroke + side * 0.32f;
            float draw = state.windup;
            float slash = side * state.rage * sin(state.ageInTicks * (float)Math.PI / 12);
            upper.zRot = -side * (0.395f + 0.13f * state.hover + 0.37f * draw + 0.09f * slash) - state.bank * 0.3f;
            upper.xRot = 0.32f - 0.19f * state.hover + 0.1f * sin(t) + 0.32f * state.speed - 0.78f * draw + 0.46f * slash;
            forearm.xRot = -1.78f - 0.19f * state.hover - 0.25f * draw - 0.16f * state.speed + 0.07f * sin(t - 0.75f);
            wrist.xRot = 1.42f + 0.12f * sin(t - 1.5f) - 0.42f * draw + 0.23f * slash;
            blade.zRot = side * (0.36f + 0.4f * draw + 0.14f * slash);
            blade.yRot = -side * (0.29f + 0.06f * sin(t - 1.9f));
        }
    }
}
