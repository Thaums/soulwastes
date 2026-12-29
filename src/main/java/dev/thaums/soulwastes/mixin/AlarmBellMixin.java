package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.RipperAlarm;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BellBlockEntity.class)
abstract class AlarmBellMixin {
    // Hand, projectile and redstone rings all reach this point on the server.
    @Inject(method = "onHit", at = @At("TAIL"))
    private void soulwastes$ring(Direction direction, CallbackInfo ci) {
        var bell = (BellBlockEntity)(Object)this;
        if (bell.getLevel() instanceof ServerLevel level) RipperAlarm.ring(level,bell.getBlockPos());
    }
}
