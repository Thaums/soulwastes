package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin {
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void soulwastes$temporaryEntity(CallbackInfoReturnable<Boolean> cir) {
        int f = SoulWastes.form((Entity)(Object)this);
        if (f == SoulWastes.BODY || f == SoulWastes.LOOSE) cir.setReturnValue(false);
    }
}
