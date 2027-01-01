package dev.thaums.soulwastes;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Flight timing. The Ripper can hold its claws ready beyond the end of the lunge. */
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
        if (mob.rushAim==null) { mob.brake(); return; }
        var gap=mob.rushAim.subtract(mob.position());
        if (age<launch) {
            // Keep closing while the claws draw back. Leave room for the
            // actual lunge, banking slightly at point blank instead of idling.
            double distance=gap.length();
            double step=Math.clamp((distance-2.6)*.13,0,this==RIP ? .21 : .29);
            var move=gap.normalize().scale(step);
            if (distance<3.5) {
                double side=(mob.getId()%2==0 ? 1 : -1)*(.12-.08*step);
                move=move.add(new Vec3(-gap.z,0,gap.x).normalize().scale(side));
            }
            if (this==RIP) {
                var flank=mob.approach((ServerLevel)mob.level(),mob.rushAim,true);
                if (!flank.equals(mob.rushAim)) {
                    var lane=flank.subtract(mob.position());
                    move=lane.normalize().scale(Math.min(lane.length(),Math.max(.12,step)));
                }
            }
            mob.setDeltaMovement(mob.getDeltaMovement().lerp(move,.38));
            WastesMobs.face(mob,gap);
            return;
        }
        WastesMobs.face(mob,gap);
        if (age==contact || age>launch && (mob.horizontalCollision || mob.verticalCollision)) {
            mob.setDeltaMovement(Vec3.ZERO);
            mob.rushAim=null;
            return;
        }
        // Bring a Ripper into blade reach before contact. If the prey
        // dodges, finish the remaining flight along the original line.
        int arrive=contact;
        double standOff=1.35;
        if (this==RIP && age<contact-Ripper.CUT_TICKS) {
            arrive-=Ripper.CUT_TICKS;
            standOff=2.05;
        }
        double travel=Math.max(0,gap.length()-standOff);
        double remaining=arrive-age;
        double speed=Math.min(1.42,travel/remaining*(1-.55*(remaining-1)/(arrive-launch)));
        mob.setDeltaMovement(gap.normalize().scale(speed));
    }

    float gather(float age) {
        return smooth(age/(launch*.7f))-smooth((age-launch+1)/3);
    }

    float thrust(float age) {
        return smooth((age-launch+1)/3)-smooth((age-contact+1)/5);
    }

    static float smooth(float t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
}
