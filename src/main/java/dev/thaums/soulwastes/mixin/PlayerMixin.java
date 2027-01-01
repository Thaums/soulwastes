package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true)
    private void soulwastes$undeadExertion(float amount, CallbackInfo ci) {
        if (SoulWastes.undeadHost((Player)(Object)this)) ci.cancel();
    }

    @Inject(method = "touch", at = @At("HEAD"), cancellable = true)
    private void soulwastes$touch(Entity entity, CallbackInfo ci) {
        if (!SoulWastes.hands((Player)(Object)this) && !(entity instanceof ExperienceOrb)) ci.cancel();
    }

    // Native ranged mobs can shoot without carrying arrows. Real ammunition
    // takes priority and the fallback cannot be collected or put in a slot.
    @Inject(method = "getProjectile", at = @At("RETURN"), cancellable = true)
    private void soulwastes$mobAmmo(ItemStack weapon, CallbackInfoReturnable<ItemStack> cir) {
        var player = (Player)(Object)this;
        if (!cir.getReturnValue().isEmpty() || !SoulWastes.usesHostGear(player)
                || (!weapon.is(Items.BOW) && !weapon.is(Items.CROSSBOW))) return;
        int flag = weapon.is(Items.BOW) ? 1 : 2;
        if ((player.getAttachedOrElse(SoulWastes.AMMO, 0) & flag) != 0) {
            var arrow = new ItemStack(Items.ARROW);
            arrow.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
            cir.setReturnValue(arrow);
        }
    }
}
