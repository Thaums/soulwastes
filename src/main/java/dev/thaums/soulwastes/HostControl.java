package dev.thaums.soulwastes;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static dev.thaums.soulwastes.SoulWastes.*;

final class HostControl {
    // A world autosave may catch a session midway through controlling a mob.

    static void recover(LivingEntity target) {
        if (!target.hasAttached(FLAGS) || Spirits.occupied(target)) return;
        int flags = target.removeAttached(FLAGS);
        if (target instanceof Mob m) m.setNoAi((flags & 1) != 0);
        target.setNoGravity((flags & 2) != 0);
        target.setSilent((flags & 4) != 0);
    }

    static void remember(LivingEntity e) {
        e.setAttached(FLAGS, (e instanceof Mob m && m.isNoAi() ? 1 : 0)
                | (e.isNoGravity() ? 2 : 0) | (e.isSilent() ? 4 : 0));
    }

    final LivingEntity target;
    private final ServerPlayer owner;
    private final int form;
    private int handSlot;

    HostControl(LivingEntity target, ServerPlayer owner) {
        this.target = target;
        this.owner = owner;
        // Decide once, while the host still has its equipment.
        form = classify();
        remember(target);
    }

    static boolean available(LivingEntity e) {
        if (!e.isAlive() || e.isPassenger() || e.isVehicle() || SoulWastes.form(e) == LOOSE ||
                e.getType() == EntityTypes.WITHER || e.getType() == EntityTypes.ENDER_DRAGON) return false;
        return Spirits.owner(e) != null || e instanceof ArmorStand stand && !stand.isMarker()
                || e instanceof Mob && (e.hasAttached(EMPTY) || e.typeHolder().is(EntityTypeTags.UNDEAD));
    }

    int form() { return form; }

    private int classify() {
        if (owner != null) return BORROWED;
        if (target instanceof Zombie) return ZOMBIE;
        if (target instanceof Villager) return VILLAGER;
        if (target instanceof ArmorStand || target instanceof AbstractPiglin
                || target.typeHolder().is(EntityTypeTags.SKELETONS) || target.typeHolder().is(EntityTypeTags.ILLAGER))
            return EQUIPPED;
        for (var slot : Possessions.GEAR)
            if (!target.getItemBySlot(slot).isEmpty()) return EQUIPPED;
        return MOB;
    }

    boolean canFly() {
        var type = target.getType();
        return type == EntityTypes.GHAST || type == EntityTypes.BLAZE || type == EntityTypes.VEX ||
                type == EntityTypes.BAT || type == EntityTypes.PHANTOM || type == EntityTypes.ALLAY ||
                type == EntityTypes.PARROT || type == EntityTypes.BEE;
    }

    boolean ignore(DamageSource source) {
        return source.is(DamageTypes.FALL) && (target.getType() == EntityTypes.CHICKEN || canFly())
                || source.is(DamageTypeTags.IS_FIRE) && target.fireImmune();
    }

    private void adjust(ServerPlayer p, Holder<Attribute> attribute, double multiplier) {
        var instance = p.getAttribute(attribute);
        if (instance != null) instance.addOrUpdateTransientModifier(new AttributeModifier(
                id("possession"), multiplier - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    void start(ServerPlayer p) {
        target.stopUsingItem();
        if (target instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setTarget(null);
        }
        target.setNoGravity(true);
        target.setDeltaMovement(Vec3.ZERO);
        if (form() == ZOMBIE) {
            adjust(p, Attributes.MOVEMENT_SPEED, 0.65);
            adjust(p, Attributes.ENTITY_INTERACTION_RANGE, 0.55);
        } else if (target.getType() == EntityTypes.CHICKEN) {
            adjust(p, Attributes.ATTACK_DAMAGE, 0.25);
            adjust(p, Attributes.GRAVITY, 0.32);
        } else if (target instanceof ArmorStand) {
            adjust(p, Attributes.MOVEMENT_SPEED, 0);
        } else if (form() == MOB && target.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
            adjust(p, Attributes.ATTACK_DAMAGE, Math.clamp(target.getAttributeValue(Attributes.ATTACK_DAMAGE), 1, 15));
        }
        adjust(p, Attributes.SCALE, Math.clamp(target.getBbHeight() / 1.8, 0.4, 2.2));
        p.teleportTo(target.getX(), target.getY(), target.getZ());
        handSlot = Possessions.borrow(p, target, owner);
    }

    void tick(ServerPlayer p) {
        if (target instanceof ArmorStand) adjust(p, Attributes.MOVEMENT_SPEED, p.onGround() ? 0 : 0.8);
        if (usesHostGear(p)) Possessions.limitInventory(p, target, handSlot);
        if (owner != null) Possessions.display(target, p);
        target.snapTo(p.position(), p.getYRot(), p.getXRot());
        target.setYHeadRot(p.getYRot());
        target.setYBodyRot(p.getYRot());
        target.setDeltaMovement(Vec3.ZERO);
        target.resetFallDistance();
    }

    void release(ServerPlayer p) {
        Possessions.relinquish(p, target, owner, handSlot);
        recover(target);
        for (var key : List.of(Attributes.SCALE, Attributes.ATTACK_DAMAGE, Attributes.GRAVITY,
                Attributes.ENTITY_INTERACTION_RANGE, Attributes.MOVEMENT_SPEED)) {
            var a = p.getAttribute(key);
            if (a != null) a.removeModifier(id("possession"));
        }
        p.refreshDimensions();
    }

    int ability(ServerPlayer p) {
        var type = target.getType();
        if (type == EntityTypes.GHAST || type == EntityTypes.BLAZE) {
            var fireball = new LargeFireball(p.level(), p, p.getLookAngle(), type == EntityTypes.BLAZE ? 0 : 1);
            fireball.setPos(p.getEyePosition().add(p.getLookAngle().scale(target.getBbWidth() / 2 + 0.8)));
            p.level().addFreshEntity(fireball);
            return 60;
        }
        if (type == EntityTypes.EVOKER) {
            Vec3 dir = p.getLookAngle().horizontal().normalize();
            for (int i = 1; i <= 8; i++) {
                Vec3 pos = p.position().add(dir.scale(1.25 * i));
                p.level().addFreshEntity(new EvokerFangs(p.level(), pos.x, pos.y, pos.z,
                        (float)Math.atan2(dir.z, dir.x), i, p));
            }
            return 80;
        }
        return 0;
    }
}
