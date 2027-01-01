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
    private static final int TRAIL_LIMIT=384; // A call can now lead around the entire sanctum.
    private static final double SPEED = 0.115;
    private static final double RETURN_SPEED = 0.18;
    // The wall posts beside the chest have a 1.5-block collision shape.
    private static final double DAIS_CLEARANCE = 1.65;
    private List<BlockPos> route;
    float postYaw = 180;
    private int target, rest, untilRest;
    private BlockPos inspecting;
    private boolean circuit() { return route.size()>2 && route.getFirst().equals(route.getLast()); }
    private boolean returning, legacy;
    private int stalledTicks;
    private double closest = Double.POSITIVE_INFINITY;
    private boolean rejoining;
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
            patrol.postYaw = in.getFloatOr("PostYaw",180);
            patrol.target = Math.clamp(in.getIntOr("Waypoint",0),0,points.size()-1);
            patrol.returning = in.getBooleanOr("Returning",false);
            patrol.rest = Math.clamp(in.getIntOr("Rest",0),0,80);
            patrol.untilRest = Math.clamp(in.getIntOr("UntilRest",patrol.untilRest),0,400);
            patrol.trail.addAll(in.read("ReturnTrail",Vec3.CODEC.listOf(0,TRAIL_LIMIT)).orElse(List.of()));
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
            if (route.size()==1) out.putFloat("PostYaw",postYaw);
            out.putInt("Waypoint",target);
            out.putInt("Rest",rest);
            out.putInt("UntilRest",untilRest);
            if (!trail.isEmpty()) out.store("ReturnTrail",Vec3.CODEC.listOf(),List.copyOf(trail));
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

    // Some patrol legs span an entire 78-block gallery. Measure to the
    // actual route, including the shafts, rather than just its corners.
    boolean inRange(LivingEntity prey) {
        var from = point(0);
        if (prey.distanceToSqr(from)<=20*20) return true;
        for (int i=1; i<route.size(); i++) {
            var to = point(i);
            var leg = to.subtract(from);
            double length = leg.lengthSqr();
            if (length>0) {
                double t = Math.clamp(prey.position().subtract(from).dot(leg)/length,0,1);
                if (prey.distanceToSqr(from.add(leg.scale(t)))<=20*20) return true;
            }
            from = to;
        }
        return false;
    }

    // Retrace a chase around corners before resuming the interrupted leg.
    void chase(Vec3 position) {
        resetProgress();
        if (rest>0) {
            rest = 0;
            untilRest = 180;
        }
        if (trail.isEmpty() || trail.getLast().distanceToSqr(position)>2.25) {
            // Searching a room often crosses the approach path. Keep just
            // the way back instead of replaying every sweep in reverse.
            for (var p : trail) {
                if (p.distanceToSqr(position)<0.25) {
                    while (trail.getLast()!=p) trail.removeLast();
                    return;
                }
            }
            if (trail.size()>=TRAIL_LIMIT) trail.removeFirst();
            trail.addLast(position);
        }
    }

    void tick(ServerLevel level, Ripper mob) {
        if (legacy) upgrade(level);
        while (!trail.isEmpty()) {
            if (route.size()==1 && trail.size()>2 && closest==Double.POSITIVE_INFINITY) {
                returnToPost(level,mob,point(0));
                if (trail.isEmpty()) break;
            }
            double distance = mob.position().distanceTo(trail.getLast());
            if (distance>=0.5 && !stalled(distance)) break;
            trail.removeLast();
            resetProgress();
            if (distance>=0.5) mob.brake();
        }
        if (!trail.isEmpty()) {
            mob.glide(trail.getLast(),route.size()==1 ? RETURN_SPEED : SPEED);
            return;
        }
        if (rest>0) {
            rest--;
            mob.brake();
            if (inspecting!=null && Graves.remains(level,inspecting)) {
                WastesMobs.face(mob,Vec3.atCenterOf(inspecting).subtract(mob.position()));
                mob.pose(Ripper.INSPECT);
            }
            return;
        }
        Vec3 goal = point(target);
        if (route.size()==1) {
            if (mob.position().distanceToSqr(goal)<0.1) {
                mob.brake();
                WastesMobs.face(mob,Vec3.directionFromRotation(0,postYaw));
            } else mob.glide(goal,RETURN_SPEED);
            return;
        }
        int dir = returning ? -1 : 1;
        int next = adjacent(dir);
        int previous = adjacent(-dir);
        boolean reversing = next<0;
        double distance = mob.position().distanceTo(goal);

        // A displaced guard can keep pacing without ever reaching its turn.
        // Measure progress against the real waypoint, ignoring moving steering
        // targets, rests and pursuit. Rejoin at the corner before turning again.
        if (stalled(distance)) {
            rejoining = true;
            stalledTicks = 0;
            mob.brake(); // discard a stale local detour
        }
        if (!rejoining && previous>=0 && next>=0) {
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
            resetProgress();
        }

        // Watch an open stretch for a few seconds. Do not stop halfway
        // through a shaft or while going around a corner.
        if ((--untilRest<=0 && (mob instanceof Regent ? distance<1.25 :
                Math.abs(goal.y-mob.getY())<0.15 && mob.position().distanceToSqr(goal)>16))
                || (reversing && distance<0.28)) {
            inspecting=Graves.find(level,mob,false);
            rest = 32+mob.getRandom().nextInt(44);
            untilRest = 200+mob.getRandom().nextInt(161);
            mob.brake();
            return;
        }
        mob.glide(rejoining ? goal : passingAim(level,mob,goal),SPEED);
    }

    // Once back in the vault, fly home across the dais instead of replaying
    // every sweep through the other sentry's post. Check all three swept boxes
    // before dropping the route around a wall or through a shaft.
    private void returnToPost(ServerLevel level, Ripper mob, Vec3 post) {
        if (mob.position().distanceToSqr(post)>12*12) return;
        var box = mob.getBoundingBox();
        var toPost = post.subtract(mob.position());
        if (RipperSteering.clear(level,mob,box.expandTowards(toPost))) {
            trail.clear();
            return;
        }
        var lift = new Vec3(0,toPost.y+DAIS_CLEARANCE,0);
        var across = new Vec3(toPost.x,0,toPost.z);
        if (!RipperSteering.clear(level,mob,box.expandTowards(lift))
                || !RipperSteering.clear(level,mob,box.move(lift).expandTowards(across))
                || !RipperSteering.clear(level,mob,box.move(toPost).expandTowards(0,DAIS_CLEARANCE,0))) return;
        trail.clear();
        trail.addLast(post.add(0,DAIS_CLEARANCE,0));
        trail.addLast(mob.position().add(lift));
    }

    private boolean stalled(double distance) {
        if (distance < closest-0.25) {
            closest = distance;
            stalledTicks = 0;
            return false;
        }
        return ++stalledTicks>=50;
    }

    private void resetProgress() {
        closest = Double.POSITIVE_INFINITY;
        stalledTicks = 0;
        rejoining = false;
    }

    // On straight stretches both guards bear right relative to their own
    // direction. Offset from the route, never from the last sidestep.
    private Vec3 passingAim(ServerLevel level, Ripper mob, Vec3 goal) {
        int from = adjacent(returning ? 1 : -1);
        if (from<0 || route.get(from).getY()!=route.get(target).getY()) return goal;
        var forward = goal.subtract(point(from)).normalize();
        var pos = mob.position();
        double remaining = goal.subtract(pos).dot(forward);
        if (remaining<=3) return goal;
        var right = new Vec3(-forward.z,0,forward.x);
        double weight = 0;
        for (var other : level.getEntitiesOfClass(Ripper.class,mob.getBoundingBox().inflate(5.5,0,5.5))) {
            if (other==mob || !other.isAlive() || other.getDeltaMovement().dot(forward)>0.01) continue;
            if (Math.abs(other.position().subtract(goal).dot(right))>1.6) continue;
            double gap = other.position().subtract(pos).dot(forward);
            // Start moving over before contact and ease back once clear.
            weight = Math.max(weight,Math.min((7-gap)/2,(gap+5)/3));
        }
        if (weight<=0) return goal;
        weight = Math.min(weight,Math.min(1,(remaining-3)/2));
        double lateral = pos.subtract(goal).dot(right);
        var ahead = forward.scale(1.15);
        // Check the full swept hitbox for piers. Three-block arches only
        // allow a small offset for each 1.9-block-wide guard.
        double offset = 1.18*weight;
        var sweep = ahead.add(right.scale(offset-lateral));
        if (!level.noCollision(mob,mob.getBoundingBox().expandTowards(sweep))) offset = 0.45*weight;
        return pos.add(ahead).add(right.scale(offset-lateral)).add(0,goal.y-pos.y,0);
    }

    private int adjacent(int step) {
        int i = target+step;
        if (circuit()) return Math.floorMod(i,route.size()-1);
        return i<0 || i>=route.size() ? -1 : i;
    }

    private Vec3 point(int i) { return Vec3.atBottomCenterOf(route.get(i)); }

    boolean retracing() { return !trail.isEmpty(); }

    Vec3 fixedPost() { return route.size()==1 ? point(0) : null; }
}
