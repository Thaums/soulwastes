package dev.thaums.soulwastes.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.thaums.soulwastes.SpiritRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class CarriedBodyMixin {
    @Inject(method="setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at=@At("TAIL"))
    private void soulwastes$cradle(AvatarRenderState state, PoseStack stack, float yaw, float scale, CallbackInfo ci) {
        SpiritRenderer.rotateCaptive(state,stack);
    }
}
