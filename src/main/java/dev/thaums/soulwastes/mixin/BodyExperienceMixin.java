package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class BodyExperienceMixin {
    // Advancement rewards and /experience can bypass orb pickup entirely.
    @Inject(method = {"giveExperiencePoints", "giveExperienceLevels", "setExperiencePoints", "setExperienceLevels"},
            at = @At("HEAD"), cancellable = true)
    private void soulwastes$physicalExperience(int amount, CallbackInfo ci) {
        if (SoulWastes.ghost((ServerPlayer)(Object)this)) ci.cancel();
    }
}
