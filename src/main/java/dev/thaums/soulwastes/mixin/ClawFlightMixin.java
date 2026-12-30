package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class ClawFlightMixin {
    // Landing and double-jumping both toggle flying immediately before the
    // client sends this packet. Keep the server-granted flight all the way
    // through the movement tick, including when skimming along a floor.
    @Inject(method = "onUpdateAbilities", at = @At("HEAD"), cancellable = true)
    private void soulwastes$keepFlying(CallbackInfo ci) {
        var p = (LocalPlayer)(Object)this;
        var abilities = p.getAbilities();
        if (abilities.mayfly && !abilities.flying && SoulWastes.claws(p)) {
            abilities.flying = true;
            ci.cancel();
        }
    }
}
