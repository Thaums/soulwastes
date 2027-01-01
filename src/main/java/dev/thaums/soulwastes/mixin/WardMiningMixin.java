package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.thaums.soulwastes.WardProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class WardMiningMixin {
    @ModifyReturnValue(method="getDestroySpeed", at=@At("RETURN"))
    private float soulwastes$released(float speed, BlockGetter level, BlockPos pos) {
        return speed<0 && WardProtection.released((BlockState)(Object)this,level,pos) ? .8f : speed;
    }
}
