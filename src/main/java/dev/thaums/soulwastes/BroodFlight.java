package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Loose brood split into small schools with a shared destination. Each
 * larva still steers locally, and peels off immediately on finding prey. */
final class BroodFlight {
    private static final class School {
        Vec3 goal;
        long expires;
        double speed;
    }
    private final School[] schools={new School(),new School(),new School()};
    private Vec3 home;

    private static boolean open(ServerLevel level,SoulLarva larva,Vec3 to) {
        var box=larva.getBoundingBox().expandTowards(to.subtract(larva.position()));
        return level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)) && level.noCollision(larva,box);
    }

    private void choose(ServerLevel level,SoulLarva larva,School school,RipperQueen queen) {
        var random=larva.getRandom();
        var center=home.add(0,2,0);
        // Prefer long passes through the open well, alternating high and low.
        // Occasionally visit a vacant host before an alarm makes it useful.
        if (!queen.threatened() && random.nextInt(4)==0) {
            var vessels=level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    queen.getBoundingBox().inflate(12),SoulLarva::vessel);
            if (!vessels.isEmpty()) {
                var at=vessels.get(random.nextInt(vessels.size())).getEyePosition().add(0,1,0);
                if (queen.insideVault(at) && open(level,larva,at)) {
                    school.goal=at;
                    return;
                }
            }
        }
        for (int i=0;i<10;i++) {
            float angle=random.nextFloat()*Mth.TWO_PI;
            double radius=3.8+random.nextDouble()*2.5;
            double height=queen.sunken() ? -5+random.nextDouble()*14 : -.65+random.nextDouble()*10;
            var at=home.add(radius*Mth.cos(angle),height,radius*Mth.sin(angle));
            if (larva.distanceToSqr(at)>30 && open(level,larva,at)) {
                school.goal=at;
                return;
            }
        }
        school.goal=center;
    }

    void swim(ServerLevel level,RipperQueen queen,SoulLarva larva) {
        if (!queen.home().equals(home)) {
            home=queen.home();
            for (var school : schools) school.goal=null;
        }
        int id=larva.getId();
        // Stable differences between siblings, independent of the school's
        // current waypoint. A glide and the next kick overlap across the group.
        int seed=larva.getUUID().hashCode();
        double phase=(seed&255)*Math.PI/128;
        double t=phase+larva.tickCount*(.042+((seed>>>8)&255)*.00016);
        double kick=Math.sin(t*1.72+.75*Math.sin(t*.83));
        Vec3 goal;
        double speed;
        // About a quarter stay close. Let them change direction, altitude,
        // distance and pace independently instead of circling on rails.
        if ((id&3)==0) {
            double angle=t*.54+1.65*Math.sin(t*.69);
            double radius=2.55+1.35*Math.sin(t*.53);
            goal=queen.position().add(radius*Math.cos(angle),1.7+1.5*Math.sin(t),radius*Math.sin(angle));
            speed=.15+.04*Math.cos(t);
        } else {
            var school=schools[(id&3)-1];
            long now=level.getGameTime();
            if (school.goal==null || now>=school.expires || larva.distanceToSqr(school.goal)<2.25) {
                choose(level,larva,school,queen);
                school.expires=now+75+larva.getRandom().nextInt(36);
                school.speed=.17+larva.getRandom().nextDouble()*.095;
            }
            goal=school.goal.add(1.24*Math.cos(t),.97*Math.sin(t*.87+phase),1.24*Math.sin(t));
            speed=school.speed*(.88+((seed>>>16)&255)*.00094);
        }
        larva.steer(level,goal,speed*(1+.24*kick));
    }
}
