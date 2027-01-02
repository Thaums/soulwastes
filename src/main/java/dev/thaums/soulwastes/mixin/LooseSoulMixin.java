package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.thaums.soulwastes.SpiritRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class LooseSoulMixin {
    private static final String SUBMIT="submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";
    private static final String RENDERER="Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;";
    private static final String STATE="Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;";

    @Shadow public abstract Identifier getTextureLocation(LivingEntityRenderState state);

    // Intercept the selected pass after any species-specific overrides.
    @ModifyExpressionValue(method=SUBMIT, at=@At(value="INVOKE",
            target=RENDERER+"getRenderType("+STATE+"ZZZ)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType soulwastes$additive(RenderType pass, LivingEntityRenderState state) {
        return SpiritRenderer.loose(state) ? SpiritRenderer.additive(getTextureLocation(state)) : pass;
    }

    @ModifyExpressionValue(method=SUBMIT, at=@At(value="INVOKE",target=RENDERER+"getModelTint("+STATE+")I"))
    private int soulwastes$tint(int tint, LivingEntityRenderState state) {
        return SpiritRenderer.loose(state) ? 0xa67aa5e8 : tint;
    }

    @ModifyExpressionValue(method=SUBMIT, at=@At(value="INVOKE",target=RENDERER+"shouldRenderLayers("+STATE+")Z"))
    private boolean soulwastes$noOpaqueLayers(boolean layers, LivingEntityRenderState state) {
        return layers && !SpiritRenderer.loose(state);
    }
}
