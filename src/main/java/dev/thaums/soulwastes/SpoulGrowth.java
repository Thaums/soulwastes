package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

import static dev.thaums.soulwastes.SoulBlocks.*;

/** Assemble the complete fungus in memory. Failed attempts never leave stumps,
 * overwrite a neighboring build, or consume a bottled soul. */
final class SpoulGrowth {
    private final LevelAccessor level;
    private final RandomSource random;
    private final boolean wild;
    private final Map<BlockPos,BlockState> plan = new LinkedHashMap<>();
    private final List<Brim> brims = new ArrayList<>();

    private record Brim(List<BlockPos> edges, int lights) {}

    private SpoulGrowth(LevelAccessor level, RandomSource random, boolean wild) {
        this.level = level;
        this.random = random;
        this.wild = wild;
    }

    static boolean tree(LevelAccessor level, BlockPos root, RandomSource random, boolean wild) {
        var fungus = new SpoulGrowth(level,random,wild);
        return fungus.grow(root) && fungus.build();
    }

    static boolean shelf(LevelAccessor level, BlockPos anchor, Direction outward, RandomSource random) {
        var fungus = new SpoulGrowth(level,random,true);
        var foot = anchor.relative(outward);
        if (!fungus.free(foot)) return false;
        fungus.stem(foot, outward);
        return fungus.cap(foot.relative(outward), 2, outward, false) && fungus.build();
    }

    private boolean free(BlockPos pos) {
        if (plan.containsKey(pos) || pos.getY() > level.getMaxY() || pos.getY() < level.getMinY()) return false;
        // Air carved for crypts and stairwells is deliberately off limits.
        return wild ? level.getBlockState(pos).is(Blocks.AIR) : level.isEmptyBlock(pos);
    }

    private void stem(BlockPos pos, Direction dir) {
        plan.put(pos, STEM.defaultBlockState().setValue(RotatedPillarBlock.AXIS, dir.getAxis()));
    }

    private boolean grow(BlockPos root) {
        // Cultivated giants stay inside their original 7x7x8 growing space.
        int height = wild ? 5 + random.nextInt(9) : 5 + random.nextInt(2);
        int bend = wild ? 1 + random.nextInt(3) : 3;
        var dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        var spine = new ArrayList<BlockPos>();
        var at = root;
        for (int y=0; y<height; y++) {
            if (!free(at) && (wild || y>1 || !level.getBlockState(at).is(SHROOM))) return false;
            stem(at,Direction.UP);
            if (y == bend && free(at.relative(dir))) {
                // Overlap the two uprights at the elbow. Some lean twice the
                // same way, others double back to form a long S-shaped stem.
                at = at.relative(dir);
                stem(at,Direction.UP);
                if (wild && random.nextBoolean() && free(at.below())) stem(at.below(),Direction.UP);
                bend += 3 + random.nextInt(3);
                if (wild) dir = switch (random.nextInt(4)) {
                    case 0 -> dir.getClockWise();
                    case 1 -> dir.getCounterClockWise();
                    case 2 -> dir.getOpposite();
                    default -> dir;
                };
            }
            spine.add(at);
            at = at.above();
        }

        int radius = wild && height >= 8 && random.nextInt(3)!=0 ? 3 : 2;
        if (!cap(at, radius, dir, true)) return false;
        if (!wild) return true;

        // Step around the trunk, leaving several clear blocks between tiers.
        dir = dir.getOpposite();
        for (int y=height-4-random.nextInt(2); y>=3; y-=4+random.nextInt(2)) {
            var fork = spine.get(y);
            for (int attempt=0; attempt<4; attempt++,dir=dir.getClockWise()) {
                var arm = fork.relative(dir);
                if (!free(arm) || !free(arm.relative(dir))) continue;
                stem(arm,Direction.UP);
                if (cap(arm.relative(dir), random.nextInt(4)==0 ? 1 : 2, dir, false)) {
                    if (free(arm.below())) stem(arm.below(),Direction.UP);
                    break;
                }
                plan.remove(arm);
            }
            dir = random.nextBoolean() ? dir.getOpposite() : dir.getClockWise();
        }
        return true;
    }

    // Grow a broad, offset fan with a high shoulder on one side and a
    // descending lip on the other. Fill from the attachment so walls can
    // crop a shelf without leaving detached islands on the far side.
    private boolean cap(BlockPos center, int r, Direction outward, boolean crown) {
        if (!free(center)) return false;
        var across = random.nextBoolean() ? outward.getClockWise() : outward.getCounterClockWise();
        double width = r + 0.15 + random.nextDouble()*0.35;
        double depth = crown ? r - random.nextDouble()*0.65 : 0.8 + r*0.48;
        double offset = crown ? 0.25 + random.nextDouble()*0.6 : 0.35;
        boolean droop = wild && r>=2 && random.nextInt(3)!=0;
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var brim = new ArrayList<BlockPos>();
        queue.add(center);
        while (!queue.isEmpty()) {
            var p = queue.remove();
            if (!seen.add(p) || !free(p)) continue;
            int u = distanceAlong(center,p,outward), v = distanceAlong(center,p,across);
            if (Math.abs(u)>r || Math.abs(v)>r || (!crown && u < -1)) continue;
            // Bow the rim back at its ends, with a longer lobe to one side.
            double x = (u-offset + 0.14*v*v)/depth, z = (v-0.32)/width;
            // A cultivated crown always has a full 3x3 core in open space,
            // even when the randomly chosen fan is narrow and far off-centre.
            boolean core = !wild && Math.abs(u)<=1 && Math.abs(v)<=1;
            if (!core && x*x + z*z > 0.91 + random.nextDouble()*0.31) continue;
            brim.add(p);
            for (var step : Direction.Plane.HORIZONTAL) queue.add(p.relative(step));
        }
        if (brim.size() < (crown ? 8 : 3)) return false;
        for (var p : brim) plan.put(p, CAP.defaultBlockState());

        var edges = new ArrayList<BlockPos>();
        for (var p : brim) {
            int u = distanceAlong(center,p,outward), v = distanceAlong(center,p,across);
            boolean edge = false;
            for (var d : Direction.Plane.HORIZONTAL) {
                if (!plan.containsKey(p.relative(d))) { edge = true; break; }
            }
            var top = p;
            var bottom = p;
            if (u*u + (v+1)*v <= (crown ? (r-1)*(r-1) : 0) && free(p.above())) {
                top = p.above();
                plan.put(top,CAP.defaultBlockState());
            } else if (droop && edge && v>0 && u>=0 && free(p.below())) {
                bottom = p.below();
                plan.put(bottom,CAP.defaultBlockState());
            }
            if (wild && random.nextInt(5)==0 && free(top.above()))
                plan.put(top.above(),SHROOM.defaultBlockState());
            if (edge && free(bottom.below())) edges.add(bottom);
        }
        int lights = crown ? (wild ? 1 + random.nextInt(r) : 1) : (random.nextInt(4)==0 ? 0 : 1);
        brims.add(new Brim(edges,lights));
        return true;
    }

    private static int distanceAlong(BlockPos origin, BlockPos pos, Direction dir) {
        return (pos.getX()-origin.getX())*dir.getStepX() + (pos.getZ()-origin.getZ())*dir.getStepZ();
    }

    // Decorate only after the whole silhouette is known. Give the longest
    // drops clear air beneath them and keep neighbouring lights apart.
    private boolean hang(Brim brim) {
        var edges = brim.edges();
        if (edges.isEmpty()) return wild;
        int start = random.nextInt(edges.size());
        var lights = new ArrayList<BlockPos>();
        for (int i=0; i<edges.size() && lights.size()<brim.lights(); i++) {
            var p = edges.get((start+i)%edges.size());
            if (!free(p.below()) || lights.stream().anyMatch(q -> p.distSqr(q)<9)) continue;
            int length = 1;
            if (wild) {
                if (!free(p.below(2)) || !free(p.below(3))) continue;
                length = random.nextInt(6)==0 && free(p.below(4)) ? 3 : 2;
            }
            if (length>=2) plan.put(p.below(),SpoulVine.link());
            if (length==3) plan.put(p.below(2),SpoulVine.extension());
            plan.put(p.below(length),VINE.defaultBlockState().setValue(SpoulVine.FRUIT,2));
            lights.add(p);
        }
        for (var p : edges) {
            boolean near = lights.stream().anyMatch(q -> p.distSqr(q)<=2);
            if (free(p.below()) && random.nextInt(near ? 4 : 10)==0)
                plan.put(p.below(),VINE.defaultBlockState());
        }
        return wild || !lights.isEmpty();
    }

    private boolean build() {
        for (var brim : brims) if (!hang(brim)) return false;
        plan.forEach((p,state) -> level.setBlock(p,state,Block.UPDATE_CLIENTS));
        return true;
    }
}
