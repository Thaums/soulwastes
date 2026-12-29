package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** A bell gives a location, never a target. Plan a flight through loaded air
 * a few nodes per tick, then sweep the area until the investigation expires. */
public final class RipperAlarm {
    private static final int RANGE = 40;
    private final BlockPos bell;
    private final ArrayDeque<Vec3> path = new ArrayDeque<>();
    private Search search;
    private Vec3 center;
    private int travel = 600, remaining, pause;

    public static boolean isAlarm(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(SoulBlocks.CHISELED);
    }

    public static void ring(ServerLevel level, BlockPos pos) {
        if (!isAlarm(level,pos)) return;
        for (var mob : level.getEntitiesOfClass(Ripper.class,new AABB(pos).inflate(RANGE)))
            if (mob.isAlive() && mob.distanceToSqr(Vec3.atCenterOf(pos))<=RANGE*RANGE) mob.hear(pos);
    }

    RipperAlarm(BlockPos bell, Ripper mob) {
        this.bell = bell.immutable();
        search = new Search(mob.blockPosition());
        remaining = 400+mob.getRandom().nextInt(401);
    }

    boolean tick(ServerLevel level, Ripper mob) {
        if (center==null && --travel<=0) return false;
        if (search!=null) {
            mob.brake();
            if (!search.advance(level,mob)) return false;
            if (path.isEmpty()) return true;
            search = null;
        }
        if (center!=null && --remaining<=0) return false;
        while (!path.isEmpty() && mob.position().distanceToSqr(path.getFirst())<0.08) path.removeFirst();
        if (!path.isEmpty()) {
            mob.glide(path.getFirst(),center==null ? 0.21 : 0.12);
            return true;
        }
        mob.brake();
        if (center==null) center = mob.position();
        if (pause-- > 0) return true;
        pause = 15+mob.getRandom().nextInt(26);
        var random = mob.getRandom();
        for (int i=0; i<10; i++) {
            var aim = center.add(random.nextInt(11)-5,random.nextInt(3)-1,random.nextInt(11)-5);
            if (aim.distanceToSqr(mob.position())<2) continue;
            var sweep = mob.getBoundingBox().expandTowards(aim.subtract(mob.position()));
            if (clear(level,mob,sweep)) {
                path.add(aim);
                break;
            }
        }
        return true;
    }

    private static boolean clear(ServerLevel level, Ripper mob, AABB box) {
        // Don't cause synchronous chunk loads at the edge of the simulation.
        return level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)) && level.noCollision(mob,box);
    }

    private record Step(BlockPos pos, Step parent, int steps, int score) {}

    private final class Search {
        private final PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingInt(Step::score));
        private final Set<BlockPos> seen = new HashSet<>();
        private final BlockPos start;

        Search(BlockPos start) {
            this.start = start;
            open.add(new Step(start,null,0,0));
            seen.add(start);
        }

        boolean advance(ServerLevel level, Ripper mob) {
            for (int i=0; i<40; i++) {
                if (open.isEmpty() || seen.size()>6000) return false;
                var step = open.remove();
                var p = step.pos();
                if (p.distSqr(bell)<=6 && Math.abs(p.getY()-bell.getY())<=1 && canReachBell(level,mob,p)) {
                    // Keep corners and both lips of a shaft, skip collinear nodes.
                    BlockPos last = null;
                    for (var s=step; s!=null; s=s.parent()) {
                        if (last==null || s.parent()==null ||
                                !last.subtract(s.pos()).equals(s.pos().subtract(s.parent().pos())))
                            path.addFirst(Vec3.atBottomCenterOf(s.pos()));
                        last = s.pos();
                    }
                    return true;
                }
                if (step.steps()>=80) continue;
                for (var dir : Direction.values()) {
                    var next = p.relative(dir);
                    if (Math.abs(next.getY()-start.getY())>24 || !seen.add(next)) continue;
                    var at = Vec3.atBottomCenterOf(next);
                    if (!clear(level,mob,mob.getBoundingBox().move(at.subtract(mob.position())))) continue;
                    int n = step.steps()+1;
                    open.add(new Step(next,step,n,n+next.distManhattan(bell)));
                }
            }
            return true;
        }

        private boolean canReachBell(ServerLevel level, Ripper mob, BlockPos p) {
            // Do not start searching on the wrong side of a thin partition.
            if (!level.hasChunksAt(p,bell)) return false;
            var hit = level.clip(new ClipContext(Vec3.atCenterOf(p),Vec3.atCenterOf(bell),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
            return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(bell);
        }
    }
}
