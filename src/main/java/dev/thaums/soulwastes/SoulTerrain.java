package dev.thaums.soulwastes;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.biome.v1.NetherBiomes;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

import static dev.thaums.soulwastes.SoulWastes.id;

final class SoulTerrain implements Feature {
    static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, id("soul_wastes"));
    static final MapCodec<SoulTerrain> CODEC = MapCodec.unit(SoulTerrain::new);

    static void register() {
        NetherBiomes.addNetherBiome(BIOME, Climate.parameters(-0.35f, -0.32f, 0, 0, 0, 0, 0.12f));
        Registry.register(BuiltInRegistries.FEATURE_TYPE, id("strata"), CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, id("grove"), SpoulGrove.CODEC);
    }

    @Override public MapCodec<SoulTerrain> codec() { return CODEC; }

    // Work before structures and ores, on every exposed floor of the Nether.
    // This leaves the dimension's shared material rules intact for other mods.
    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        var chunk = level.getChunk(origin);
        var at = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = origin.getX(); x < origin.getX()+16; x++) for (int z = origin.getZ(); z < origin.getZ()+16; z++) {
            int air = 0;
            for (int y = Math.min(level.getMaxY(), 123); y > level.getMinY()+5; y--) {
                at.set(x, y, z);
                var state = chunk.getBlockState(at);
                if (state.isAir()) { air++; continue; }
                boolean surface = air > 0 && (state.is(Blocks.NETHERRACK) || state.is(Blocks.GRAVEL)
                        || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL));
                air = 0;
                if (!surface || !level.getBiome(at).is(BIOME)) continue;
                // Broad seed-dependent rock patches, with some broken edges.
                double grain = field(level.getSeed(), x, y, z) + random.nextDouble() * 0.12;
                boolean rock = grain < 0.45;
                Block top = rock ? SoulBlocks.SANDSTONE : random.nextInt(100) < 2 ? SoulBlocks.SAND : Blocks.SOUL_SAND;
                level.setBlock(at, top.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int d = 1; d <= 3; d++) {
                    at.set(x, y-d, z);
                    var under = chunk.getBlockState(at);
                    if (!under.is(Blocks.NETHERRACK) && !under.is(Blocks.GRAVEL) && !under.is(Blocks.SOUL_SAND)) break;
                    var block = d == 1 && !rock && grain > 0.54 ? Blocks.SOUL_SAND : SoulBlocks.SANDSTONE;
                    level.setBlock(at, block.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                placed = true;
            }
        }
        return placed;
    }

    private static double field(long seed, int x, int y, int z) {
        int i = x >> 3, j = z >> 3;
        double u = (x & 7) / 8.0, v = (z & 7) / 8.0;
        seed += (y >> 4) * 3432918353L;
        return (1-v) * ((1-u)*sample(seed,i,j) + u*sample(seed,i+1,j))
                + v * ((1-u)*sample(seed,i,j+1) + u*sample(seed,i+1,j+1));
    }

    private static double sample(long seed, int i, int j) {
        return RandomSource.create(seed ^ i*341873128712L ^ j*132897987541L).nextDouble();
    }
}
