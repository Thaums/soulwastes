package dev.thaums.soulwastes;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

final class ValleyFeature implements Feature {
    static final MapCodec<ValleyFeature> CODEC = MapCodec.unit(ValleyFeature::new);
    @Override public MapCodec<ValleyFeature> codec() { return CODEC; }

    // A Nether column can have several floors. Sample the exposed ones in
    // the vanilla valley until the standalone Soul Wastes biome is available.
    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        boolean placed = false;
        var cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 15; i++) {
            int x = origin.getX() + random.nextInt(16);
            int z = origin.getZ() + random.nextInt(16);
            for (int y = Math.min(level.getMaxY() - 8, 120); y > level.getMinY() + 3; y--) {
                cursor.set(x, y, z);
                var ground = level.getBlockState(cursor);
                if (!ground.is(Blocks.SOUL_SAND) && !ground.is(Blocks.SOUL_SOIL)) continue;
                if (!level.isEmptyBlock(cursor.above()) || !level.getBiome(cursor).is(Biomes.SOUL_SAND_VALLEY)) continue;
                placed = true;
                decorate(level, cursor.immutable(), random);
                break;
            }
        }
        return placed;
    }

    private void decorate(WorldGenLevel level, BlockPos floor, RandomSource random) {
        int roll = random.nextInt(20);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (dx*dx + dz*dz > 4 + random.nextInt(2)) continue;
            BlockPos at = floor.offset(dx, 0, dz);
            var ground = level.getBlockState(at);
            if (!ground.is(Blocks.SOUL_SAND) && !ground.is(Blocks.SOUL_SOIL)) continue;
            if (ground.is(Blocks.SOUL_SAND)) {
                var below = level.getBlockState(at.below());
                if (below.is(Blocks.SOUL_SOIL) || below.is(Blocks.NETHERRACK) || below.is(Blocks.SOUL_SAND))
                    level.setBlock(at.below(), SoulBlocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (roll < 6 && level.isEmptyBlock(at.above())) {
                Block block = roll == 0 ? SoulBlocks.SAND : SoulBlocks.SANDSTONE;
                level.setBlock(at, block.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        if (roll < 6) return;
        // Buried remains give kind souls a destination even outside fortresses.
        if (level.getBlockState(floor).is(Blocks.SOUL_SAND) && random.nextInt(64) == 0
                && level.getBlockState(floor.below()).is(SoulBlocks.SANDSTONE)) {
            var buried = floor.below();
            level.setBlock(buried, SoulBlocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(buried) instanceof CursedChest.Storage chest) {
                chest.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.NETHER_BRIDGE);
                chest.setLootTableSeed(random.nextLong());
            }
            return;
        }
        BlockPos root = floor.above();
        if (roll < 9 && SpoulShroom.giant(level, root, random, false)) return;
        if (roll == 9) {
            var ledge = root.above(3);
            for (var dir : Direction.Plane.HORIZONTAL) {
                if (level.isEmptyBlock(ledge) && level.getBlockState(ledge.relative(dir)).isSolid()
                        && SpoulShroom.giant(level, ledge, random, true)) return;
            }
        }
        SoulBlocks.SHROOM.plant(level, root, level.isEmptyBlock(root.above()) && random.nextInt(4) == 0);
    }
}
