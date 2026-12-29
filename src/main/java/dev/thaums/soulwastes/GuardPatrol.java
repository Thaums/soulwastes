package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.List;

/** A sentry holds one post. A patrol reverses only at the ends of its gallery route. */
final class GuardPatrol {
    private static final double SPEED = 0.115;
    private List<BlockPos> route;
    private int target;
    private boolean returning, legacy;
    private final ArrayDeque<Vec3> trail = new ArrayDeque<>();

    GuardPatrol(BlockPos post, List<BlockPos> route) {
        this.route = route;
        target = route.indexOf(post);
        returning = target > route.size()-1-target;
    }

    static GuardPatrol load(ValueInput in) {
        var points = in.read("Patrol",BlockPos.CODEC.listOf()).orElse(List.of());
        if (!points.isEmpty()) {
            var patrol = new GuardPatrol(points.getFirst(),points);
            patrol.target = Math.clamp(in.getIntOr("Waypoint",0),0,points.size()-1);
            patrol.returning = in.getBooleanOr("Returning",false);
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
        for (var part : start.getPieces()) {
            if (!(part instanceof Ruins.Piece p) || p.kind!=Ruins.Kind.CATACOMBS) continue;
            var center = p.getLocatorPosition().above(RuinBuilder.FLOOR+1-p.extraDescent());
            var plan = new CatacombPlan(p.seed);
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
        if (trail.isEmpty() || trail.getLast().distanceToSqr(position)>2.25) {
            if (trail.size()>=64) trail.removeFirst();
            trail.addLast(position);
        }
    }

    void tick(ServerLevel level, Ripper mob) {
        if (legacy) upgrade(level);
        while (!trail.isEmpty() && mob.position().distanceToSqr(trail.getLast())<0.25) trail.removeLast();
        if (!trail.isEmpty()) {
            WastesMobs.fly(mob,trail.getLast(),SPEED);
            return;
        }
        Vec3 goal = Vec3.atBottomCenterOf(route.get(target));
        if (mob.position().distanceToSqr(goal)<0.1) {
            if (route.size()==1) {
                mob.setDeltaMovement(Vec3.ZERO);
                return;
            }
            if (target==0) returning = false;
            if (target==route.size()-1) returning = true;
            target += returning ? -1 : 1;
            goal = Vec3.atBottomCenterOf(route.get(target));
        }
        WastesMobs.fly(mob,goal,SPEED);
    }
}
