package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class SpiritRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void soulwastes$render(LivingEntity entity, LivingEntityRenderState state, float delta, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        boolean localHost = mc.player != null && mc.player.getAttachedOrElse(SoulWastes.HOST, -1) == entity.getId()
                && mc.options.getCameraType().isFirstPerson();
        if (entity.hasAttached(SoulWastes.HOST) || localHost) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = true;
            state.nameTag = null;
            state.shadowRadius = 0;
        } else if (SoulWastes.ghost(entity)) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
            state.shadowRadius = 0;
        }
    }
}
