package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.thaums.soulwastes.RuinFootprint;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
abstract class RuinRegionMixin {
    // Use the destination chunk already resolved by vanilla. Do not look up
    // structure starts or load neighbours on a terrain worker.
    @Inject(method = "setBlock", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;"))
    private void soulwastes$protectRoom(BlockPos pos, BlockState state, int flags, int depth,
                                        CallbackInfoReturnable<Boolean> cir, @Local ChunkAccess chunk) {
        if (chunk instanceof RuinFootprint.Owner owner) {
            var ruin = owner.soulwastes$footprint(false);
            if (ruin!=null && ruin.blocks(pos)) cir.setReturnValue(false);
        }
    }
}
