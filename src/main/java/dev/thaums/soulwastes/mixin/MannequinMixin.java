package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.Mannequin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mannequin.class)
abstract class MannequinMixin {
    @Inject(method = "getDescription", at = @At("HEAD"), cancellable = true)
    private void soulwastes$hideNpcLabel(CallbackInfoReturnable<Component> cir) {
        if (SoulWastes.form((Mannequin)(Object)this) == SoulWastes.BODY) cir.setReturnValue(null);
    }
}
