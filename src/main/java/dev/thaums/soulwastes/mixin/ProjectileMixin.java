package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
abstract class ProjectileMixin {
    // The projectile starts inside the separate entity used to display the host.
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void soulwastes$skipHost(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (((Projectile)(Object)this).getOwner() instanceof Player player
                && player.getAttachedOrElse(SoulWastes.HOST, -1) == target.getId()) cir.setReturnValue(false);
    }
}
