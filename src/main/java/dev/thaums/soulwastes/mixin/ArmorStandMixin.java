package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ArmorStand.class)
abstract class ArmorStandMixin {
    // Stands implement their own break logic and bypass LivingEntity.hurtServer.
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void soulwastes$standShield(ServerLevel level, DamageSource source, float amount,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (SoulWastes.shieldStand((ArmorStand)(Object)this, source, amount)) cir.setReturnValue(false);
    }
}
