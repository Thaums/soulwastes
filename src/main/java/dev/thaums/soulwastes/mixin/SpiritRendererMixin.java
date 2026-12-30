package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.thaums.soulwastes.SpiritRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import dev.thaums.soulwastes.PhaseEffect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
abstract class SpiritRendererMixin {
    @Inject(method = "extractPlayerState", at = @At("TAIL"))
    private void soulwastes$clearOverlay(Camera camera, DeltaTracker tick, float delta, PlayerRenderState state, CallbackInfo ci) {
        dev.thaums.soulwastes.ClawHands.extract(camera.entity(),delta,state);
        if (PhaseEffect.tier(camera.entity()) > 0) state.blockOverlay = null;
    }

    // Only substitute the model in the world draw list. First-person camera
    // effects and hands require the original AvatarRenderState.
    @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"))
    private EntityRenderState soulwastes$render(LevelExtractor level, Entity entity, float delta,
                                               Operation<EntityRenderState> vanilla) {
        return SpiritRenderer.appearance(entity, delta, vanilla.call(level, entity, delta));
    }
}
