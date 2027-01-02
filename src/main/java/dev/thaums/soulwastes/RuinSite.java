package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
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

    private static RandomSpreadStructurePlacement grid(GenerationContext ctx) {
        var set = ctx.registryAccess().get(CATACOMBS);
        return set.isPresent() && set.get().value().placement() instanceof RandomSpreadStructurePlacement grid
                ? grid : null;
    }

    // A start chunk marks the stair, not the centre of the maze. Opposing
    // shifts can bring two otherwise well-spaced crypts into the same rock.
    // Resolve that conflict from the seed alone, before either starts carving.
    static boolean crowded(GenerationContext ctx, CryptLayout axes) {
        var grid = grid(ctx);
        return grid != null && crowded(grid, ctx.seed(), ctx.chunkPos(), axes);
    }

    static boolean crowded(RandomSpreadStructurePlacement grid, long seed, ChunkPos start, CryptLayout axes) {
        var center = start.getMiddleBlockPosition(0).subtract(axes.stairs());
        return overlaps(grid, seed, center, CryptMaze.RADIUS, start);
    }

    static boolean overlapsCatacomb(GenerationContext ctx, int radius) {
        var grid = grid(ctx);
        return grid != null && overlapsCatacomb(grid, ctx.seed(), ctx.chunkPos(), radius);
    }

    static boolean overlapsCatacomb(RandomSpreadStructurePlacement grid, long seed, ChunkPos site, int radius) {
        return overlaps(grid, seed, site.getMiddleBlockPosition(0), radius, null);
    }

    // Reserve the actual shifted square. Inspect at most a few placement
    // regions without querying terrain or loading neighbouring chunks.
    private static boolean overlaps(RandomSpreadStructurePlacement grid, long seed, BlockPos center,
                                    int radius, ChunkPos ownStart) {
        int reach = CryptMaze.RADIUS + radius;
        int extent = reach + CryptMaze.INNER;
        var min = ChunkPos.containing(center.offset(-extent,0,-extent));
        var max = ChunkPos.containing(center.offset(extent,0,extent));
        int step = grid.spacing();
        for (int x = Math.floorDiv(min.x(), step) * step; x <= max.x(); x += step) {
            for (int z = Math.floorDiv(min.z(), step) * step; z <= max.z(); z += step) {
                var p = grid.getPotentialStructureChunk(seed, x, z);
                if (p.equals(ownStart) || !grid.applyAdditionalChunkRestrictions(p.x(), p.z(), seed)) continue;
                var other = p.getMiddleBlockPosition(0).subtract(CryptLayout.choose(seed, p).stairs());
                if (Math.abs(other.getX()-center.getX()) > reach || Math.abs(other.getZ()-center.getZ()) > reach)
                    continue;
                if (ownStart == null || CryptLayout.priority(seed, p) < CryptLayout.priority(seed, ownStart)) return true;
            }
        }
        return false;
    }

    @FunctionalInterface
    interface Rock {
        boolean solid(int radius, int bottom, int top);
    }

    record Depth(int levels, int extra) {}

    // The Grand Shaft is one block taller than the sealed roofs of the Queen's
    // Ward. Keep a full lava source above the shaft and two over the ward.
    // The switchbacks require an even descent, so round down, never up.
    static Depth depth(long seed, int surface, int seaLevel, int minY, Rock stairs, Rock footprint) {
        int highest = Math.min(9, seaLevel - 2 - GrandShaft.ROOF);
        int bottom = highest - ((highest - surface) & 1);
        // The gold and bone beds are lined five blocks below the paving.
        if (bottom-5 <= minY || !stairs.solid(6,surface-6,surface-3)) return null;
        if (!footprint.solid(CryptMaze.RADIUS,bottom-5,bottom+10)) return null;
        for (int count=3+Math.floorMod(seed,3); count>=3; count--) {
            int landing = bottom+DeepPlan.top(count);
            int extra = surface+FLOOR-landing;
            if (extra<0 || extra>0 && extra<8) continue;
            // Only the entrance may break the surface. Reserve rock for its
            // entire casing, including the outer course of the stair room.
            if (stairs.solid(DeepPlan.Room.STAIR.radius+1,Math.min(seaLevel-1,landing+8),surface-6))
                return new Depth(count,extra);
        }
        return null;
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
