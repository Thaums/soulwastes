package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void soulwastes$push(CallbackInfoReturnable<Boolean> cir) {
        var e = (LivingEntity)(Object)this;
        if (SoulWastes.form(e) != SoulWastes.NORMAL || e.hasAttached(SoulWastes.EMPTY)) cir.setReturnValue(false);
    }

    @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
    private void soulwastes$portal(boolean passengers, CallbackInfoReturnable<Boolean> cir) {
        var e = (LivingEntity)(Object)this;
        if (SoulWastes.form(e) != SoulWastes.NORMAL || SoulWastes.occupied(e)) cir.setReturnValue(false);
    }
}
