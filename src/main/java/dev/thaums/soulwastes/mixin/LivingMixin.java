package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingMixin {
    // Both look goals and combat check this, including Mob.getTarget() for a
    // chase that began before separation. Physical bodies remain valid targets.
    @Inject(method = "canBeSeenByAnyone", at = @At("HEAD"), cancellable = true)
    private void soulwastes$hideSpirit(CallbackInfoReturnable<Boolean> cir) {
        if (SoulWastes.ghost((LivingEntity)(Object)this)) cir.setReturnValue(false);
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void soulwastes$push(CallbackInfoReturnable<Boolean> cir) {
        var e = (LivingEntity)(Object)this;
        if (SoulWastes.ghost(e) || SoulWastes.form(e) == SoulWastes.BODY || e.hasAttached(SoulWastes.EMPTY)) cir.setReturnValue(false);
    }

    @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
    private void soulwastes$portal(boolean passengers, CallbackInfoReturnable<Boolean> cir) {
        var e = (LivingEntity)(Object)this;
        if (SoulWastes.form(e) == SoulWastes.BODY || SoulWastes.form(e) == SoulWastes.LOOSE || SoulWastes.occupied(e)) cir.setReturnValue(false);
    }
}
