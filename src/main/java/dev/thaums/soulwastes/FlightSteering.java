package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;

/** Shared by every free-flying mob. A wall never supplies lift. Only change
 * altitude for the destination or a reachable passage around an obstruction. */
final class FlightSteering {
    private final ArrayDeque<Vec3> detour=new ArrayDeque<>();
    private Vec3 last, destination;
    private int probe;

    void reset() {
        detour.clear();
        last=destination=null;
    }

    void brake(Mob mob) {
        reset();
        Vec3 drift=mob.getDeltaMovement().scale(.64);
        mob.setDeltaMovement(drift.lengthSqr()<.00001 ? Vec3.ZERO : drift);
    }

    void fly(Mob mob,Vec3 goal,double speed) {
        var diff=waypoint(mob,goal).subtract(mob.position());
        if (!detour.isEmpty()) speed=Math.min(.15,speed);
        var desired=diff.lengthSqr()>speed*speed ? diff.normalize().scale(speed) : diff;
        var motion=mob.getDeltaMovement().lerp(desired,.42);
        mob.setDeltaMovement(motion);
        WastesMobs.face(mob,motion);
    }

    Vec3 waypoint(Mob mob,Vec3 goal) {
        var pos=mob.position();
        if (mob.noPhysics || mob.isPassenger()) {
            reset();
            return goal;
        }
        // Never keep following a detour after switching targets or blinking.
        if (destination!=null && (destination.distanceToSqr(goal)>6.25 || last.distanceToSqr(pos)>16)) reset();
        if (last==null || --probe<=0) {
            var gap=goal.subtract(pos);
            if (last!=null && gap.lengthSqr()>.25) {
                var progress=pos.subtract(last);
                boolean pinned=mob.horizontalCollision && gap.horizontalDistanceSqr()>.25
                        && progress.horizontalDistanceSqr()<.04;
                if (pinned || progress.lengthSqr()<.04) {
                    detour.clear();
                    bypass(mob,goal);
                    destination=goal;
                }
            }
            last=pos;
            probe=12;
        }
        while (!detour.isEmpty() && pos.distanceToSqr(detour.getFirst())<.055) detour.removeFirst();
        if (detour.isEmpty()) destination=null;
        return detour.isEmpty() ? goal : detour.getFirst();
    }

    static boolean clear(Level level,Mob mob,AABB box) {
        return level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)) && level.noCollision(mob,box);
    }

    // Don't pick an idle destination on the far side of a wall in the
    // first place. Sweep in short sections so diagonal passages stay viable.
    static Vec3 wander(Mob mob,int radius,int height) {
        var random=mob.getRandom();
        for (int i=0;i<10;i++) {
            var delta=new Vec3(random.nextInt(2*radius+1)-radius,random.nextInt(2*height+1)-height,
                    random.nextInt(2*radius+1)-radius);
            if (delta.lengthSqr()<1) continue;
            int count=(int)Math.ceil(delta.length());
            var step=delta.scale(1.0/count);
            var box=mob.getBoundingBox().deflate(.00001);
            for (int j=1;j<=count;j++) {
                if (!clear(mob.level(),mob,box.expandTowards(step))) break;
                if (j==count) return mob.position().add(delta);
                box=box.move(step);
            }
        }
        return mob.position();
    }

    private static final Direction[] AXES={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST,
            Direction.DOWN,Direction.UP};

    // Only search after sustained lack of progress. Use the actual hitbox,
    // including the Queen's wingspan, and check the entire step between nodes.
    private void bypass(Mob mob,Vec3 goal) {
        record Step(BlockPos offset,Step parent) {}
        var start=mob.position();
        var box=mob.getBoundingBox().deflate(.00001);
        var queue=new ArrayDeque<Step>();
        var seen=new HashSet<BlockPos>();
        var root=new Step(BlockPos.ZERO,null);
        queue.add(root);
        seen.add(root.offset);
        var best=root;
        double distance=start.distanceToSqr(goal);
        Step slide=null;
        double sideScore=Double.NEGATIVE_INFINITY;
        var forward=goal.subtract(start).horizontal().normalize();
        while (!queue.isEmpty() && seen.size()<160) {
            var step=queue.removeFirst();
            var at=box.move(step.offset);
            for (var dir:AXES) {
                var offset=step.offset.relative(dir);
                if (offset.distManhattan(BlockPos.ZERO)>5 || seen.contains(offset)) continue;
                var move=Vec3.atLowerCornerOf(dir.getUnitVec3i());
                if (!clear(mob.level(),mob,at.expandTowards(move))) continue;
                seen.add(offset);
                var next=new Step(offset,step);
                queue.add(next);
                var delta=Vec3.atLowerCornerOf(offset);
                double score=start.add(delta).distanceToSqr(goal);
                if (score<distance) {
                    distance=score;
                    best=next;
                }
                // A solid wall may have no way through within the search.
                // Slide along it at this height, or back out of a blind end.
                if (offset.getY()==0 && offset.distManhattan(BlockPos.ZERO)<=3) {
                    double side=Math.abs(forward.x*delta.z-forward.z*delta.x)+.1*delta.length();
                    if (side>sideScore) { slide=next; sideScore=side; }
                }
            }
        }
        if (best==root && slide!=null) best=slide;
        for (var step=best;step!=root;step=step.parent)
            detour.addFirst(start.add(Vec3.atLowerCornerOf(step.offset)));
    }
}
