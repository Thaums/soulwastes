package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.thaums.soulwastes.SpiritRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
abstract class SpiritRendererMixin {
    // Only substitute the model in the world draw list. First-person camera
    // effects and hands require the original AvatarRenderState.
    @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"))
    private EntityRenderState soulwastes$render(LevelExtractor level, Entity entity, float delta,
                                               Operation<EntityRenderState> vanilla) {
        return SpiritRenderer.appearance(entity, delta, vanilla.call(level, entity, delta));
    }
}
