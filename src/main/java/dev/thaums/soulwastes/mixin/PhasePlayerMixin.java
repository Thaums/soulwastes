package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.PhaseEffect;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class PhasePlayerMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void soulwastes$holdPosition(CallbackInfo ci) {
        if (PhaseEffect.tier((LocalPlayer)(Object)this) > 0) ci.cancel();
    }
}
