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
        // Keep cultivated giants inside their original 7x7x8 growing space.
        int height = wild ? 5 + random.nextInt(9) : 5 + random.nextInt(2);
        int bend = wild ? 2 + random.nextInt(2) : 3;
        var dir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        var spine = new ArrayList<BlockPos>();
        var at = root;
        for (int y=0; y<height; y++) {
            if (!free(at) && (wild || y>1 || !level.getBlockState(at).is(SHROOM))) return false;
            stem(at,Direction.UP);
            if (y == bend) {
                var next = at.relative(dir);
                if (free(next)) {
                    stem(next,dir);
                    at = next;
                }
                bend += 2 + random.nextInt(3);
                dir = random.nextBoolean() ? dir.getClockWise() : dir.getCounterClockWise();
            }
            spine.add(at);
            at = at.above();
        }
        if (!cap(at, wild && height >= 8 && random.nextBoolean() ? 3 : 2, null, true)) return false;
        if (!wild) return true;

        // Stagger side branches around the stem, leaving space for hanging fruit.
        for (int y=height-3-random.nextInt(2); y>=2; y-=3+random.nextInt(2)) {
            var fork = spine.get(y);
            for (int attempt=0; attempt<4; attempt++) {
                dir = dir.getClockWise();
                var arm = fork.relative(dir);
                if (!free(arm) || !free(arm.relative(dir))) continue;
                stem(arm,dir);
                if (cap(arm.relative(dir), random.nextInt(3)==0 ? 1 : 2, dir, false)) break;
                plan.remove(arm);
            }
            dir = dir.getClockWise();
        }
        return true;
    }

    // A biased ellipse clipped against the cliff. Flood out from the attachment
    // so a rock cutting across the brim can never leave a floating fragment.
    private boolean cap(BlockPos center, int r, Direction outward, boolean crown) {
        if (!free(center)) return false;
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var brim = new ArrayList<BlockPos>();
        double aspect = 0.80 + random.nextDouble()*0.5;
        queue.add(center);
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            if (!seen.add(pos) || !free(pos)) continue;
            int x = pos.getX()-center.getX(), z = pos.getZ()-center.getZ();
            if (Math.abs(x)>r || Math.abs(z)>r) continue;
            int forward = outward == null ? 0 : outward.getStepX()*x + outward.getStepZ()*z;
            if (forward < -1) continue;
            double d = x*x*aspect + z*z/aspect;
            if (d > r*r + 0.3 + (random.nextDouble()-0.5)*r*1.45) continue;
            brim.add(pos);
            for (var step : Direction.Plane.HORIZONTAL) queue.add(pos.relative(step));
        }
        if (brim.size() < (crown ? 8 : 3)) return false;
        for (var p : brim) plan.put(p, CAP.defaultBlockState());
        var fringe = new ArrayList<BlockPos>();
        for (var p : brim) {
            var top = p;
            if (p.distSqr(center) <= (r-1)*(r-1) + random.nextInt(2) && free(p.above())) {
                top = p.above();
                plan.put(top, CAP.defaultBlockState());
            }
            if (wild && free(top.above()) && random.nextInt(4)==0)
                plan.put(top.above(),SHROOM.defaultBlockState());
            if (p.distSqr(center) >= (r-1)*(r-1) && free(p.below())) fringe.add(p);
        }
        if (fringe.isEmpty()) return !crown || wild;
        int fruits = crown ? (wild && random.nextBoolean() ? 2 : 1) : (random.nextInt(3)==0 ? 0 : 1);
        int start = random.nextInt(fringe.size());
        BlockPos last = null;
        for (int i=0; i<fringe.size(); i++) {
            var p = fringe.get((start+i)%fringe.size());
            if (last != null && last.distSqr(p)<5) continue;
            if (fruits <= 0) {
                if (random.nextInt(7)==0) plan.put(p.below(),VINE.defaultBlockState());
                continue;
            }
            int length = wild ? 2 + (random.nextInt(6)==0 ? 1 : 0) : 1;
            while (length>1 && (!free(p.below(length)) || !free(p.below(2)) || !free(p.below(length+1)))) length--;
            if (wild && !free(p.below(length+1))) continue;
            for (int j=1; j<length; j++) plan.put(p.below(j),SpoulVine.link());
            plan.put(p.below(length), VINE.defaultBlockState().setValue(SpoulVine.FRUIT,2));
            last = p;
            fruits--;
        }
        return true;
    }

    private boolean build() {
        // All stems and cap segments precede their dependants in insertion order.
        plan.forEach((p,state) -> level.setBlock(p,state,Block.UPDATE_CLIENTS));
        return true;
    }
}
