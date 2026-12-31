package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Keep a flying body clear of low arches, including after a chase off its patrol. */
final class RipperSteering {
    private final ArrayDeque<Vec3> detour = new ArrayDeque<>();
    private Vec3 last;
    private int probe;

    void brake(Ripper mob) {
        detour.clear();
        last = null;
        Vec3 drift = mob.getDeltaMovement().scale(0.64);
        mob.setDeltaMovement(drift.lengthSqr()<0.00001 ? Vec3.ZERO : drift);
    }

    void fly(Ripper mob, Vec3 goal, double speed) {
        var pos = mob.position();
        if (last==null || --probe<=0) {
            if (last!=null && pos.distanceToSqr(last)<0.04 && pos.distanceToSqr(goal)>0.25) {
                detour.clear();
                bypass(mob,goal);
            }
            last = pos;
            probe = 12;
        }
        while (!detour.isEmpty() && pos.distanceToSqr(detour.getFirst())<0.055) detour.removeFirst();
        Vec3 diff = (detour.isEmpty() ? goal : detour.getFirst()).subtract(pos);
        if (!detour.isEmpty()) speed = Math.min(0.15,speed);
        Vec3 desired = diff.lengthSqr()>speed*speed ? diff.normalize().scale(speed) : diff;
        var motion = mob.getDeltaMovement().lerp(desired,0.42);
        mob.setDeltaMovement(motion);
        WastesMobs.face(mob,motion);
    }

    // Only run when actually stalled. Search adjacent flight positions in all
    // six directions instead of continually pushing the mob up against the roof.
    private void bypass(Ripper mob, Vec3 goal) {
        record Step(BlockPos pos, Step parent) {}
        var start = mob.blockPosition();
        var queue = new ArrayDeque<Step>();
        var seen = new HashSet<BlockPos>();
        var root = new Step(start,null);
        queue.add(root);
        seen.add(start);
        var best = root;
        double distance = mob.position().distanceToSqr(goal);
        while (!queue.isEmpty() && seen.size()<160) {
            var step = queue.removeFirst();
            for (var dir : Direction.values()) {
                var pos = step.pos.relative(dir);
                if (start.distManhattan(pos)>5 || !seen.add(pos) || !mob.level().hasChunkAt(pos)) continue;
                var center = Vec3.atBottomCenterOf(pos);
                if (!clear(mob,center)) continue;
                var next = new Step(pos,step);
                queue.add(next);
                var score = center.distanceToSqr(goal);
                if (score<distance) {
                    distance = score;
                    best = next;
                }
            }
        }
        for (var step=best; step!=root; step=step.parent)
            detour.addFirst(Vec3.atBottomCenterOf(step.pos));
    }

    static boolean clear(ServerLevel level, Ripper mob, AABB box) {
        // Don't cause synchronous chunk loads at the edge of the simulation.
        return level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)) && level.noCollision(mob,box);
    }

    private static boolean clear(Ripper mob, Vec3 at) {
        return mob.level().noCollision(mob,mob.getBoundingBox().move(at.subtract(mob.position())));
    }

    // Probe short, swept sections in order of preference. Try climbing,
    // banking past the attacker or diving through a low opening if blocked.
    static Vec3 escape(ServerLevel level, Ripper mob, Vec3 danger) {
        var pos=mob.position();
        var away=pos.subtract(danger).horizontal();
        if (away.lengthSqr()<.001) away=mob.getLookAngle().horizontal().reverse();
        if (away.lengthSqr()<.001) away=new Vec3(1,0,0);
        away=away.normalize();
        var best=pos;
        double score=pos.distanceToSqr(danger);
        double rise=danger.y>pos.y+.5 ? -.36 : .36;
        for (int turn : new int[]{0,1,-1,2,-2}) {
            var heading=away.yRot((float)(turn*Math.PI/4));
            for (double slope : new double[]{rise,0,-rise,4*rise}) {
                var step=heading.add(0,slope,0).normalize();
                var box=mob.getBoundingBox();
                for (int i=1;i<=6;i++) {
                    var swept=box.expandTowards(step);
                    if (!clear(level,mob,swept) || level.containsAnyLiquid(swept)) break;
                    var next=pos.add(step.scale(i));
                    double distance=next.distanceToSqr(danger);
                    if (distance>score) {
                        best=next;
                        score=distance;
                        if (turn==0 && i==6) return best;
                    }
                    box=box.move(step);
                }
            }
        }
        return best;
    }

    static Vec3 wander(Ripper mob) {
        var random = mob.getRandom();
        for (int attempt=0; attempt<10; attempt++) {
            var step = new Vec3(random.nextInt(17)-8,random.nextInt(7)-3,random.nextInt(17)-8);
            if (step.lengthSqr()<1) continue;
            int samples = (int)Math.ceil(step.length());
            for (int j=samples; j>0; j--) {
                if (!clear(mob,mob.position().add(step.scale((double)j/samples)))) break;
                if (j==1) return mob.position().add(step);
            }
        }
        return mob.position().add(0,-1,0);
    }
}
