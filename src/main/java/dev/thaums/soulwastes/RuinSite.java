package dev.thaums.soulwastes;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;

import static dev.thaums.soulwastes.RuinBuilder.FLOOR;

/** Check the uncarved terrain without loading neighboring chunks during structure starts. */
final class RuinSite {
    private static final ResourceKey<StructureSet> CATACOMBS =
            ResourceKey.create(Registries.STRUCTURE_SET, SoulWastes.id("catacombs"));

    // The entrance is 49 blocks north of the maze centre. A square exclusion
    // around the entrance would unnecessarily empty the entire north side.
    // Reserve candidate footprints before terrain checks, without loading
    // adjacent chunks or depending on which structure is generated first.
    static boolean overlapsCatacomb(GenerationContext ctx, int radius) {
        var set = ctx.registryAccess().get(CATACOMBS);
        return set.isPresent() && set.get().value().placement() instanceof RandomSpreadStructurePlacement grid
                && overlapsCatacomb(grid, ctx.seed(), ctx.chunkPos(), radius);
    }

    static boolean overlapsCatacomb(RandomSpreadStructurePlacement grid, long seed, ChunkPos site, int radius) {
        int reach = CryptMaze.RADIUS + radius;
        // Each origin uses the middle of its chunk, so subtracting the two
        // block positions cancels the half-chunk offset, even west of zero.
        int dx = reach / 16;
        int north = (reach + CryptMaze.INNER) / 16;
        int south = (reach - CryptMaze.INNER) / 16;
        int step = grid.spacing();
        int minX = site.x() - dx, maxX = site.x() + dx;
        int minZ = site.z() - north, maxZ = site.z() + south;
        for (int x = Math.floorDiv(minX, step) * step; x <= maxX; x += step) {
            for (int z = Math.floorDiv(minZ, step) * step; z <= maxZ; z += step) {
                var p = grid.getPotentialStructureChunk(seed, x, z);
                if (p.x() >= minX && p.x() <= maxX && p.z() >= minZ && p.z() <= maxZ
                        && grid.applyAdditionalChunkRestrictions(p.x(), p.z(), seed)) return true;
            }
        }
        return false;
    }

    @FunctionalInterface
    interface Rock {
        boolean solid(int radius, int bottom, int top);
    }

    static int base(int surface) { return 8 + (surface & 1); }

    static int levels(long seed, int surface, Rock rock) {
        return levels(seed,surface,rock,rock);
    }

    static int levels(long seed,int surface,Rock rock,Rock footprint) {
        int bottom = base(surface);
        if (!rock.solid(6,surface-6,surface-3)) return 0;
        // Preserve the rock under the entire footprint. Higher up, only the
        // central stairs can reach above the lava sea. The builder seals the
        // submerged galleries individually before hollowing them out.
        if (!footprint.solid(CryptMaze.RADIUS,bottom-5,bottom+10)) return 0;
        for (int count=3+Math.floorMod(seed,3); count>=3; count--) {
            int landing = bottom+DeepPlan.top(count);
            int extra = surface+FLOOR-landing;
            if (extra<0 || extra>0 && extra<8) continue;
            if (rock.solid(7,Math.min(31,landing+8),surface-6)) return count;
        }
        return 0;
    }

    // Additional stair depth. A negative result rejects this entrance entirely.
    static int descent(Ruins.Kind kind, int y, Rock rock) {
        // Include the off-centre shrine cache and the edges of the gateway apron.
        if (!rock.solid(6, y-6, y-3)) return -1;
        if (kind == Ruins.Kind.SHRINE) return 0;
        int floor = y + FLOOR;
        if (buried(kind, floor, rock)) return 0;
        if (kind != Ruins.Kind.CATACOMBS) return -1;

        // A 95-block maze seldom fits in a single Nether shelf. Try the deep
        // rock below the lava sea, but never run stairs across a void to reach it.
        // Keep the extra drop even so paired switchbacks end on the original side.
        int deep = 10 - (floor & 1);
        if (!rock.solid(6, deep+9, y-6) || !buried(kind, deep, rock)) return -1;
        return floor - deep;
    }

    private static boolean buried(Ruins.Kind kind, int floor, Rock rock) {
        // The vault foundation starts four blocks below the floor, and the tallest
        // gallery ends nine blocks above it. Check the entire envelope plus cover.
        return rock.solid(kind.radius, floor-5, floor+10);
    }

    static Rock terrain(GenerationContext ctx, int x, int z) {
        var generator = ctx.chunkGenerator();
        var random = ctx.randomState();
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            // Batch the same final density that supplies getBaseColumn. Positive
            // density is rock. Empty space and lava both fail this test.
            var density = noise.generatorSettings().value().noiseRouter().finalDensity();
            return (radius, bottom, top) -> {
                int width = radius*2 + 1;
                var volume = new DensityVolume(width, top-bottom+1, width, x-radius, bottom, z-radius);
                var pool = random.acquireDensityBufferPool();
                var context = SamplerContext.builder().useBufferArena(pool).enableCaches().build();
                try (var samples = random.samplersWithContext(context).get(density).sampleVolume(volume)) {
                    for (int i = 0; i < volume.size(); i++) if (samples.get(i) <= 0) return false;
                    return true;
                } finally {
                    context.clearCaches();
                    random.releaseDensityBufferPool(pool);
                }
            };
        }
        return (radius, bottom, top) -> {
            for (int dx=-radius; dx<=radius; dx++) for (int dz=-radius; dz<=radius; dz++) {
                var column = generator.getBaseColumn(x+dx, z+dz, ctx.heightAccessor(), random);
                for (int y=bottom; y<=top; y++) if (!column.isSolid(y)) return false;
            }
            return true;
        };
    }
}
