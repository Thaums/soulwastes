package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/** A sandstone bed, shaped in local coordinates along and across the outcrop.
 * Only commit a shape once its supports and all load-bearing blocks fit. */
final class Outcrop {
    enum Shape { ARCH, BOULDER, PEDESTAL }

    private final WorldGenLevel level;
    private final RandomSource random;
    private final BlockPos center;
    private final Direction along;
    private final Map<BlockPos,BlockState> stones = new LinkedHashMap<>();

    private Outcrop(WorldGenLevel level, BlockPos center, RandomSource random) {
        this.level = level;
        this.center = center;
        this.random = random;
        along = Direction.Plane.HORIZONTAL.getRandomDirection(random);
    }

    static boolean place(WorldGenLevel level, BlockPos center, RandomSource random, Shape shape) {
        var rock = new Outcrop(level,center,random);
        boolean fits = switch (shape) {
            case ARCH -> rock.arch();
            case BOULDER -> rock.boulder();
            case PEDESTAL -> rock.pedestal();
        };
        if (!fits) return false;
        rock.stones.forEach((p,state) -> level.setBlock(p,state,Block.UPDATE_CLIENTS));
        rock.decorate(shape);
        return true;
    }

    private BlockPos at(int x, int z) {
        return center.relative(along,x).relative(along.getClockWise(),z);
    }

    private boolean clear(BlockPos pos) {
        return pos.getY()>=level.getMinY() && pos.getY()<=level.getMaxY()
                && level.ensureCanWrite(pos) && level.getBlockState(pos).is(Blocks.AIR);
    }

    private boolean add(BlockPos pos) {
        if (!clear(pos)) return false;
        stones.put(pos,SoulBlocks.SANDSTONE.defaultBlockState());
        return true;
    }

    // Find real ground independently for each column. A cliff, lava, a ruin
    // or a deep pit can crop the apron but cannot replace a required foot.
    private boolean foot(int x, int z, int height) {
        var base = at(x,z);
        int low = Math.min(height,2);
        while (low>=-3 && clear(base.above(low))) low--;
        if (low < -3 || low >= height || !level.ensureCanWrite(base.above(low))) return false;
        var floor = level.getBlockState(base.above(low));
        if (!floor.is(Blocks.SOUL_SAND) && !floor.is(SoulBlocks.SANDSTONE)) return false;
        for (int y=low+1; y<=height; y++) if (!clear(base.above(y))) return false;
        for (int y=low+1; y<=height; y++) stones.put(base.above(y),SoulBlocks.SANDSTONE.defaultBlockState());
        return true;
    }

    private boolean arch() {
        int left = 3+random.nextInt(3), right = 3+random.nextInt(3);
        int crown = 5+random.nextInt(3), peak = random.nextInt(3)-1;
        int lip = random.nextBoolean() ? 1 : -1;
        // The passage must be usable from both sides, even on a terrace.
        for (int x=-1; x<=1; x++) for (int z=-1; z<=1; z++) {
            var p = at(x,z);
            if (!clear(p.above()) || !clear(p.above(2))) return false;
        }

        for (int x=-left; x<=right; x++) {
            int width = x<peak ? left+peak : right-peak;
            double t = Math.abs(x-peak)/(double)width;
            int top = crown - (int)Math.round(t*t*2.35);
            int edge = Math.min(x+left,right-x);
            int side = x < peak ? -1 : 1;
            int front = x < peak ? lip : -lip;
            if (edge==0) {
                if (!foot(x,0,top)) return false;
                foot(x+side,0,top-1);
                foot(x,front,top);
                foot(x,-front,top-1-random.nextInt(2));
                foot(x+side,front,1+random.nextInt(2));
                // The lower courses flare into a talus slope. Keep the
                // centre open and bias the wider landing towards one bank.
                skirt(x,0,side==lip ? 3 : 2,2,true);
                continue;
            }

            // Overlap successive courses. The forward lip changes banks
            // across the span instead of tracing a second parallel arch.
            int bottom = top - (edge==1 ? 2 : 1);
            if (Math.abs(x)<=1) bottom = Math.max(3,bottom);
            for (int y=bottom; y<=top; y++) {
                if (!add(at(x,0).above(y))) return false;
                if (y==top || edge<=2) add(at(x,front).above(y));
            }
            if (edge==1 || x==peak) add(at(x,-front).above(top));
            if (edge==1 && Math.abs(x)>1 && random.nextBoolean()) foot(x,0,bottom);
        }
        return true;
    }

    // Low, adjoining shelves with flattened tops and chipped-out edges.
    private void skirt(int x, int z, int radius, int height, boolean bank) {
        int skew = random.nextBoolean() ? 1 : -1;
        for (int u=-radius; u<=radius; u++) for (int v=-radius; v<=radius; v++) {
            if (bank && Math.abs(x+u)<=1) continue;
            double d = Math.sqrt(u*u + 1.45*v*v + 0.65*skew*u*v);
            if (d>radius+0.45-random.nextDouble()*0.7) continue;
            int h = d<radius*0.57 ? height : 1;
            if (!foot(x+u,z+v,h)) continue;
            if (d>radius-0.6 && random.nextInt(3)==0) {
                var p = at(x+u,z+v).above(h);
                if (!stones.containsKey(p.above())) stones.put(p,SoulBlocks.SLAB.defaultBlockState());
            }
        }
    }

    private boolean boulder() {
        int height = 2+random.nextInt(2);
        if (!foot(0,0,height)) return false;
        skirt(0,0,2+random.nextInt(2),height,false);
        skirt(2,random.nextBoolean() ? 1 : -1,2,height-1,false);
        return stones.size()>=9;
    }

    private boolean pedestal() {
        int neck = 4+random.nextInt(2);
        if (!foot(0,0,neck)) return false;
        skirt(0,0,3,2,false);
        foot(-1,0,neck-1);
        // A narrow eroded neck holds an off-centre, mostly flat capstone.
        // Attach the two projecting arms one block at a time.
        if (!add(at(0,0).above(neck+1))) return false;
        for (int side : new int[]{-1,1}) {
            int reach = side==1 ? 2+random.nextInt(2) : 1+random.nextInt(2);
            for (int i=1; i<=reach; i++) {
                var p = at(side*i,0).above(neck+1);
                if (!add(p)) return false;
                if (i==1) add(p.below());
                if (i<reach || random.nextBoolean()) add(at(side*i,side).above(neck+1));
            }
            add(at(0,side).above(neck+1));
        }
        add(at(0,0).above(neck+2));
        return true;
    }

    private void decorate(Shape shape) {
        for (var entry : stones.entrySet()) {
            if (!entry.getValue().is(SoulBlocks.SANDSTONE)) continue;
            var p = entry.getKey();
            if (clear(p.above()) && random.nextInt(3)==0)
                SoulBlocks.SHROOM.plant(level,p.above(),false);
            if (p.getY()>=center.getY()+4 && clear(p.below()) && clear(p.below(2))
                    && random.nextInt(shape==Shape.PEDESTAL ? 3 : 7)==0 && Math.abs(p.getX()-center.getX())+Math.abs(p.getZ()-center.getZ())>1)
                level.setBlock(p.below(),SoulBlocks.VINE.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
    }
}
