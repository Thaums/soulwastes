package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.thaums.soulwastes.SpiritRenderer;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityPortraitWidget.class)
abstract class HostPortraitMixin {
    // The inventory builds its own render state before adjusting the pose to
    // follow the cursor. Give it the same appearance as the world view.
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"))
    private static EntityRenderState soulwastes$portrait(EntityRenderer<?, ?> renderer, Entity entity, float delta,
                                                        Operation<EntityRenderState> vanilla) {
        return SpiritRenderer.appearance(entity, delta, vanilla.call(renderer, entity, delta));
    }
}
