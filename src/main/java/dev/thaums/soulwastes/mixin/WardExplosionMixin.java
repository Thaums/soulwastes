package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.thaums.soulwastes.WardProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

@Mixin(ExplosionDamageCalculator.class)
abstract class WardExplosionMixin {
    @ModifyReturnValue(method="getBlockExplosionResistance", at=@At("RETURN"))
    private Optional<Float> soulwastes$released(Optional<Float> base, Explosion blast, BlockGetter level,
                                                BlockPos pos, BlockState state, FluidState fluid) {
        if (base.isEmpty() || !WardProtection.released(state,level,pos)) return base;
        return Optional.of(Math.max(.8f,fluid.getExplosionResistance()));
    }
}
