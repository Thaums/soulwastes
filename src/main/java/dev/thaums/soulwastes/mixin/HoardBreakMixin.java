package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.thaums.soulwastes.NobleRipper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
abstract class HoardBreakMixin {
    @Shadow @Final protected ServerPlayer player;

    // Removal empties the inventory and can destroy the other end of a
    // sarcophagus. Inspect it just before that, then require a successful break.
    @WrapOperation(method="destroyBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean soulwastes$breakTreasure(ServerLevel level,BlockPos pos,boolean moving,Operation<Boolean> remove) {
        boolean treasure=NobleRipper.treasure(level,pos);
        boolean broken=remove.call(level,pos,moving);
        if (broken && treasure) NobleRipper.theft(player,pos);
        return broken;
    }
}
