package dev.thaums.soulwastes;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

final class LostSoulModel extends EntityModel<WastesRenderer.State> {
    private static final int[] LENGTHS = {7, 5, 6, 8, 5, 7, 5, 8};
    private final ModelPart head;
    private final ModelPart[] wisps = new ModelPart[LENGTHS.length];

    LostSoulModel() {
        super(make(), RenderTypes::entityTranslucent);
        head = root.getChild("head");
        for (int i = 0; i < wisps.length; i++) wisps[i] = head.getChild("wisp" + i);
    }

    private static ModelPart make() {
        var mesh = new MeshDefinition();
        var head = mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0,0).addBox(-4,-4,-4,8,8,8), PartPose.offset(0,16,0));
        for (int i = 0; i < LENGTHS.length; i++) {
            float a = i * Mth.PI / 4;
            float x = 2.82f * (float)Math.cos(a);
            float z = 2.82f * (float)Math.sin(a);
            head.addOrReplaceChild("wisp" + i, CubeListBuilder.create()
                    .texOffs(i*8,18).addBox(-1,0,-1,2,3,2)
                    .texOffs(i*4,25).addBox(-0.5f,3,-0.5f,1,LENGTHS[i],1),
                    PartPose.offset(x,3.85f,z));
        }
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    @Override public void setupAnim(WastesRenderer.State state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        boolean scare = state.pose == LostSoul.SCARE;
        head.y += 1.15f * (float)Math.sin(t * 0.12);
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.xRot = state.xRot * Mth.DEG_TO_RAD + 0.055f * (float)Math.sin(t * 0.08);
        head.zRot = (scare ? 0.21f : 0) + 0.07f * (float)Math.sin(t * 0.09);
        if (scare) head.xScale = head.yScale = head.zScale = 1.65f;
        for (int i = 0; i < wisps.length; i++) {
            var wisp = wisps[i];
            wisp.xRot = 0.32f + 0.115f * (float)Math.sin(t * 0.16 + i * 0.77);
            wisp.zRot = 0.1f * (float)Math.cos(t * 0.12 + i * 1.4);
            wisp.yScale = 0.95f + 0.09f * (float)Math.sin(t * 0.17 + i);
        }
    }
}
