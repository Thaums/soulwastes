package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class ClientTargetMixin {
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void soulwastes$ignoreOwnHost(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity entity = (LivingEntity)(Object)this;
        if (!entity.level().isClientSide()) return;
        var p = Minecraft.getInstance().player;
        if (p != null && p.getAttachedOrElse(SoulWastes.HOST, -1) == entity.getId()) cir.setReturnValue(false);
    }
}
