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

    // A two-block apron keeps an exposed cliff face continuous across chunk edges.
    // Read the original cavity before raising any terraces. Only write our own chunk.
    private static final int WIDTH = 20, LAYER = WIDTH * WIDTH;
    private static final int[] FACES = {1, -1, WIDTH, -WIDTH, -LAYER};
    private static boolean substrate(Block b) {
        return b == Blocks.NETHERRACK || b == Blocks.GRAVEL || b == Blocks.SOUL_SAND || b == Blocks.SOUL_SOIL;
    }

    private static boolean exposed(boolean[] open, int i) {
        for (int step : FACES) if (open[i+step] || open[i+step*2]) return true;
        return false;
    }

    // Warp both the terrace contours and the sand cover in world coordinates.
    // A narrow exposed bed winds between the larger patches of bare stone.
    record Profile(int rise, int deposit, int warpX, int warpZ, int fold) {
        int sand(long seed, int y) {
            long layer = seed + 43L*(y>>5);
            double cover = field(layer,warpX,warpZ,11)*0.76 + field(layer+13,warpX,warpZ,4)*0.24;
            double channel = Math.abs(field(layer+97,warpX,warpZ,18)-0.5);
            if (cover<0.405 || channel<0.055) return 0;
            return cover<0.51 ? 1 : cover<0.66 ? 2 : 4;
        }

        // Only a few hard beds break through the soft cliff face. Vary their
        // elevation slowly so a ledge can be followed around a corner.
        boolean softFace(int y) {
            int band = Math.floorMod(y+fold, 13);
            return band<4 || band>=9;
        }
    }

    static Profile profile(long seed, int x, int z) {
        int u = x + (int)Math.round((field(seed+31,x,z,9)-0.5)*6);
        int v = z + (int)Math.round((field(seed+37,x,z,9)-0.5)*6);
        double relief = 0.7*field(seed+101,u,v,17) + 0.3*field(seed+107,x,z,7);
        int rise = Math.clamp((int)((relief-0.2)*5.5), 0, 3);
        int deposit = 7 + (int)(field(seed+113,x,z,12)*4);
        int fold = (int)(field(seed+193,u,v,21)*9);
        return new Profile(rise,deposit,u,v,fold);
    }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int ox = origin.getX(), oz = origin.getZ();
        var chunk = level.getChunk(origin);
        var at = new BlockPos.MutableBlockPos();
        int bottom = Math.max(5, level.getMinY()+2), top = Math.min(125, level.getMaxY()-1);
        if (bottom >= top) return false;
        boolean[] open = new boolean[LAYER * (top+2)];
        for (int dx=-2; dx<18; dx++) for (int dz=-2; dz<18; dz++) {
            var column = level.getChunk(at.set(ox+dx, bottom, oz+dz));
            int index = dx+2 + (dz+2)*WIDTH;
            for (int y=bottom-2; y<=top+1; y++) {
                var s = column.getBlockState(at.setY(y));
                open[index + y*LAYER] = s.isAir() || s.is(Blocks.LAVA);
            }
        }

        boolean placed = false;
        long seed = level.getSeed();
        for (int x=ox; x<ox+16; x++) for (int z=oz; z<oz+16; z++) {
            int index = x-ox+2 + (z-oz+2)*WIDTH;
            var profile = profile(seed,x,z);
            int air = 0, depth = 0, sand = 0;
            for (int y=top; y>=bottom; y--) {
                at.set(x,y,z);
                var block = chunk.getBlockState(at);
                // The ruins reserve their approaches and stairwells with cave air.
                if (block.is(Blocks.AIR)) { air++; depth = 0; continue; }
                int room = air;
                air = 0;
                if (!substrate(block.getBlock())) { depth = 0; continue; }
                if (room == 0 && depth == 0 && !exposed(open, index + y*LAYER)) continue;
                if (!level.getBiome(at).is(BIOME)) { depth = 0; continue; }
                if (room > 0) {
                    // Keep low tunnels open. Broad rises leave lower paths winding between them.
                    int rise = Math.min(profile.rise(), Math.max(0, room-6));
                    sand = profile.sand(seed,y);
                    depth = profile.deposit() + Math.max(0,sand-rise-1);
                    for (int dy = rise; dy >= 0; dy--) {
                        Block surface = sand > 0 ? Blocks.SOUL_SAND : SoulBlocks.SANDSTONE;
                        if (dy == rise && surface == Blocks.SOUL_SAND && sample(seed+83L*y,x,z)<1.0/48)
                            surface = SoulBlocks.SAND;
                        level.setBlock(at.setY(y+dy), surface.defaultBlockState(), Block.UPDATE_CLIENTS);
                        sand--;
                    }
                } else {
                    // Banded sandstone and compressed soul sand line walls, overhangs and the roof.
                    boolean soft = depth > 0 ? sand-- > 0 : profile.softFace(y);
                    level.setBlock(at, (soft ? Blocks.SOUL_SAND : SoulBlocks.SANDSTONE).defaultBlockState(),
                            Block.UPDATE_CLIENTS);
                    if (depth > 0) depth--;
                }
                placed = true;
            }
        }
        return placed;
    }

    // Smooth lattice noise in world coordinates. Separate salts keep rock, relief
    // and mushroom density independent without seeding a RandomSource per voxel.
    static double field(long seed, int x, int z, int size) {
        int i = Math.floorDiv(x,size), j = Math.floorDiv(z,size);
        double u = Math.floorMod(x,size)/(double)size, v = Math.floorMod(z,size)/(double)size;
        u *= u*(3-2*u);
        v *= v*(3-2*v);
        return (1-v) * ((1-u)*sample(seed,i,j) + u*sample(seed,i+1,j))
                + v * ((1-u)*sample(seed,i,j+1) + u*sample(seed,i+1,j+1));
    }

    private static double sample(long seed, int i, int j) {
        long h = seed + i*341873128712L + j*132897987541L;
        return (net.minecraft.world.level.levelgen.RandomSupport.mixStafford13(h) >>> 11) * 0x1.0p-53;
    }
}
