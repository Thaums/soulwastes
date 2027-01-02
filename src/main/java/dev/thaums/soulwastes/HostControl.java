package dev.thaums.soulwastes;

import dev.thaums.soulwastes.mixin.DetachedEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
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
        if (!target.hasAttached(FLAGS) || Spirits.occupied(target) || Burial.resting(target)) return;
        int flags = target.removeAttached(FLAGS);
        if (target instanceof Mob m) m.setNoAi((flags & 1) != 0);
        target.setNoGravity((flags & 2) != 0);
        target.setSilent((flags & 4) != 0);
    }

    static void remember(LivingEntity e) {
        e.setAttached(FLAGS, (e instanceof Mob m && m.isNoAi() ? 1 : 0)
                | (e.isNoGravity() ? 2 : 0) | (e.isSilent() ? 4 : 0));
    }

    // The detached object preserves mob-specific state. It never ticks, collides
    // or gets sent as another entity while the player is wearing this form.
    final LivingEntity target;
    final String claim;
    private final int form;
    final ClawCombat claws;

    HostControl(LivingEntity target, String claim) {
        this(target, claim, classify(target, claim));
    }

    private HostControl(LivingEntity target, String claim, int form) {
        this.target = target;
        this.claim = claim;
        // Old saves stored unequipped Rippers as handless MOB hosts.
        claws = target instanceof Ripper ? new ClawCombat() : null;
        this.form = claws != null ? EQUIPPED : form;
    }

    static boolean available(LivingEntity e) {
        if (!e.isAlive() || Spirits.carried(e) || e.isPassenger() || e.isVehicle() || SoulWastes.form(e) == LOOSE ||
                e.getType() == EntityTypes.WITHER || e.getType() == EntityTypes.ENDER_DRAGON) return false;
        return Spirits.owner(e) != null || e instanceof ArmorStand stand && !stand.isMarker()
                || e instanceof Mob && (e.hasAttached(EMPTY) || e.typeHolder().is(EntityTypeTags.UNDEAD));
    }

    static boolean vacant(LivingEntity e) {
        return available(e) && !Spirits.occupied(e);
    }

    int form() { return form; }

    private static int classify(LivingEntity target, String claim) {
        if (claim != null) return BORROWED;
        if (target instanceof Zombie) return ZOMBIE;
        if (target instanceof Villager) return VILLAGER;
        if (target instanceof Draugr || target instanceof ArmorStand || target instanceof AbstractPiglin || target.getType() == EntityTypes.ENDERMAN
                || target.getType() == EntityTypes.ALLAY || target.getType() == EntityTypes.VEX
                || target.getType() == EntityTypes.WITCH || target.getType() == EntityTypes.WANDERING_TRADER
                || target.typeHolder().is(EntityTypeTags.SKELETONS) || target.typeHolder().is(EntityTypeTags.ILLAGER))
            return EQUIPPED;
        for (var slot : Possessions.GEAR)
            if (!target.getItemBySlot(slot).isEmpty()) return EQUIPPED;
        return MOB;
    }

    boolean canFly() {
        var type = target.getType();
        return target instanceof Ripper || type == EntityTypes.GHAST || type == EntityTypes.BLAZE || type == EntityTypes.VEX ||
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
        if (target instanceof SpoulGhoul ghoul) ghoul.onPossessed();
        if (target instanceof Draugr d) d.posture(Draugr.ACTIVE);
        target.stopUsingItem();
        if (target instanceof Mob mob) mob.setTarget(null);
        if (claim == null) {
            BodyExperience.load(p, target);
            Possessions.borrow(p, target);
        }
        else for (var slot : Possessions.GEAR) target.setItemSlot(slot, ItemStack.EMPTY);
        // Remove from the world's entity manager without killing the mob, firing
        // death effects or clearing its brain. Its UUID returns with it on exit.
        target.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION);
        ((DetachedEntity)target).soulwastes$revive();
        p.teleportTo(target.getX(), target.getY(), target.getZ());
        p.setRemainingFireTicks(target.getRemainingFireTicks());
        target.clearFire();
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
        target.saveWithoutId(out);
        CompoundTag data = out.buildResult();
        data.putString("id", EntityType.getKey(target.getType()).toString());
        data.putInt("soulwastes_form", form);
        if (claim != null) data.putString("soulwastes_claim", claim);
        p.setAttached(STOWED, data);
        apply(p);
    }

    static HostControl restore(ServerPlayer p, CompoundTag data) {
        var in = TagValueInput.create(ProblemReporter.DISCARDING, p.registryAccess(), data);
        var entity = EntityType.by(in).flatMap(t -> EntityType.create(t, in, p.level(), EntitySpawnReason.LOAD));
        if (!(entity.orElse(null) instanceof LivingEntity target)) return null;
        return new HostControl(target, data.getString("soulwastes_claim").orElse(null), data.getIntOr("soulwastes_form", MOB));
    }

    void apply(ServerPlayer p) {
        p.setAttached(FORM, form);
        p.setAttached(HOST, target.getType());
        // A legacy save can already have a pilot inside a Ripper or Regent.
        // The pilot owns the inventory until release, including migrated gear.
        if (target instanceof Ripper r && r.issuedCloak()!=null
                && target.getItemBySlot(EquipmentSlot.CHEST).is(r.issuedCloak())) {
            if (p.getItemBySlot(EquipmentSlot.CHEST).isEmpty())
                p.setItemSlot(EquipmentSlot.CHEST, target.getItemBySlot(EquipmentSlot.CHEST));
            target.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            var migrated = p.getAttachedOrThrow(STOWED).copy();
            migrated.putBoolean("MantleIssued", true);
            p.setAttached(STOWED, migrated);
            p.inventoryMenu.broadcastFullState();
        }
        if (target instanceof Mannequin body) p.setAttached(PROFILE, body.getProfile());
        else {
            // Never send inventories, trades, UUIDs or arbitrary server NBT to observers.
            var look = new CompoundTag();
            var data = p.getAttachedOrThrow(STOWED);
            for (String key : List.of("Age", "IsBaby", "Variant", "variant", "Color", "color", "Sheared", "Size",
                    "VillagerData", "ShowArms", "Small", "Pose", "NoBasePlate", "CollarColor", "Pattern", "Type", Draugr.WARD_LOOK)) {
                var value = data.get(key);
                if (value != null) look.put(key, value.copy());
            }
            if (target instanceof Ripper ripper && ripper.isGuard()) look.putBoolean(Ripper.GUARD_LOOK, true);
            p.setAttached(LOOK, look);
        }
        if (target instanceof Mob mob) {
            int ammo = (mob.canUseNonMeleeWeapon(new ItemStack(Items.BOW)) ? 1 : 0)
                    | (mob.canUseNonMeleeWeapon(new ItemStack(Items.CROSSBOW)) ? 2 : 0);
            p.setAttached(AMMO, ammo);
        }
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
        if (claws != null) claws.melee(p, target);
        adjust(p, Attributes.SCALE, Math.clamp(target.getBbHeight() / 1.8, 0.4, 2.2));
        p.refreshDimensions();
    }

    void tick(ServerPlayer p) {
        if (claws != null) claws.tick(p, target);
        if (target instanceof ArmorStand) adjust(p, Attributes.MOVEMENT_SPEED, p.onGround() ? 0 : 0.8);
        if (target.fireImmune()) p.clearFire();
        else if (target.is(EntityTypeTags.BURN_IN_DAYLIGHT) && !p.isCreative()) sunlight(p);
    }

    // Vanilla daylight rules at the player's actual eye position, with wear
    // applied directly to the helmet the player sees in the inventory.
    private void sunlight(ServerPlayer p) {
        if (p.isInWaterOrRain() || p.isInPowderSnow || p.wasInPowderSnow
                || !p.level().environmentAttributes().getValue(EnvironmentAttributes.MONSTERS_BURN, p.position())) return;
        float light = p.getLightLevelDependentMagicValue();
        if (light <= 0.5f || p.getRandom().nextFloat() * 30 >= (light - 0.4f) * 2
                || !p.level().canSeeSky(BlockPos.containing(p.getEyePosition()))) return;
        var helmet = p.getItemBySlot(EquipmentSlot.HEAD);
        if (helmet.isEmpty()) p.igniteForSeconds(8);
        else if (helmet.isDamageableItem()) helmet.hurtAndBreak(p.getRandom().nextInt(2), p, EquipmentSlot.HEAD);
    }

    void release(ServerPlayer p) {
        p.stopRiding();
        p.ejectPassengers();
        if (claim == null) {
            Possessions.relinquish(p, target);
            BodyExperience.store(p, target);
            ((DetachedEntity)target).soulwastes$level(p.level());
            target.snapTo(p.position(), p.getYRot(), p.getXRot());
            target.setYHeadRot(p.getYRot());
            target.setYBodyRot(p.getYRot());
            target.setDeltaMovement(Vec3.ZERO);
            target.setRemainingFireTicks(p.getRemainingFireTicks());
            target.resetFallDistance();
            if (target instanceof Draugr d) d.rest();
            if (!p.level().addFreshEntity(target)) {
                Possessions.dropCargo(target);
                for (var slot : Possessions.GEAR) Possessions.spill(p, target.getItemBySlot(slot), p.position());
            }
        } else Spirits.vacate(p, claim);
        p.clearFire();
        p.removeAttached(STOWED);
        clearForm(p);
    }

    static void clearForm(ServerPlayer p) {
        p.removeAttached(HOST);
        p.removeAttached(WastesMobs.ACTION);
        p.removeAttached(WastesMobs.FEEDING);
        p.removeAttached(AMMO);
        p.removeAttached(PROFILE);
        p.removeAttached(LOOK);
        for (var key : List.of(Attributes.SCALE, Attributes.ATTACK_DAMAGE, Attributes.GRAVITY,
                Attributes.ENTITY_INTERACTION_RANGE, Attributes.MOVEMENT_SPEED)) {
            var a = p.getAttribute(key);
            if (a != null) a.removeModifier(id("possession"));
        }
        p.refreshDimensions();
    }

    int ability(ServerPlayer p) {
        var type = target.getType();
        if (target instanceof Regent) {
            if (!useAbility(p) || !p.isAlive() || p.isSpectator()) return 0;
            claws.sweep(p);
            for (var e : p.level().getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(4),
                    m -> !(m instanceof Ripper) && p.hasLineOfSight(m)))
                e.hurtServer(p.level(),p.damageSources().playerAttack(p),8);
            p.playSound(RipperSounds.Cue.STRIKE.sound,1,0.72f);
            return 40;
        }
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
