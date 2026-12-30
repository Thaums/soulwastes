package dev.thaums.soulwastes;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BlendEquation;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.BlendOp;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.Function;

final class LostSoulRenderType {
    private static final EntityRenderPipelineVariant SOUL = additiveVariant();

    static final Function<Identifier, RenderType> TEXTURED = Util.memoize(texture ->
            RenderType.create("soulwastes_lost_soul", RenderSetup.builder(LostSoulRenderType::pipeline)
                    .withTexture("Sampler0", texture).useLightmap().useOverlay().affectsCrumbling().sortOnUpload()
                    .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE).createRenderSetup()));

    private static EntityRenderPipelineVariant additiveVariant() {
        var base = EntityRenderPipelineVariant.TRANSLUCENT;
        // Weight the added light by texture and model alpha so the fringe can fade into the head.
        var color = new BlendEquation(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendOp.ADD);
        var target = new ColorTargetState(new BlendFunction(color, BlendFunction.TRANSLUCENT.alpha()));
        // The final flag selects Minecraft's additive path when improved transparency is enabled.
        return new EntityRenderPipelineVariant("soulwastes_lost_soul", target, base.nonOitDepthStencilState(),
                base.lighting(), base.supportsOit(), base.hasOverlay(), base.hasAlphaCutout(), base.hasBackFaceCulling(),
                base.hasGlint(), base.isEmissive(), base.applyTextureMatrix(), base.dissolve(), true);
    }

    static RenderPipeline pipeline(OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(SOUL, stage));
    }
}
