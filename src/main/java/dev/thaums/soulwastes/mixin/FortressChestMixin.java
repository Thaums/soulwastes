package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.thaums.soulwastes.SoulBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StructurePiece.class)
abstract class FortressChestMixin {
    // Keep the vanilla placement, orientation, loot table and seed. Only
    // substitute the block for a newly generated fortress loot chest.
    @ModifyExpressionValue(method = "createChest(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/block/Blocks;CHEST:Lnet/minecraft/world/level/block/Block;"))
    private Block soulwastes$fortressChest(Block original, ServerLevelAccessor level, BoundingBox bounds,
                                          RandomSource random, BlockPos pos, ResourceKey<LootTable> loot, BlockState state) {
        return loot.equals(BuiltInLootTables.NETHER_BRIDGE) ? SoulBlocks.CHEST : original;
    }
}
