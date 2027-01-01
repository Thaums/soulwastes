package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FoodData.class)
abstract class FoodDataMixin {
    @Shadow private float exhaustionLevel;
    @Shadow private int foodLevel;

    @WrapMethod(method = "tick")
    private void soulwastes$undeadMetabolism(ServerPlayer player, Operation<Void> original) {
        if (!SoulWastes.undeadHost(player)) {
            original.call(player);
            return;
        }
        // No starvation. Keep vanilla's natural healing rules, but neither
        // spend exhaustion from the old body nor carry healing costs out.
        if (foodLevel <= 0) return;
        float saved = exhaustionLevel;
        exhaustionLevel = 0;
        try {
            original.call(player);
        } finally {
            exhaustionLevel = saved;
        }
    }
}
