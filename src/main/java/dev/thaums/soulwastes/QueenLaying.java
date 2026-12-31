package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Independent of the attack pose. Only a heave needs the Queen to slow down. */
final class QueenLaying {
    static final int DROP=6, THROW=19;
    private static final int END=36;
    int delay;
    private int frame;
    private boolean throwing;

    record Motion(float rear,float heave,float squeeze) {
        static final Motion NONE=new Motion(0,0,0);

        private static float ease(float t) {
            t=Math.clamp(t,0,1);
            return t*t*(3-2*t);
        }

        static Motion sample(boolean fling,float time) {
            if (time<0 || time>=END) return NONE;
            if (!fling) return new Motion(0,0,ease(time/DROP)-ease((time-DROP)/6));
            // Gather slowly, whip the tail past the chest, then settle.
            float rear=ease(time/13)-ease((time-13)/7);
            float heave=ease((time-12)/8)-ease((time-20)/(END-20));
            return new Motion(rear,heave,ease((time-12)/7)-ease((time-19)/6));
        }
    }

    static Motion motion(RipperQueen queen,float delta) {
        var action=queen.getAttached(WastesMobs.LAYING);
        if (action==null) return Motion.NONE;
        int elapsed=((int)queen.level().getGameTime()-(action>>>1))&0x7fffffff;
        return Motion.sample((action&1)!=0,elapsed+delta-1);
    }

    boolean bracing() { return throwing && frame<=THROW && frame>0; }

    void begin(RipperQueen queen,boolean fling) {
        throwing=fling;
        frame=1;
        queen.setAttached(WastesMobs.LAYING,((int)queen.level().getGameTime()<<1)|(fling ? 1 : 0));
    }

    void tick(ServerLevel level,RipperQueen queen,Vec3 home,boolean canThrow) {
        if (frame>0) {
            int t=frame++;
            if (t==(throwing ? THROW : DROP) && level.getGameRules().get(GameRules.MOB_GRIEFING)) {
                var from=queen.eggOrigin();
                Vec3 velocity=throwing ? aim(level,queen,from) : queen.getDeltaMovement().horizontal().scale(.24).add(0,-.045,0);
                if (velocity!=null) FlyingEgg.release(level,queen,from,velocity);
                else delay=55;
            }
            if (frame>(throwing ? END : 12)) {
                frame=0;
                queen.removeAttached(WastesMobs.LAYING);
            }
            return;
        }
        if (delay>0 && --delay>0) return;
        var random=queen.getRandom();
        delay=200+random.nextInt(141);
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !queen.insideVault(queen.position())
                || full(level,home)) return;
        begin(queen,canThrow && random.nextBoolean());
    }

    // Cap growth in a continually loaded vault. A generated vault has at
    // most 13 clutches of 16. Counting live sacs lets emptied rooms recover.
    private static boolean full(ServerLevel level,Vec3 home) {
        var center=BlockPos.containing(home);
        int count=0;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            var chunk=level.getChunkSource().getChunkNow((center.getX()>>4)+x,(center.getZ()>>4)+z);
            if (chunk==null) continue;
            for (var entity : chunk.getBlockEntities().values()) {
                if (!(entity instanceof PhantasmalEgg.Sac egg) || egg.isRemoved()) continue;
                var d=egg.getBlockPos().subtract(center);
                if (Math.abs(d.getX())<=9 && Math.abs(d.getZ())<=9 && Math.abs(d.getY())<=19 && ++count>=220)
                    return true;
            }
        }
        return false;
    }

    private static Vec3 aim(ServerLevel level,RipperQueen queen,Vec3 from) {
        // Choose from a fan in front of her at release, after the abdomen
        // has moved. Skip occupied faces and try the other surface if needed.
        var random=queen.getRandom();
        boolean high=random.nextBoolean();
        float yaw=queen.heading()*Mth.DEG_TO_RAD;
        for (int i=0;i<20;i++) {
            boolean ceiling=i<10 ? high : !high;
            double slope=ceiling ? 1.6+random.nextDouble()*3 : .05+random.nextDouble()*.65;
            var direction=new Vec3(0,slope,1).normalize().yRot(-yaw+(random.nextFloat()-.5f)*1.45f);
            // An unloaded chunk beyond a nearby wall shouldn't disqualify it.
            var hit=FlyingEgg.trace(level,queen,from,from.add(direction.scale(5)));
            for (int end=10;end<=20 && hit!=null && hit.getType()==HitResult.Type.MISS;end+=5)
                hit=FlyingEgg.trace(level,queen,hit.getLocation(),from.add(direction.scale(end)));
            if (FlyingEgg.canAttach(level,queen,hit) && hit.getDirection()!=Direction.UP
                    && (hit.getDirection()==Direction.DOWN)==ceiling && from.distanceToSqr(hit.getLocation())>4)
                return FlyingEgg.arc(from,hit);
        }
        return null;
    }
}
