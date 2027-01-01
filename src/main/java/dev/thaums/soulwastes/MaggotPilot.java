package dev.thaums.soulwastes;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.*;

import java.util.Comparator;

import static dev.thaums.soulwastes.SoulWastes.*;

/** One attempt at a nearby alarm per possession, then pursue the intruder.
 * The host's own goals remain suspended, even on a naturally hostile undead. */
final class MaggotPilot {
    private final LivingEntity host;
    private final HostCombat combat;
    private final boolean marksman;
    private int age, remedy, idle, alarmTicks;
    private boolean checked, ranged;
    private BlockPos bell;
    private Path route;

    MaggotPilot(LivingEntity host, HostCombat combat) {
        this.host=host;
        this.combat=combat;
        marksman=host instanceof Draugr d && d.marksman();
    }

    static boolean enemy(ServerPlayer p) { return WastesMobs.prey(p) && !ghost(p); }

    private boolean hostile(LivingEntity target) {
        if (target==null || !target.isAlive() || target.level()!=host.level() || target==host ||
                ghost(target) || target.distanceToSqr(host)>24*24) return false;
        if (target instanceof ServerPlayer p) {
            var owner=Spirits.owner(host);
            return enemy(p) && (owner==null || owner!=p && owner.canHarmPlayer(p));
        }
        return !(target instanceof Ripper || target instanceof SoulLarva || LostSouls.brood(target));
    }

    LivingEntity tick(ServerLevel level, LivingEntity goal, boolean independent) {
        age++;
        if (remedy>0) remedy--;
        if (!hostile(goal)) {
            goal=null;
            if (independent && (age-1)%10==0)
                goal=level.getEntitiesOfClass(ServerPlayer.class,host.getBoundingBox().inflate(16),
                        p->hostile(p) && host.hasLineOfSight(p)).stream()
                        .min(Comparator.comparingDouble(host::distanceToSqr)).orElse(null);
        }
        if (goal!=null) idle=0;
        else if (++idle>120 && independent) {
            LostSouls.release(host);
            return null;
        }
        boolean above=marksman && goal!=null && host.getY()-goal.getY()>1.25;
        if (!checked && goal!=null) {
            checked=true;
            findBell(level,above);
        }
        if (above && bell!=null && host.distanceToSqr(Vec3.atCenterOf(bell))>9) bell=null;
        if (bell!=null && alarm(level)) return goal;
        if (goal==null) {
            stop();
            return null;
        }
        if (remedy==0 && host.getHealth()<host.getMaxHealth()*.6f) {
            remedy=20;
            if (new HostKit(host).recover()) {
                host.playSound(SoundEvents.GENERIC_DRINK,1,.9f);
                combat.pause(15);
                remedy=100;
            }
        }
        double distance=host.distanceToSqr(goal);
        if ((age-1)%10==0) {
            boolean next=new HostKit(host).equip(distance>16 || above && distance>4.5);
            if (ranged!=next) combat.cancel();
            ranged=next;
        }
        if (combat.engage(level,goal)) halt();
        else if (above) {
            // Edge up for a steep shot, never follow a path down to the victim.
            route=null;
            walk(goal.position());
            combat.face(goal.getEyePosition());
        } else {
            if (host instanceof Mob mob && (age%12==1 || route==null && age%6==0))
                route=mob.getNavigation().createPath(goal,1);
            walk(goal.position());
        }
        return goal;
    }

    private boolean clear(ServerLevel level,BlockPos pos) {
        var hit=level.clip(new ClipContext(host.getEyePosition(),Vec3.atCenterOf(pos),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,host));
        return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    private void findBell(ServerLevel level,boolean above) {
        var here=host.blockPosition();
        // Bound the search to loaded sections of this floor, once per pilot.
        for (var pos : BlockPos.withinManhattan(here,12)) {
            if (Math.abs(here.getY()-pos.getY())>3 || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.BELL)) continue;
            var at=pos.immutable();
            if (above && (host.distanceToSqr(Vec3.atCenterOf(at))>9 || !clear(level,at))) continue;
            if (!clear(level,at) || host.onGround() && host.distanceToSqr(Vec3.atCenterOf(at))>9) {
                if (host instanceof Mob m) {
                    route=m.getNavigation().createPath(at,2);
                    if (route==null || !route.canReach()) {
                        route=null;
                        if (!clear(level,at)) continue;
                    }
                } else if (!clear(level,at)) continue;
            }
            bell=at;
            return;
        }
    }

    private boolean alarm(ServerLevel level) {
        if (++alarmTicks<=90 && level.hasChunkAt(bell) && level.getBlockState(bell).is(Blocks.BELL)) {
            var at=Vec3.atCenterOf(bell);
            if (host.distanceToSqr(at)>9 || !clear(level,bell)) {
                if (walk(at)) return true;
                // An alarm across open air is not worth abandoning the post.
                bell=null;
                halt();
                return false;
            }
            combat.face(at);
            host.swing(InteractionHand.MAIN_HAND,host.getMainHandItem().getAttackAnimation(),true);
            ((BellBlock)Blocks.BELL).attemptToRing(host,level,bell,host.getDirection());
        }
        stop();
        bell=null;
        return false;
    }

    void stop() {
        combat.cancel();
        halt();
    }

    private void halt() {
        host.setDeltaMovement(0,host.getDeltaMovement().y,0);
        route=null;
    }

    private boolean walk(Vec3 to) {
        if (route!=null) {
            while (!route.isDone() && route.getNextEntityPos(host).subtract(host.position()).horizontalDistanceSqr()<.36)
                route.advance();
            if (!route.isDone()) to=route.getNextEntityPos(host);
        }
        var step=to.subtract(host.position()).horizontal().normalize().scale(host instanceof Draugr ? Draugr.PACE : .24);
        // The actual royal ledge is only two tiles wide. Check under the next
        // footfall, even for a partial path or a straight-line fallback.
        if (marksman && step.horizontalDistanceSqr()>0) {
            var next=host.position().add(step);
            var foot=new AABB(next.x-.04,next.y-.49,next.z-.04,next.x+.04,next.y+.01,next.z+.04);
            if (!host.onGround() || host.level().noBlockCollision(host,foot)) {
                halt();
                return false;
            }
        }
        double dy=host.horizontalCollision && host.onGround() && !(host instanceof SpoulGhoul)
                ? .42 : host.getDeltaMovement().y;
        host.setDeltaMovement(step.x,dy,step.z);
        combat.face(to.add(0,host.getEyeHeight(),0));
        return true;
    }
}
