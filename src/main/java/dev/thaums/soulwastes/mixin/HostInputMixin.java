package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.HostAction;
import dev.thaums.soulwastes.SoulWastes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class HostInputMixin {
    @Shadow private int rightClickDelay;

    // Vanilla sends no use-item packet when both hands are empty and aiming at air.
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void soulwastes$hostUse(CallbackInfo ci) {
        var p = Minecraft.getInstance().player;
        if (p == null || !p.hasAttached(SoulWastes.HOST)) return;
        if (p.isShiftKeyDown() || SoulWastes.form(p) == SoulWastes.MOB) {
            ClientPlayNetworking.send(new HostAction(p.isShiftKeyDown()));
            rightClickDelay = 4;
            ci.cancel();
        }
    }
}
