package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
    // Drop a cached target as soon as it leaves its body.
    @WrapOperation(method = "followNearbyPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z"))
    private boolean soulwastes$ignoreSpirit(Player player, Operation<Boolean> vanilla) {
        return SoulWastes.ghost(player) || vanilla.call(player);
    }

    @WrapOperation(method = "followNearbyPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;"))
    private Player soulwastes$nearestBody(Level level, Entity orb, double range, Operation<Player> vanilla) {
        var nearest = vanilla.call(level, orb, range);
        if (nearest == null || !SoulWastes.ghost(nearest)) return nearest;
        return level.getNearestPlayer(orb.getX(), orb.getY(), orb.getZ(), range,
                e -> e.isAlive() && !e.isSpectator() && !SoulWastes.ghost(e));
    }

    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void soulwastes$physicalPickup(Player player, CallbackInfo ci) {
        if (SoulWastes.ghost(player)) ci.cancel();
    }
}
