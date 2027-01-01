package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin {
    // One call applies both impulses. Do not suppress push(Vec3) or combat knockback.
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void soulwastes$contact(Entity other, CallbackInfo ci) {
        if (SoulWastes.incorporeal((Entity)(Object)this) || SoulWastes.incorporeal(other)) ci.cancel();
    }

    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void soulwastes$passThrough(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (SoulWastes.incorporeal((Entity)(Object)this) || SoulWastes.incorporeal(other)) cir.setReturnValue(false);
    }

    @Inject(method = "isIgnoringBlockTriggers", at = @At("HEAD"), cancellable = true)
    private void soulwastes$weightless(CallbackInfoReturnable<Boolean> cir) {
        if (SoulWastes.incorporeal((Entity)(Object)this)) cir.setReturnValue(true);
    }

    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void soulwastes$temporaryEntity(CallbackInfoReturnable<Boolean> cir) {
        int f = SoulWastes.form((Entity)(Object)this);
        if (f == SoulWastes.BODY || f == SoulWastes.LOOSE) cir.setReturnValue(false);
    }
}
