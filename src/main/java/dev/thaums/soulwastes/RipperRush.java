package dev.thaums.soulwastes;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The renderer and both hunters use the same launch and contact frames. */
enum RipperRush {
    RIP(9,14,Ripper.RIP_TICKS), GRASP(11,14,24), SWEEP(11,10,18), FLURRY(11,6,13);

    final int range, launch, contact;

    RipperRush(int range,int launch,int contact) {
        this.range=range;
        this.launch=launch;
        this.contact=contact;
    }

    // A target point in the air, never a teleport. Normal entity movement
    // resolves the entire swept box against walls, floors and low arches.
    void advance(Ripper mob,int age,LivingEntity victim) {
        mob.brake();
        if (age<=launch && victim!=null && victim.isAlive() && victim.level()==mob.level()
                && mob.hasLineOfSight(victim)) {
            var aim=mob instanceof Regent ? victim.position().add(0,.18,0) : victim.getEyePosition().add(0,-1.25,0);
            if (age==launch) {
                // Lead a running target a little. Once released, never steer
                // after a sidestep or transfer the strike to another player.
                var lead=victim.getKnownMovement().horizontal().scale(4);
                if (lead.lengthSqr()>1) lead=lead.normalize();
                aim=aim.add(lead);
                if (this==RIP) aim=mob.approach((ServerLevel)mob.level(),aim,true);
            }
            mob.rushAim=aim;
        }
        if (mob.rushAim==null) return;
        var gap=mob.rushAim.subtract(mob.position());
        WastesMobs.face(mob,gap);
        if (age<launch) return;
        if (age==contact || age>launch && (mob.horizontalCollision || mob.verticalCollision)) {
            mob.setDeltaMovement(Vec3.ZERO);
            mob.rushAim=null;
            return;
        }
        double travel=Math.max(0,gap.length()-1.35);
        double speed=Math.min(1.32,travel/(contact-age));
        mob.setDeltaMovement(gap.normalize().scale(speed));
    }

    float gather(float age) {
        return smooth(age/(launch*.7f))-smooth((age-launch+1)/3);
    }

    float thrust(float age) {
        return smooth((age-launch+1)/3)-smooth((age-contact+1)/5);
    }

    private static float smooth(float t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
}
