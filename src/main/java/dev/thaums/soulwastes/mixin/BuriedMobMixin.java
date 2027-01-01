package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.Burial;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class BuriedMobMixin {
    // Do not permanently mark a rescued mob as persistent.
    @Inject(method="requiresCustomPersistence",at=@At("HEAD"),cancellable=true)
    private void soulwastes$keepCaptive(CallbackInfoReturnable<Boolean> cir) {
        if (Burial.inCustody((Mob)(Object)this)) cir.setReturnValue(true);
    }
}
