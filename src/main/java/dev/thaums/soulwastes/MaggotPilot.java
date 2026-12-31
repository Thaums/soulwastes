package dev.thaums.soulwastes;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ChargedProjectiles;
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
    private int age, attack, remedy, idle, alarmTicks;
    private boolean checked, ranged;
    private BlockPos bell;
    private Path route;

    MaggotPilot(LivingEntity host) {
        this.host=host;
        cancelAttack();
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
        if (attack>0) attack--;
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
        if (!checked && goal!=null) {
            checked=true;
            findBell(level);
        }
        if (bell!=null && alarm(level)) return goal;
        if (goal==null) {
            stop();
            return null;
        }
        if (remedy==0 && host.getHealth()<host.getMaxHealth()*.6f) {
            remedy=20;
            if (new HostKit(host).recover()) {
                host.playSound(SoundEvents.GENERIC_DRINK,1,.9f);
                cancelAttack();
                remedy=100;
                attack=15;
            }
        }
        double distance=host.distanceToSqr(goal);
        boolean visible=host.hasLineOfSight(goal);
        if ((age-1)%10==0) {
            boolean next=new HostKit(host).equip(distance>16);
            if (ranged!=next) cancelAttack();
            ranged=next;
        }
        if (visible && distance<=(ranged ? 196 : 4.5)) {
            halt();
            face(goal.getEyePosition());
            if (ranged) {
                if (attack==0) aim(level,goal);
            } else {
                attacking(true);
                if (attack==0) {
                    strike(level,host,goal);
                    attack=20;
                }
            }
        } else {
            cancelAttack();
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

    private void findBell(ServerLevel level) {
        var here=host.blockPosition();
        // Bound the search to loaded sections of this floor, once per pilot.
        for (var pos : BlockPos.withinManhattan(here,12)) {
            if (Math.abs(here.getY()-pos.getY())>3 || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.BELL)) continue;
            var at=pos.immutable();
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
                walk(at);
                return true;
            }
            face(at);
            host.swing(InteractionHand.MAIN_HAND,host.getMainHandItem().getAttackAnimation(),true);
            ((BellBlock)Blocks.BELL).attemptToRing(host,level,bell,host.getDirection());
        }
        stop();
        bell=null;
        return false;
    }

    // The usual attack goals are suspended. Their synchronized flags still
    // drive the skeleton, zombie and pillager renderers on tracking clients.
    private void attacking(boolean active) {
        if (host instanceof Mob mob) mob.setAggressive(active);
        if (host instanceof SpoulGhoul ghoul) ghoul.pilotAttack(active);
    }

    void cancelAttack() {
        if (host.isUsingItem()) host.stopUsingItem();
        if (host instanceof CrossbowAttackMob archer) archer.setChargingCrossbow(false);
        attacking(false);
    }

    private void aim(ServerLevel level, LivingEntity goal) {
        var weapon=host.getMainHandItem();
        boolean crossbow=weapon.getItem() instanceof CrossbowItem;
        if (!crossbow && !(weapon.getItem() instanceof BowItem)) {
            cancelAttack();
            ranged=false;
            return;
        }
        int draw=crossbow ? CrossbowItem.getChargeDuration(weapon,host) : 20;
        if (crossbow && CrossbowItem.isCharged(weapon)) draw=0;
        if (draw>0) {
            if (!host.isUsingItem()) {
                attacking(true);
                host.startUsingItem(InteractionHand.MAIN_HAND);
                if (host instanceof CrossbowAttackMob archer) archer.setChargingCrossbow(crossbow);
                return;
            }
            if (host.getTicksUsingItem()<draw) return;
        }
        // Stop before vanilla's next use tick can auto-load. HostKit owns
        // the ammunition, including items in a vacated player's saved pack.
        cancelAttack();
        ranged=shoot(level,goal);
        attack=ranged ? Math.max(7,32-draw) : 5;
    }

    void stop() {
        cancelAttack();
        halt();
    }

    private void halt() {
        host.setDeltaMovement(0,host.getDeltaMovement().y,0);
        route=null;
    }

    private void walk(Vec3 to) {
        if (route!=null) {
            while (!route.isDone() && route.getNextEntityPos(host).subtract(host.position()).horizontalDistanceSqr()<.36)
                route.advance();
            if (!route.isDone()) to=route.getNextEntityPos(host);
        }
        var step=to.subtract(host.position()).horizontal().normalize().scale(host instanceof Draugr ? Draugr.PACE : .24);
        double dy=host.horizontalCollision && host.onGround() ? .42 : host.getDeltaMovement().y;
        host.setDeltaMovement(step.x,dy,step.z);
        face(to.add(0,host.getEyeHeight(),0));
    }

    private void face(Vec3 to) {
        var diff=to.subtract(host.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-diff.x,diff.z));
        host.setYRot(yaw);
        host.setYHeadRot(yaw);
        host.setYBodyRot(yaw);
        host.setXRot((float)-Math.toDegrees(Math.atan2(diff.y,diff.horizontalDistance())));
    }

    static void strike(ServerLevel level,LivingEntity host,LivingEntity target) {
        host.swing(InteractionHand.MAIN_HAND,host.getMainHandItem().getAttackAnimation(),true);
        if (host instanceof Mob m && m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)!=null)
            m.doHurtTarget(level,target);
        else target.hurtServer(level,host.damageSources().mobAttack(host),host.getMainHandItem().isEmpty() ? 3 : 6);
    }

    private boolean shoot(ServerLevel level,LivingEntity goal) {
        var kit=new HostKit(host);
        var weapon=kit.weapon();
        var ammo=kit.arrow();
        if (weapon.getItem() instanceof CrossbowItem crossbow) {
            if (!CrossbowItem.isCharged(weapon)) {
                if (ammo.isEmpty()) return false;
                weapon.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(ItemStackTemplate.fromNonEmptyStack(ammo,1)));
                ammo.shrink(1);
            }
            crossbow.performShooting(level,host,InteractionHand.MAIN_HAND,weapon,1.9f,4,goal);
        } else if (weapon.getItem() instanceof BowItem && !ammo.isEmpty()) {
            var arrow=ProjectileUtil.getMobArrow(host,ammo.copyWithCount(1),1,weapon);
            arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
            var diff=goal.getBoundingBox().getCenter().subtract(arrow.position());
            arrow.shoot(diff.x,diff.y+.16*diff.horizontalDistance(),diff.z,1.65f,4);
            if (!level.addFreshEntity(arrow)) return false;
            ammo.shrink(1);
            weapon.hurtAndBreak(1,host,InteractionHand.MAIN_HAND);
            host.playSound(SoundEvents.SKELETON_SHOOT,1,1);
        } else return false;
        kit.save();
        return true;
    }
}
