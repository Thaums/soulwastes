package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.thaums.soulwastes.RipperSteering.clear;

/** A sound gives a location, never a target. Plan a flight through loaded air
 * a few nodes per tick, then sweep the area until the investigation expires. */
public final class RipperAlarm {
    // In increasing priority. A distant summons can cross several shafts,
    // but spends the same per-tick search budget as an ordinary bell.
    enum Kind {
        NOISE(240,900,42), BELL(240,900,42), ALARM(900,6000,150), THEFT(360,3000,80), BROOD(3600,54000,540);
        final int travel, nodes, steps;
        Kind(int travel,int nodes,int steps) {
            this.travel=travel;
            this.nodes=nodes;
            this.steps=steps;
        }
    }
    final Kind kind;
    final BlockPos source;
    // Shared only by responders to this ring. Reserve destinations, never the
    // route through a doorway that both flyers may have to use.
    static final class Group {
        private final BlockPos heart, gate;
        Group() { this(null,null); }
        Group(BlockPos heart, BlockPos gate) { this.heart=heart; this.gate=gate; }

        // The royal ward has one opening. Outside the sanctum, estimate the
        // detour around its walls instead of searching directly through them.
        // The normal collision checks still decide which cells can be flown.
        int distance(BlockPos p, BlockPos source) {
            if (gate==null || heart==null) return p.distManhattan(source);
            int x=p.getX()-heart.getX(), z=p.getZ()-heart.getZ();
            int wall=QueenWing.SPAN+QueenWing.RADIUS;
            if (Math.max(Math.abs(x),Math.abs(z))<=wall) return p.distManhattan(source);
            int gx=gate.getX()-heart.getX(), gz=gate.getZ()-heart.getZ();
            boolean eastWest=Math.abs(gx)>Math.abs(gz);
            int toward=eastWest ? x*Integer.signum(gx) : z*Integer.signum(gz);
            int across=Math.abs(eastWest ? z : x);
            int around=toward<0 ? 2*Math.max(0,CryptMaze.INNER-across) : 0;
            return p.distManhattan(gate)+around+gate.distManhattan(source);
        }

        final Map<Integer,AABB> stations = new HashMap<>();
        // Responders can finish at different times. Leave each sentry a
        // landing space even while the other is still searching the vault.
        final Map<Integer,AABB> posts = new HashMap<>();
    }
    final Group group;
    private final ArrayDeque<Vec3> path = new ArrayDeque<>();
    private Search search;
    private Vec3 center;
    private int travel, remaining, pause;
    private int stalled, retries;
    private double closest = Double.POSITIVE_INFINITY;

    public static boolean isAlarm(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(SoulBlocks.CHISELED);
    }

    public static void ring(ServerLevel level, BlockPos pos) {
        boolean alarm = isAlarm(level,pos);
        var source = alarm ? crossing(level,pos) : pos;
        var group = new Group();
        for (var mob : level.getEntitiesOfClass(Ripper.class,new AABB(pos).inflate(alarm ? 80 : 48))) {
            if (mob instanceof Regent regent) {
                regent.bell(pos,source,group);
                continue;
            }
            int range = !alarm ? 24 : mob.patrolling() ? 80 : 40;
            double distance=mob.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance<=Ripper.STUN_RADIUS*Ripper.STUN_RADIUS) mob.closeBell();
            if (distance<=range*range) mob.hear(source,alarm ? Kind.ALARM : Kind.BELL,group);
        }
    }

    // A wired bell sits in a wall recess three blocks off the aisle.
    // The guard's hitbox fits over the string but cannot see into that recess.
    private static BlockPos crossing(ServerLevel level, BlockPos bell) {
        for (var dir : Direction.Plane.HORIZONTAL) {
            var hook = bell.below().relative(dir);
            if (!level.hasChunkAt(hook)) continue;
            var state = level.getBlockState(hook);
            if (state.is(Blocks.TRIPWIRE_HOOK) && state.getValue(TripWireHookBlock.FACING)==dir)
                return hook.relative(dir,2);
        }
        return bell;
    }

    RipperAlarm(BlockPos source, Kind kind, Ripper mob, Group group) {
        this.source = source.immutable();
        this.kind = kind;
        this.group = group;
        search = new Search(mob.blockPosition());
        travel = kind.travel;
        remaining = switch (kind) {
            case NOISE -> 80;
            case BELL -> 160;
            case THEFT -> 140;
            case BROOD -> 420;
            case ALARM -> 400+mob.getRandom().nextInt(401);
        };
    }

    boolean arrived() { return center!=null; }

    // Losing sight of an intruder on the way to a bell must not cancel
    // the alarm. Restart from the end of the chase, keeping the time limit.
    boolean defer(Ripper mob) {
        if (kind==Kind.NOISE || arrived() || --travel<=0) return false;
        if (search!=null || !path.isEmpty()) {
            release(mob);
            search = null;
            path.clear();
            closest = Double.POSITIVE_INFINITY;
        }
        return true;
    }

    void release(Ripper mob) { group.stations.remove(mob.getId()); }

    private static boolean claimed(Map<Integer,AABB> spaces, Ripper mob, AABB box) {
        for (var entry : spaces.entrySet())
            if (entry.getKey()!=mob.getId() && entry.getValue().intersects(box)) return true;
        return false;
    }

    private boolean reserve(ServerLevel level, Ripper mob, AABB box) {
        if (claimed(group.stations,mob,box) || claimed(group.posts,mob,box)) return false;
        if (crowded(level,mob,box) || !clear(level,mob,box)) return false;
        group.stations.put(mob.getId(),box);
        return true;
    }

    private static boolean crowded(ServerLevel level, Ripper mob, AABB box) {
        return !level.getEntitiesOfClass(Ripper.class,box,r -> r!=mob && r.isAlive()).isEmpty();
    }

    // On a shared approach let the leading flyer clear the next corner.
    // Ignore stationary and oncoming guards so narrow passages can't deadlock.
    private boolean following(ServerLevel level, Ripper mob, Vec3 goal) {
        if (group.stations.size()<2) return false;
        var forward = goal.subtract(mob.position()).normalize();
        for (var other : level.getEntitiesOfClass(Ripper.class,mob.getBoundingBox().inflate(0.3))) {
            if (other==mob || !group.stations.containsKey(other.getId()) || other.getDeltaMovement().dot(forward)<0.04) continue;
            double lead = other.position().subtract(mob.position()).dot(forward);
            if (lead>0.05 || Math.abs(lead)<=0.05 && other.getId()<mob.getId()) return true;
        }
        return false;
    }

    boolean tick(ServerLevel level, Ripper mob) {
        if (center==null && --travel<=0) return false;
        if (center==null && search==null && path.isEmpty()) search = new Search(mob.blockPosition());
        if (search!=null) {
            mob.brake();
            if (!search.advance(level,mob)) return false;
            if (path.isEmpty()) return true;
            search = null;
        }
        if (center!=null && --remaining<=0) return false;
        while (!path.isEmpty() && mob.position().distanceToSqr(path.getFirst())<0.08) {
            path.removeFirst();
            closest = Double.POSITIVE_INFINITY;
        }
        if (!path.isEmpty()) {
            double distance = mob.position().distanceTo(path.getFirst());
            if (distance<closest-0.15) {
                closest = distance;
                stalled = 0;
            } else if (++stalled>=35) {
                // A moving obstacle or a clipped corner can invalidate a waypoint.
                // Drop a bad sweep, or replan the approach within the travel budget.
                path.clear();
                mob.brake();
                closest = Double.POSITIVE_INFINITY;
                pause = 0;
                if (center==null) {
                    if (++retries>2) return false;
                    release(mob);
                    search = new Search(mob.blockPosition());
                }
                return true;
            }
            if (following(level,mob,path.getFirst())) mob.brake();
            else mob.glide(path.getFirst(),center==null ? 0.21 : 0.12);
            return true;
        }
        mob.brake();
        if (center==null) center = mob.position();
        group.stations.put(mob.getId(),mob.getBoundingBox());
        boolean overlap = crowded(level,mob,mob.getBoundingBox()) || claimed(group.posts,mob,mob.getBoundingBox());
        if (pause-- > 0 && !overlap) return true;
        pause = 5;
        var random = mob.getRandom();
        for (int i=0; i<10; i++) {
            var aim = center.add(random.nextInt(11)-5,random.nextInt(3)-1,random.nextInt(11)-5);
            if (aim.distanceToSqr(mob.position())<2) continue;
            var delta = aim.subtract(mob.position());
            var sweep = mob.getBoundingBox().expandTowards(delta);
            // Reserve a sweep until arrival. An already overlapping pair must
            // be allowed to fly apart, so only reserve its landing spaces.
            if (overlap ? clear(level,mob,sweep) && reserve(level,mob,mob.getBoundingBox().move(delta))
                    : reserve(level,mob,sweep)) {
                path.add(aim);
                pause = 15+random.nextInt(26);
                break;
            }
        }
        return true;
    }

    // A Ripper is 2.5 blocks high. Centre the flight in a three-high
    // passage so a little vertical drift cannot catch the next floor lip.
    private Vec3 waypoint(BlockPos p) {
        return Vec3.atBottomCenterOf(p).add(0,kind==Kind.BROOD ? .25 : 0,0);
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
                if (open.isEmpty() || seen.size()>kind.nodes) return false;
                var step = open.remove();
                var p = step.pos();
                // Keep bell approaches at the bell's height. A higher landing
                // puts vault guards in the same space above the chest.
                if (p.distSqr(source)<=(kind==Kind.BROOD ? 32 : group.stations.isEmpty() ? 6 : 12)
                        && Math.abs(p.getY()-source.getY())<=(kind==Kind.BROOD ? 4 : kind==Kind.NOISE ? 2 : 1)
                        && canReachSource(level,mob,p) && reserve(level,mob,mob.getBoundingBox()
                                .move(waypoint(p).subtract(mob.position())))) {
                    // Keep corners and both lips of a shaft, skip collinear nodes.
                    BlockPos last = null;
                    for (var s=step; s!=null; s=s.parent()) {
                        if (last==null || s.parent()==null ||
                                !last.subtract(s.pos()).equals(s.pos().subtract(s.parent().pos())))
                            path.addFirst(waypoint(s.pos()));
                        last = s.pos();
                    }
                    return true;
                }
                if (step.steps()>=kind.steps) continue;
                for (var dir : Direction.values()) {
                    var next = p.relative(dir);
                    if (Math.abs(next.getY()-start.getY())>24 || !seen.add(next)) continue;
                    var at = waypoint(next);
                    if (!clear(level,mob,mob.getBoundingBox().move(at.subtract(mob.position())))) continue;
                    int n = step.steps()+1;
                    int estimate=kind==Kind.BROOD ? (group.gate==null ? 2 : 4)*group.distance(next,source)
                            : next.distManhattan(source);
                    open.add(new Step(next,step,n,n+estimate));
                }
            }
            return true;
        }

        private boolean canReachSource(ServerLevel level, Ripper mob, BlockPos p) {
            // Do not start searching on the wrong side of a thin partition.
            if (!level.hasChunksAt(p,source)) return false;
            var hit = level.clip(new ClipContext(Vec3.atCenterOf(p),Vec3.atCenterOf(source),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
            return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(source);
        }
    }
}
