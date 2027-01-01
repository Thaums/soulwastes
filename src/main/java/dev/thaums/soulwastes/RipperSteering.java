package dev.thaums.soulwastes;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ripper-specific choices of escape and patrol destinations. */
final class RipperSteering {
    static boolean clear(ServerLevel level,Ripper mob,AABB box) {
        return FlightSteering.clear(level,mob,box);
    }

    // Try the preferred exit first. If it leads into a corner, take a
    // clear side passage or even double back to reach the open end of a hall.
    private static final int[] TURNS={0,1,-1,2,-2,3,-3,4};
    private static final double[] SLOPES={.36,0,-.36,1.44,-1.44};

    static Vec3 escape(ServerLevel level, Ripper mob, Vec3 danger) {
        var pos=mob.position();
        var away=pos.subtract(danger).horizontal();
        if (away.lengthSqr()<.001) away=mob.getLookAngle().horizontal().reverse();
        if (away.lengthSqr()<.001) away=new Vec3(1,0,0);
        away=away.normalize();
        var best=pos;
        double score=Double.NEGATIVE_INFINITY;
        double sign=danger.y>pos.y+.5 ? -1 : 1;
        var momentum=mob.getDeltaMovement().normalize();
        boolean inLiquid=level.containsAnyLiquid(mob.getBoundingBox());
        // Also sample world axes. A diagonal shot should not leave a wide
        // flyer unable to find the axis of a straight three-block corridor.
        for (int i=0;i<TURNS.length+6;i++) {
            var heading=i<TURNS.length ? away.yRot((float)(TURNS[i]*Math.PI/4))
                    : Vec3.atLowerCornerOf(Direction.from3DDataValue(i-TURNS.length).getUnitVec3i());
            for (double slope : SLOPES) {
                var step=i<TURNS.length ? heading.add(0,sign*slope,0).normalize() : heading;
                var box=mob.getBoundingBox();
                for (int n=1;n<=6;n++) {
                    var swept=box.expandTowards(step);
                    if (!clear(level,mob,swept) || !inLiquid && level.containsAnyLiquid(swept)) break;
                    var next=pos.add(step.scale(n));
                    // Don't reverse into the same blind alley on the next probe.
                    double alignment=momentum.dot(step);
                    if (i==0 && n==6 && alignment>-.6) return next;
                    // Reward clear runway as well as separation. On a dead
                    // end a short move into a wall should lose to an exit.
                    double value=next.distanceTo(danger)+1.45*n+alignment-(alignment<-.6 ? 12 : 0);
                    if (value>score) {
                        best=next;
                        score=value;
                    }
                    box=box.move(step);
                }
                if (i>=TURNS.length) break;
            }
        }
        return best;
    }
}
