package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.CatacombSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpawnPlacements.class)
abstract class CatacombSpawnMixin {
    @Inject(method="checkSpawnRules",at=@At("HEAD"),cancellable=true)
    private static void soulwastes$quietCrypt(EntityType<?> type, ServerLevelAccessor level, EntitySpawnReason reason,
                                              BlockPos pos, RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        if (CatacombSpawns.blocked(level,reason,pos)) cir.setReturnValue(false);
    }
}
