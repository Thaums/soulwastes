package dev.thaums.soulwastes;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

import java.util.ArrayList;
import java.util.List;

final class SpoulGrove implements Feature {
    static final MapCodec<SpoulGrove> CODEC = MapCodec.unit(SpoulGrove::new);
    @Override public MapCodec<SpoulGrove> codec() { return CODEC; }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        var floors = new ArrayList<BlockPos>();
        var at = new BlockPos.MutableBlockPos();
        // A new sample for each column keeps the upper shelves from starving
        // the lower floors. Crypt interiors are cut out of cave air.
        for (int i = 0; i < 48; i++) {
            int x = origin.getX() + random.nextInt(16);
            int z = origin.getZ() + random.nextInt(16);
            int free = 0;
            for (int y = 123; y >= 30; y--) {
                at.set(x,y,z);
                var state = level.getBlockState(at);
                if (state.is(Blocks.AIR)) { free++; continue; }
                if (free >= 2 && (state.is(Blocks.SOUL_SAND) || state.is(SoulBlocks.SANDSTONE))
                        && level.getBiome(at).is(SoulTerrain.BIOME)) floors.add(at.immutable());
                free = 0;
            }
        }
        if (floors.isEmpty()) return false;
        if (random.nextInt(3) == 0) {
            boolean arch = random.nextBoolean();
            for (int i = 0; i < Math.min(12, floors.size()); i++)
                if (formation(level, floors.get(i), random, arch)) break;
        }
        if (random.nextInt(4) == 0) {
            for (var floor : floors) {
                if (!level.getBlockState(floor).is(Blocks.SOUL_SAND) || !level.isEmptyBlock(floor.above())) continue;
                var pos = floor.below(1 + random.nextInt(2));
                if (!ground(level, pos) || !ground(level, pos.below()) || !ground(level, pos.above())) continue;
                boolean enclosed = true;
                for (var dir : Direction.Plane.HORIZONTAL) if (!ground(level, pos.relative(dir))) enclosed = false;
                if (!enclosed) continue;
                Ruins.chest(level, pos, Ruins.REMAINS, random.nextLong());
                if (random.nextInt(3) == 0) {
                    // Start out in the grove, far enough away to lead a player.
                    var start = floors.stream().filter(p -> p.distSqr(floor) >= 64
                            && Math.abs(p.getY()-floor.getY()) <= 4 && level.isEmptyBlock(p.above(2))).findFirst();
                    var soul = start.isPresent() ? WastesMobs.SOUL.create(level.getLevel(), EntitySpawnReason.STRUCTURE) : null;
                    if (soul != null) {
                        soul.setNature(LostSouls.Nature.KIND);
                        soul.guide.bind(pos);
                        soul.snapTo(start.get().above(2), random.nextFloat()*360, 0);
                        level.addFreshEntity(soul);
                    }
                }
                break;
            }
        }
        for (var floor : floors) {
            var root = floor.above();
            if (!level.isEmptyBlock(root)) continue;
            int roll = random.nextInt(32);
            if (roll < 3 && SpoulShroom.giant(level, root, random, false)) continue;
            if (roll == 3) {
                var ledge = root.above(3);
                for (var dir : Direction.Plane.HORIZONTAL)
                    if (level.isEmptyBlock(ledge) && level.getBlockState(ledge.relative(dir)).isSolid()
                            && SpoulShroom.giant(level, ledge, random, true)) break;
            }
            if (roll < 17 && level.isEmptyBlock(root))
                SoulBlocks.SHROOM.plant(level, root, random.nextInt(5) == 0 && level.isEmptyBlock(root.above()));
        }
        return true;
    }

    private static boolean ground(WorldGenLevel level, BlockPos pos) {
        var s = level.getBlockState(pos);
        return s.is(Blocks.NETHERRACK) || s.is(Blocks.SOUL_SAND) || s.is(SoulBlocks.SANDSTONE);
    }

    // Check both foundations and the entire silhouette before placing a single block.
    static boolean formation(WorldGenLevel level, BlockPos center, RandomSource random, boolean arch) {
        List<BlockPos> stones = new ArrayList<>();
        List<BlockPos> tops = new ArrayList<>();
        var along = random.nextBoolean() ? Direction.EAST : Direction.SOUTH;
        var across = along.getClockWise();
        int span = arch ? 3 + random.nextInt(3) : 1 + random.nextInt(2);
        int height = arch ? 4 + random.nextInt(3) : 2 + random.nextInt(2);
        for (int x = -span-1; x <= span+1; x++) for (int z = -1; z <= 1; z++) {
            var base = center.relative(along, x).relative(across, z);
            int d = Math.abs(x);
            int bottom, top;
            if (arch) {
                if (d > span && z != 0 || z != 0 && d < span && random.nextInt(3) != 0) continue;
                bottom = d >= span ? 1 : height - (d == span-1 ? 1 : 0);
                top = d > span ? 2 : d == span ? height : height + (z == 0 ? 1 : 0);
            } else {
                if (d + Math.abs(z) > span+1 || d > span && random.nextBoolean()) continue;
                bottom = 1;
                top = Math.max(1, height - d - Math.abs(z) + random.nextInt(2));
            }
            if (bottom == 1) {
                if (ground(level,base)) bottom = 1;
                else if (level.isEmptyBlock(base) && ground(level,base.below())) bottom = 0;
                else return false;
            }
            for (int y = bottom; y <= top; y++) {
                var pos = base.above(y);
                if (!level.ensureCanWrite(pos) || !level.getBlockState(pos).is(Blocks.AIR)) return false;
                stones.add(pos);
            }
            tops.add(base.above(top+1));
        }
        for (var pos : stones) level.setBlock(pos, SoulBlocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (var pos : tops) if (random.nextBoolean() && level.isEmptyBlock(pos)) SoulBlocks.SHROOM.plant(level, pos, false);
        return true;
    }
}
