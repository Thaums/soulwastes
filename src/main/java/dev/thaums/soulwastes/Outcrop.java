package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.LinkedHashSet;

/** Weathered sandstone with a continuous spine and irregular buttresses. */
final class Outcrop {
    private final WorldGenLevel level;
    private final RandomSource random;
    private final BlockPos center;
    private final Direction along;
    private final LinkedHashSet<BlockPos> stones = new LinkedHashSet<>();

    private Outcrop(WorldGenLevel level, BlockPos center, RandomSource random) {
        this.level = level;
        this.center = center;
        this.random = random;
        along = Direction.Plane.HORIZONTAL.getRandomDirection(random);
    }

    static boolean place(WorldGenLevel level, BlockPos center, RandomSource random, boolean arch) {
        var rock = new Outcrop(level,center,random);
        if (arch ? !rock.arch() : !rock.boulder()) return false;
        // Nothing is committed until both feet and the entire span fit.
        for (var p : rock.stones)
            level.setBlock(p,SoulBlocks.SANDSTONE.defaultBlockState(),Block.UPDATE_CLIENTS);
        for (var p : rock.stones) {
            if (level.getBlockState(p.above()).is(Blocks.AIR) && random.nextInt(3)==0)
                SoulBlocks.SHROOM.plant(level,p.above(),false);
        }
        return true;
    }

    private BlockPos at(int x, int z) {
        return center.relative(along,x).relative(along.getClockWise(),z);
    }

    private boolean clear(BlockPos pos) {
        return level.ensureCanWrite(pos) && level.getBlockState(pos).is(Blocks.AIR);
    }

    // Sink each supporting column separately so feet can straddle ledges.
    private boolean foot(int x, int z, int height) {
        var base = at(x,z);
        int low = Math.min(height,2);
        while (low >= -2 && clear(base.above(low))) low--;
        if (low < -2 || low >= height) return false;
        var floor = level.getBlockState(base.above(low));
        if (!floor.is(Blocks.SOUL_SAND) && !floor.is(SoulBlocks.SANDSTONE)) return false;
        for (int y=low+1; y<=height; y++) if (!clear(base.above(y))) return false;
        for (int y=low+1; y<=height; y++) stones.add(base.above(y));
        return true;
    }

    private boolean arch() {
        int left = 3+random.nextInt(3), right = 3+random.nextInt(3);
        int crown = 4+random.nextInt(3);
        int peak = random.nextInt(3)-1;
        int previous = crown;
        for (int x=-left; x<=right; x++) {
            int side = x < peak ? left+peak : right-peak;
            double u = (x-peak)/(double)side;
            int top = crown + 1 - (int)Math.round(u*u*2.3);
            int low = Math.min(previous, top-1);
            previous = top;
            if (x==-left || x==right) {
                if (!foot(x,0,top)) return false;
                int sign = Integer.signum(x);
                foot(x+sign,0,top-1);
                for (int z : new int[]{-1,1}) {
                    foot(x,z,top-random.nextInt(3));
                    if (random.nextBoolean()) foot(x+sign,z,1+random.nextInt(2));
                }
                rubble(x,sign);
            } else {
                if (Math.abs(x)>1 && low>3 && random.nextInt(3)==0) low--;
                for (int y=low; y<=top; y++) {
                    var p = at(x,0).above(y);
                    if (!clear(p)) return false;
                    stones.add(p);
                    for (int z : new int[]{-1,1}) {
                        var lip = at(x,z).above(y);
                        if (random.nextInt(4)==0 && clear(lip)) stones.add(lip);
                    }
                }
                if (!clear(at(x,0).above()) || !clear(at(x,0).above(2))) return false;
            }
        }
        return true;
    }

    private void rubble(int x, int sign) {
        for (int i=0; i<5; i++) {
            int z = random.nextInt(7)-3;
            foot(x+sign*random.nextInt(4),z,random.nextInt(4)==0 ? 2 : 1);
        }
    }

    private boolean boulder() {
        int height = 2+random.nextInt(3), radius = 2+random.nextInt(2);
        if (!foot(0,0,height)) return false;
        for (int x=-radius; x<=radius; x++) for (int z=-2; z<=2; z++) {
            if (x==0 && z==0) continue;
            int h = height - (int)(0.8*Math.sqrt(x*x+z*z*1.6)) - random.nextInt(2);
            if (h>0) foot(x,z,h);
        }
        if (stones.size() < 6) return false;
        rubble(radius,1);
        rubble(-radius,-1);
        return true;
    }
}
