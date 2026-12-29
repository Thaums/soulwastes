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
import java.util.Collections;
import java.util.List;

final class SpoulGrove implements Feature {
    static final MapCodec<SpoulGrove> CODEC = MapCodec.unit(SpoulGrove::new);
    @Override public MapCodec<SpoulGrove> codec() { return CODEC; }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        var floors = new ArrayList<BlockPos>();
        var at = new BlockPos.MutableBlockPos();
        // Collect several elevations per column. A cliff colony can grow far
        // above any floor, even if the only thing below it is a lava lake.
        var shelves = new ArrayList<BlockPos>();
        var chunk = level.getChunk(origin);
        for (int dx=0; dx<16; dx++) for (int dz=0; dz<16; dz++) {
            int x = origin.getX()+dx, z = origin.getZ()+dz;
            int free = 0;
            for (int y=124; y>=30; y--) {
                at.set(x,y,z);
                var state = chunk.getBlockState(at);
                if (state.is(Blocks.AIR)) { free++; continue; }
                if ((state.is(Blocks.SOUL_SAND) || state.is(SoulBlocks.SANDSTONE))
                        && (free>=2 || random.nextInt(24)==0) && level.getBiome(at).is(SoulTerrain.BIOME)) {
                    if (free>=2) floors.add(at.immutable());
                    else shelves.add(at.immutable());
                }
                free = 0;
            }
        }
        if (floors.isEmpty() && shelves.isEmpty()) return false;
        for (int i=floors.size()-1; i>0; i--) Collections.swap(floors,i,random.nextInt(i+1));
        formations(level,floors,random.fork());
        if (random.nextInt(4) == 0) bury(level,floors,random);

        for (var anchor : shelves) {
            if (density(level,anchor) < 0.29 || random.nextInt(3)!=0) continue;
            for (var dir : Direction.Plane.HORIZONTAL) {
                var ledge = anchor.relative(dir);
                if (!level.getBlockState(ledge).is(Blocks.AIR) || !level.isEmptyBlock(ledge.below(2)) || !level.isEmptyBlock(ledge.above())) continue;
                if (!SpoulGrowth.shelf(level,anchor,dir,random.fork())) continue;
                // Follow the same wall with smaller outcrops, offset vertically.
                if (random.nextBoolean()) {
                    var other = anchor.above(3+random.nextInt(3)).relative(dir.getClockWise(),random.nextInt(5)-2);
                    if (natural(level,other) && level.getBiome(other).is(SoulTerrain.BIOME))
                        SpoulGrowth.shelf(level,other,dir,random.fork());
                }
                break;
            }
        }

        // Establish the canopy before scattering the smaller fungi. Fork at
        // each candidate so the number of bends and vines doesn't shuffle
        // subsequent rolls for the rest of the grove.
        for (var floor : floors) {
            double density = density(level,floor);
            if (density < 0.32 || random.nextDouble() > (density-0.3)*0.062) continue;
            var root = floor.above();
            var shape = random.fork();
            if (level.getBlockState(root).is(Blocks.AIR) && level.getBlockState(root.above(5)).is(Blocks.AIR)
                    && spaced(level,root)) SpoulGrowth.tree(level,root,shape,true);
        }
        for (var floor : floors) {
            if (random.nextDouble() > 0.0015 + 0.102*Math.pow(density(level,floor),2)) continue;
            int count = 2 + random.nextInt(5);
            for (int i=0; i<count; i++) {
                var base = i==0 ? floor : floor.offset(random.nextInt(5)-2,0,random.nextInt(5)-2);
                if (!natural(level,base)) base = base.below();
                else if (natural(level,base.above())) base = base.above();
                var root = base.above();
                if (natural(level,base) && level.getBlockState(root).is(Blocks.AIR)
                        && level.getBiome(base).is(SoulTerrain.BIOME))
                    SoulBlocks.SHROOM.plant(level,root,random.nextInt(15)==0 && level.getBlockState(root.above()).is(Blocks.AIR));
            }
        }
        return true;
    }

    // Leave a walking gap between trunks while still allowing the crowns to overlap.
    private static boolean spaced(WorldGenLevel level, BlockPos root) {
        for (var p : BlockPos.betweenClosed(root.offset(-3,1,-3),root.offset(3,1,3)))
            if (p.distSqr(root)<=13 && level.getBlockState(p).is(SoulBlocks.STEM)) return false;
        return true;
    }

    private static double density(WorldGenLevel level, BlockPos p) {
        int x = p.getX(), z = p.getZ();
        long seed = level.getSeed() + (p.getY()>>5)*73L;
        return 0.7*SoulTerrain.field(seed+317,x,z,21) + 0.3*SoulTerrain.field(seed+337,x,z,7);
    }

    private static boolean natural(WorldGenLevel level, BlockPos pos) {
        var s = level.getBlockState(pos);
        return s.is(Blocks.SOUL_SAND) || s.is(SoulBlocks.SANDSTONE);
    }

    private static void bury(WorldGenLevel level, List<BlockPos> floors, RandomSource random) {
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

    private static boolean ground(WorldGenLevel level, BlockPos pos) {
        return natural(level,pos) || level.getBlockState(pos).is(Blocks.NETHERRACK);
    }

    private static void formations(WorldGenLevel level, List<BlockPos> floors, RandomSource random) {
        if (random.nextFloat()>=0.46f) return;
        int roll = random.nextInt(10);
        var shape = roll<4 ? Outcrop.Shape.ARCH : roll<7 ? Outcrop.Shape.PEDESTAL : Outcrop.Shape.BOULDER;
        for (int i=0; i<Math.min(24,floors.size()); i++) {
            var floor = floors.get(i);
            // Keep the load-bearing part inside already surfaced terrain.
            int margin = shape==Outcrop.Shape.ARCH ? 4 : 2;
            int x = floor.getX() & 15, z = floor.getZ() & 15;
            if (x<margin || x>=16-margin || z<margin || z>=16-margin) continue;
            if (Outcrop.place(level,floor,random,shape)) return;
        }
    }
}
