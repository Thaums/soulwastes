package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.List;

/** Vault sentries hold one post. Older patrols reverse and new patrols make a circuit. */
final class GuardPatrol {
    private static final double SPEED = 0.115;
    private List<BlockPos> route;
    private int target, rest, untilRest;
    private boolean circuit() { return route.size()>2 && route.getFirst().equals(route.getLast()); }
    private boolean returning, legacy;
    private final ArrayDeque<Vec3> trail = new ArrayDeque<>();

    GuardPatrol(BlockPos post, List<BlockPos> route) {
        this.route = route;
        target = route.indexOf(post);
        untilRest = 180 + Math.floorMod(post.hashCode(),161);
        returning = target > route.size()-1-target;
    }

    static GuardPatrol load(ValueInput in) {
        var points = in.read("Patrol",BlockPos.CODEC.listOf()).orElse(List.of());
        if (!points.isEmpty()) {
            var patrol = new GuardPatrol(points.getFirst(),points);
            patrol.target = Math.clamp(in.getIntOr("Waypoint",0),0,points.size()-1);
            patrol.returning = in.getBooleanOr("Returning",false);
            patrol.rest = Math.clamp(in.getIntOr("Rest",0),0,80);
            patrol.untilRest = Math.clamp(in.getIntOr("UntilRest",patrol.untilRest),0,400);
            return patrol;
        }
        // Up to alpha.14 a roaming guard only knew its spawn and first turn.
        var post = in.read("Post",BlockPos.CODEC).orElse(null);
        if (post==null) return null;
        var turn = in.read("Turn",BlockPos.CODEC).orElse(post);
        if (post.equals(turn)) return new GuardPatrol(post,List.of(post));
        var patrol = new GuardPatrol(post,List.of(post,turn));
        patrol.returning = in.getBooleanOr("Returning",false);
        patrol.target = patrol.returning ? 0 : 1;
        patrol.legacy = true;
        return patrol;
    }

    void save(ValueOutput out) {
        if (legacy) {
            out.store("Post",BlockPos.CODEC,route.getFirst());
            out.store("Turn",BlockPos.CODEC,route.getLast());
        } else {
            out.store("Patrol",BlockPos.CODEC.listOf(),route);
            out.putInt("Waypoint",target);
            out.putInt("Rest",rest);
            out.putInt("UntilRest",untilRest);
        }
        out.putBoolean("Returning",returning);
    }

    // Wait until the guard is ticking. Entity deserialization can run before
    // structure data is available. Leave unmatched guards on their old beat.
    private void upgrade(ServerLevel level) {
        var post = route.getFirst();
        if (!level.hasChunkAt(post)) return;
        legacy = false;
        var start = level.structureManager().getStructureWithPieceAt(post,h -> h.value() instanceof Ruins);
        if (start==null) return;
        for (var part : start.getPieces()) {
            if (!(part instanceof Ruins.Piece p) || p.kind!=Ruins.Kind.CATACOMBS) continue;
            var center = p.getLocatorPosition().above(RuinBuilder.FLOOR+1-p.extraDescent());
            var plan = new CatacombPlan(p.seed,p.tiered);
            for (int cell : plan.patrols) {
                if (!center.offset(CatacombPlan.x(cell),0,CatacombPlan.z(cell)).equals(post)) continue;
                route = plan.route(cell,post);
                target = route.indexOf(post);
                returning = target > route.size()-1-target;
                return;
            }
        }
    }

    boolean inRange(LivingEntity prey) {
        for (var point : route)
            if (prey.distanceToSqr(Vec3.atBottomCenterOf(point))<=20*20) return true;
        return false;
    }

    // Retrace a chase around corners before resuming the interrupted leg.
    void chase(Vec3 position) {
        if (rest>0) {
            rest = 0;
            untilRest = 180;
        }
        if (trail.isEmpty() || trail.getLast().distanceToSqr(position)>2.25) {
            if (trail.size()>=64) trail.removeFirst();
            trail.addLast(position);
        }
    }

    void tick(ServerLevel level, Ripper mob) {
        if (legacy) upgrade(level);
        while (!trail.isEmpty() && mob.position().distanceToSqr(trail.getLast())<0.25) trail.removeLast();
        if (!trail.isEmpty()) {
            mob.glide(trail.getLast(),SPEED);
            return;
        }
        if (rest>0) {
            rest--;
            mob.brake();
            return;
        }
        Vec3 goal = point(target);
        if (route.size()==1) {
            if (mob.position().distanceToSqr(goal)<0.1) mob.brake();
            else mob.glide(goal,SPEED);
            return;
        }
        int dir = returning ? -1 : 1;
        int next = adjacent(dir);
        int previous = adjacent(-dir);
        boolean reversing = next<0;
        double distance = mob.position().distanceTo(goal);

        if (previous>=0 && next>=0) {
            var into = goal.subtract(point(previous));
            var away = point(next).subtract(goal);
            if (into.dot(away)==0) {
                // Quadratic arc tangent to both legs. Keep the upper lip of a
                // shaft clear until the entire 1.9-block hitbox is over the void.
                double r = Math.min(2.7,0.44*Math.min(into.length(),away.length()));
                if (into.y>0 || away.y<0) r = Math.min(1.35,r);
                if (distance>=0.28 && distance<r) {
                    var a = into.normalize();
                    var b = away.normalize();
                    // Project onto the chord to get progress independent of tick rate.
                    double t = 0.5 + mob.position().subtract(goal).dot(a.add(b))/(2*r);
                    if (t<0.97) {
                        double u = Math.clamp(t+0.22/r,0,1);
                        var aim = goal.subtract(a.scale(r*(1-u)*(1-u))).add(b.scale(r*u*u));
                        mob.glide(aim,SPEED*(1-0.28*4*u*(1-u)));
                        return;
                    }
                    distance = 0; // Continue along the tangent, never turn back to the corner.
                }
            }
        }
        if (distance<0.28) {
            if (reversing) {
                returning = !returning;
                next = adjacent(-dir);
            }
            target = next;
            goal = point(target);
        }

        // Watch an open stretch for a few seconds. Do not stop halfway
        // through a shaft or while going around a corner.
        if ((--untilRest<=0 && Math.abs(goal.y-mob.getY())<0.15 && mob.position().distanceToSqr(goal)>16)
                || (reversing && distance<0.28)) {
            rest = 32+mob.getRandom().nextInt(44);
            untilRest = 200+mob.getRandom().nextInt(161);
            mob.brake();
            return;
        }
        mob.glide(goal,SPEED);
    }

    private int adjacent(int step) {
        int i = target+step;
        if (circuit()) return Math.floorMod(i,route.size()-1);
        return i<0 || i>=route.size() ? -1 : i;
    }

    private Vec3 point(int i) { return Vec3.atBottomCenterOf(route.get(i)); }
}
