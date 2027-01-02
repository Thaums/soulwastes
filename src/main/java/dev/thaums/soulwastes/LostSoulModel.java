package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

final class LostSoulModel extends EntityModel<WastesRenderer.State> {
    private final ModelPart soul, head, scream, fringe, hat;

    LostSoulModel() {
        this(false);
    }

    LostSoulModel(boolean skin) {
        super(make(skin), LostSoulRenderType.TEXTURED);
        soul = root.getChild("soul");
        head = soul.getChild("head");
        hat = skin ? head.getChild("hat") : null;
        scream = soul.getChild("scream");
        fringe = soul.getChild("fringe");
    }

    private static ModelPart make(boolean skin) {
        var mesh = new MeshDefinition();
        var soul = mesh.getRoot().addOrReplaceChild("soul", CubeListBuilder.create(), PartPose.offset(0, 16, 0));
        // One head at a time. The scream has a taller face with its own texel grid.
        var head = soul.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.ZERO);
        if (skin) head.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(32, 0).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(.5f)), PartPose.ZERO);
        soul.addOrReplaceChild("scream", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, -12, -5, 10, 12, 10), PartPose.ZERO);
        // The hanging strands are cut into four faces of a single translucent box.
        // Pivot at its front lip so the fringe stays tucked into the head as it trails.
        soul.addOrReplaceChild("fringe", CubeListBuilder.create()
                .texOffs(0, 24).addBox(-3.5f, 0, 0, 7, 9, 6),
                PartPose.offsetAndRotation(0, -0.16f, -3.5f, 31 * Mth.DEG_TO_RAD, 0, 0));
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        boolean scare = state.pose == LostSoul.SCARE;
        // Player spirits share the fringe and motion. Draw the head only
        // in the skin pass so two additive faces never overlap.
        head.visible = !scare && (hat != null) == (state.playerSkin != null);
        fringe.visible = hat == null;
        if (hat != null) hat.visible = state.showHat;
        scream.visible = scare;

        float phase = state.ageInTicks * 0.12f + state.swayPhase;
        // Keep the enlarged face centered in front of the victim's eyes.
        soul.y += scare ? 6.5f : 1.15f * (float)Math.sin(phase);
        soul.yRot = state.yRot * Mth.DEG_TO_RAD;
        soul.xRot = state.xRot * Mth.DEG_TO_RAD + 0.055f * (float)Math.sin(phase * 0.7f);
        soul.zRot = (scare ? 0.18f : 0) + 0.07f * (float)Math.sin(phase * 0.8f);
        fringe.xRot += 0.085f * (float)Math.sin(phase - 0.8f);
        fringe.zRot = 0.055f * (float)Math.cos(phase);
    }
}
