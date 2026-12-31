package dev.thaums.soulwastes;

import dev.thaums.soulwastes.QueenWing.Vault;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** A retreat is committed until the Queen clears the far arch, even if the
 * pursuer drops out of sight halfway through the crossing. */
final class QueenRetreat {
    private Vault room=Vault.NURSERY, destination;
    QueenRetreat(boolean central) { room=central ? Vault.HEART : Vault.NURSERY; }
    boolean central() { return room.central(); }

    private boolean crossing;
    private int pause, stalled;
    private double best=Double.POSITIVE_INFINITY;

    void save(ValueOutput out) {
        out.putInt("BroodVault",room.ordinal());
        if (destination!=null) out.putInt("BroodExit",destination.ordinal());
        out.putBoolean("CrossingArch",crossing);
        out.putInt("VaultPause",pause);
    }

    static QueenRetreat load(ValueInput in) {
        int index=in.getIntOr("BroodVault",-1);
        if (index<0 || index>=Vault.values().length) return null;
        var route=new QueenRetreat(false);
        route.room=Vault.values()[index];
        int exit=in.getIntOr("BroodExit",-1);
        for (var v : route.room.exits()) if (v.ordinal()==exit)
            route.destination=v;
        route.crossing=route.destination!=null && in.getBooleanOr("CrossingArch",false);
        route.pause=in.getIntOr("VaultPause",0);
        return route;
    }

    Vec3 center(Vec3 nest) { return room.center(nest); }
    boolean sunken() { return !central() && room!=Vault.NURSERY; }
    boolean travelling() { return destination!=null; }

    private boolean open(ServerLevel level,RipperQueen queen,Vec3 nest,Vault exit) {
        var start=room.lane(nest,exit);
        var box=queen.getBoundingBox().move(start.subtract(queen.position()));
        return RipperSteering.clear(level,queen,box.expandTowards(exit.lane(nest,room).subtract(start)));
    }

    private void choose(ServerLevel level,RipperQueen queen,Vec3 nest,Vec3 focus) {
        var choices=new java.util.ArrayList<>(room.exits());
        if (focus!=null) choices.sort(java.util.Comparator.comparingDouble(
                (Vault v)->mouth(nest,v).distanceToSqr(focus)).reversed());
        else if (central()) java.util.Collections.rotate(choices,queen.getRandom().nextInt(choices.size()));
        for (var v : choices) if (open(level,queen,nest,v)) {
            destination=v;
            return;
        }
        pause=20;
    }

    private Vec3 mouth(Vec3 nest,Vault exit) {
        return room.lane(nest,exit).add(8*Integer.signum(exit.x-room.x),0,8*Integer.signum(exit.z-room.z));
    }

    Vec3 tick(ServerLevel level,RipperQueen queen,Vec3 nest,Vec3 focus,boolean hit) {
        if (pause>0) pause--;
        if (destination==null && pause==0 && (focus!=null || hit)) choose(level,queen,nest,focus);
        if (destination==null) return null;
        // Change altitude inside the open well before entering the narrowest rib.
        var aim=room.lane(nest,destination).lerp(mouth(nest,destination),3.0/8);
        if (!crossing && queen.distanceToSqr(aim)<1) {
            crossing=true;
            best=Double.POSITIVE_INFINITY;
        }
        if (crossing) aim=destination.lane(nest,room);
        double distance=queen.distanceToSqr(aim);
        if (crossing && distance<2) {
            room=destination;
            stop(70);
            return null;
        }
        if (distance<best-.01) {
            best=distance;
            stalled=0;
        } else if (++stalled>35) {
            // A new obstruction or an unloaded chunk can invalidate a clear lane.
            // Retrace the same tunnel before trying a different exit.
            if (crossing) {
                var old=room;
                room=destination;
                destination=old;
                best=Double.POSITIVE_INFINITY;
                stalled=0;
            } else stop(20);
        }
        return aim;
    }

    private void stop(int ticks) {
        destination=null;
        crossing=false;
        pause=ticks;
        stalled=0;
        best=Double.POSITIVE_INFINITY;
    }

    private Vault nearest(Vec3 nest,Vec3 point) {
        Vault result=room;
        for (var v : room.rooms())
            if (v.center(nest).distanceToSqr(point)<result.center(nest).distanceToSqr(point)) result=v;
        return result;
    }

    // Loose larvae can be a full room behind after defending a body. Guide
    // them back along the same lanes without a separate path search per larva.
    Vec3 follow(Vec3 nest,Vec3 from,Vec3 mother) {
        var here=nearest(nest,from);
        var goal=nearest(nest,mother);
        var offset=from.subtract(here.center(nest));
        if (Math.max(Math.abs(offset.x),Math.abs(offset.z))>7) {
            // Finish the corridor before turning toward the next opening.
            var dx=Math.abs(offset.x)>Math.abs(offset.z) ? (int)Math.signum(offset.x) : 0;
            var dz=dx==0 ? (int)Math.signum(offset.z) : 0;
            Vault other=null;
            for (var v : here.exits())
                if (Integer.signum(v.x-here.x)==dx && Integer.signum(v.z-here.z)==dz) other=v;
            if (other==null) return here==goal ? null : here.center(nest);
            if (here==goal || other==goal) {
                var end=goal.lane(nest,goal==here ? other : here);
                if (from.distanceToSqr(mother)<from.distanceToSqr(end)) return null;
                return end;
            }
            return here.lane(nest,other);
        }
        if (here==goal) return null;
        // Every axis-aligned neighbour in the 3x3 grid is connected.
        // A step toward the goal always decreases the number of crossings.
        var next=here.exits().stream().min(java.util.Comparator.comparingInt(
                v->Math.abs(v.x-goal.x)+Math.abs(v.z-goal.z))).orElseThrow();
        var align=here.lane(nest,next);
        var end=next.lane(nest,here);
        double lateral=here.x==next.x ? offset.x : offset.z;
        return Math.abs(lateral)>2 || Math.abs(from.y-align.y)>1.5 ? align : end;
    }
}
