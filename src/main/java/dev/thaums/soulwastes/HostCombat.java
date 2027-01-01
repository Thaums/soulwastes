package dev.thaums.soulwastes;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.phys.Vec3;

/** Drives the held weapon while the host's normal attack goals are suspended.
 * Target choice, movement, inventory management and alarms belong to the pilot. */
final class HostCombat {
    private final LivingEntity host;
    private int cooldown;

    HostCombat(LivingEntity host) {
        this.host=host;
        cancel();
    }

    void tick() {
        if (cooldown>0) cooldown--;
    }

    void pause(int ticks) {
        cancel();
        cooldown=ticks;
    }

    // Return true while standing and attacking, false when the pilot needs to move.
    boolean engage(ServerLevel level, LivingEntity goal) {
        if (!host.hasLineOfSight(goal)) {
            cancel();
            return false;
        }
        var stack=host.getMainHandItem();
        boolean crossbow=stack.getItem() instanceof CrossbowItem;
        boolean ranged=(crossbow || stack.getItem() instanceof BowItem)
                && (host.isUsingItem() || crossbow && CrossbowItem.isCharged(stack) || !new HostKit(host).arrow().isEmpty());
        // A posted archer can cover the full extent of its pilot's sight.
        int range=host instanceof Draugr d && d.marksman() && LostSouls.brood(d) ? 24 : 14;
        if (host.distanceToSqr(goal)>(ranged ? range*range : 4.5)) {
            cancel();
            return false;
        }
        face(goal.getEyePosition());
        if (ranged) {
            if (cooldown==0) aim(level,goal,crossbow);
        } else {
            if (host.isUsingItem()) cancel();
            attacking(true);
            if (cooldown==0) {
                strike(level,goal);
                cooldown=20;
            }
        }
        return true;
    }

    // The usual attack goals are suspended. Their synchronized flags still
    // drive the skeleton, zombie and pillager renderers on tracking clients.
    private void attacking(boolean active) {
        if (host instanceof Mob mob) mob.setAggressive(active);
        if (host instanceof SpoulGhoul ghoul) ghoul.pilotAttack(active);
    }

    void cancel() {
        if (host.isUsingItem()) host.stopUsingItem();
        if (host instanceof CrossbowAttackMob archer) archer.setChargingCrossbow(false);
        attacking(false);
    }

    private void aim(ServerLevel level, LivingEntity goal, boolean crossbow) {
        var weapon=host.getMainHandItem();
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
        cancel();
        cooldown=shoot(level,goal) ? Math.max(7,32-draw) : 5;
    }

    void face(Vec3 to) {
        var diff=to.subtract(host.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-diff.x,diff.z));
        host.setYRot(yaw);
        host.setYHeadRot(yaw);
        host.setYBodyRot(yaw);
        host.setXRot((float)-Math.toDegrees(Math.atan2(diff.y,diff.horizontalDistance())));
    }

    private void strike(ServerLevel level,LivingEntity target) {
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
