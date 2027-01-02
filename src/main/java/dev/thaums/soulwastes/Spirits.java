package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.thaums.soulwastes.SoulWastes.*;

final class Spirits {
    private static final TagKey<DamageType> AFFECTS_SOULS=TagKey.create(Registries.DAMAGE_TYPE,id("affects_souls"));
    static final int FULL = 2400;
    private static final Map<ServerPlayer, Spirits> ACTIVE = new HashMap<>();
    private static final Set<ServerPlayer> PENDING = new HashSet<>();
    private static final AttachmentType<Spirits> OWNER = AttachmentRegistry.create(id("owner"));
    private static final AttachmentType<Spirits> PILOT = AttachmentRegistry.create(id("pilot"));

    final ServerPlayer player;
    final String origin; // Null for the amulet's final flight.
    Mannequin body; // Present only while our own body is vacant.
    final boolean flying;
    HostControl host;
    FuneralProcession procession;

    static boolean carried(LivingEntity body) {
        return body.hasAttached(WastesMobs.BEARER);
    }
    int preservation = FULL;
    int reclaimDelay;
    int flashTicks, phaseTicks, phaseDelay, abilityDelay;
    boolean forwarding;

    private Spirits(ServerPlayer p, String origin) {
        player = p;
        this.origin = origin;
        flying = p.isCreative() && p.getAbilities().flying;
    }

    static LivingEntity physical(LivingEntity target) {
        var pilot = target.getAttached(PILOT);
        return pilot != null ? pilot.player : target;
    }

    private void appear(BodyStore home) {
        if (home.pack().isEmpty()) return;
        ServerLevel level = player.level().getServer().getLevel(home.dimension());
        if (level == null) level = player.level();
        var mannequin = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.TRIGGERED);
        if (mannequin == null) return;
        mannequin.snapTo(home.point(), home.yaw(), 0);
        mannequin.setComponent(DataComponents.PROFILE, player.getProfile());
        mannequin.setCustomName(player.getName());
        mannequin.setYHeadRot(home.yaw());
        mannequin.setSilent(true);
        mannequin.setAttached(FORM, BODY);
        mannequin.setAttached(OWNER, this);
        Possessions.display(mannequin, home);
        level.getChunkSource().addTicketWithRadius(ANCHOR, mannequin.chunkPosition(), 2);
        level.getChunkAt(mannequin.blockPosition());
        if (level.addFreshEntity(mannequin)) {
            body=mannequin;
            Burial.restoreMannequin(body);
        }
    }

    void rememberBody() {
        if (body == null) return;
        var home = BodyStore.get(player, origin);
        if (home != null && (!home.point().equals(body.position()) || home.dimension() != body.level().dimension()))
            BodyStore.put(player, origin, home.update(body, home.pack().orElseThrow()));
    }

    private void hideBody() {
        if (procession!=null) procession.release();
        if (body == null) return;
        LostSouls.release(body);
        body.removeAttached(OWNER);
        body.discard();
        body = null;
    }


    static void queue(ServerPlayer p) { PENDING.add(p); }
    static Spirits of(ServerPlayer p) { return ACTIVE.get(p); }
    static boolean occupied(LivingEntity target) { return target.hasAttached(PILOT) || LostSouls.occupied(target); }
    static ServerPlayer owner(LivingEntity entity) {
        Spirits owner = entity.getAttached(OWNER);
        return owner == null ? null : owner.player;
    }

    static boolean tearOut(ServerPlayer player) {
        SpoulGhoul.release(player);
        var s = of(player);
        if (s == null) return separate(player, false);
        if (s.host == null) return false;
        s.leave(false);
        return true;
    }

    static boolean separate(ServerPlayer p, boolean finalFlight) {
        if (p.isSpectator() || !p.isAlive() || ACTIVE.containsKey(p)) return false;
        SpoulGhoul.release(p);
        p.stopRiding();
        p.ejectPassengers();
        String key = finalFlight ? null : UUID.randomUUID().toString();
        Spirits s = new Spirits(p, key);
        var pack = Possessions.take(p);
        if (finalFlight) {
            p.setAttached(PACK, pack);
            // Final flight leaves no recoverable body. Settle XP at the lethal hit.
            if (p.level().getGameRules().get(GameRules.KEEP_INVENTORY)) BodyExperience.store(p, p);
            else BodyExperience.take(p).drop(p.level(), p.position());
        } else {
            var home = BodyStore.at(p, p.getInventory().getSelectedSlot(), pack, BodyExperience.take(p));
            s.appear(home);
            if (s.body == null) {
                Possessions.give(p, pack);
                home.experience().orElseThrow().apply(p);
                return false;
            }
            BodyStore.put(p, key, home);
            p.setAttached(ORIGIN, key);
        }
        ACTIVE.put(p, s);
        p.setAttached(FORM, finalFlight ? AFTERLIFE : FREE);
        p.setAttached(METER, 100);
        p.clearFire();
        // Leave the ground so vanilla does not immediately cancel flight on landing.
        if (p.level().noCollision(p, p.getBoundingBox().expandTowards(0, 0.65, 0)))
            p.teleportTo(p.getX(), p.getY() + 0.65, p.getZ());
        s.flight(true);
        burst(p);
        p.sendOverlayMessage(Component.translatable(finalFlight ? "soulwastes.final" : "soulwastes.free"));
        return true;
    }

    static void burst(Entity entity) {
        if (entity.level() instanceof ServerLevel level)
            level.sendParticles(ParticleTypes.SOUL, entity.getX(), entity.getY() + 0.9, entity.getZ(), 12, 0.35, 0.45, 0.35, 0.035);
        entity.playSound(SoundEvents.SOUL_ESCAPE, 0.8f, 1.2f);
    }

    void flight(boolean flight) {
        var a = player.getAbilities();
        player.gameMode().updatePlayerAbilities(a);
        a.mayfly = flight || a.mayfly;
        a.flying = flight || (a.mayfly && flying);
        player.resetFallDistance();
        player.onUpdateAbilities();
    }

    static void enter(ServerPlayer p, LivingEntity target) {
        Spirits s = of(p);
        if (s == null || s.origin == null || s.host != null || !target.isAlive() ||
                target.level() != p.level() || p.distanceToSqr(target) > 25 || !p.hasLineOfSight(target)) return;
        if (carried(target)) return;
        // A displaced owner may still reclaim by reaching their physical body.
        if (target instanceof ServerPlayer other) {
            var invader = of(other);
            if (invader == null || invader.host == null || !s.origin.equals(invader.host.claim)) return;
            invader.leave(true);
            if (s.body != null) s.finish(false);
            return;
        }
        if (target == s.body) {
            if (LostSouls.occupied(target)) {
                p.sendOverlayMessage(Component.translatable("soulwastes.punch_body"));
                return;
            }
            if (s.reclaimDelay > 0 && p.getBoundingBox().intersects(target.getBoundingBox())) return;
            s.finish(false);
            return;
        }
        if (!HostControl.vacant(target)) return;
        Spirits owner = target.getAttached(OWNER);
        if (owner != null) {
            if (!p.canHarmPlayer(owner.player) || owner.player.isCreative() || p.isCreative()) return;
            var home = BodyStore.get(p, owner.origin);
            if (home == null || home.pack().isEmpty()) return;
            BodyStore.put(p, owner.origin, BodyStore.at(target, home.slot(), null, BodyExperience.EMPTY));
            home.experience().orElseThrow().apply(p);
            owner.body = null;
            target.removeAttached(OWNER);
            Possessions.select(p, home.slot());
            Possessions.give(p, home.pack().get());
        }
        Burial.wake(target);
        s.host = new HostControl(target, owner == null ? null : owner.origin);
        target.setAttached(PILOT, s);
        p.setAttached(FORM, s.host.form());
        s.preservation = FULL;
        p.setAttached(REMAINING, FULL);
        p.setAttached(METER, 100);
        s.host.start(p);
        s.flight(s.host.canFly());
        var leave = Component.keybind("key.soulwastes.leave");
        p.sendOverlayMessage(s.host.claws != null
                ? Component.translatable("soulwastes.ripper_host", target.getName(), Component.keybind("key.soulwastes.rip"), leave)
                : Component.translatable("soulwastes.host", target.getName(), leave));
        burst(p);
    }

    static void vacate(ServerPlayer p, String claim) {
        var pack = Possessions.take(p);
        if (BodyStore.get(p, claim) == null) {
            // The displaced soul has since died. Its death must never eject the
            // pilot or clone the equipment into the old owner's new life.
            Possessions.drop(p.level(), pack, p.position());
            BodyExperience.take(p).drop(p.level(), p.position());
            return;
        }
        var home = BodyStore.at(p, p.getInventory().getSelectedSlot(), pack, BodyExperience.take(p));
        BodyStore.put(p, claim, home);
        for (var owner : ACTIVE.values()) {
            if (!claim.equals(owner.origin)) continue;
            owner.appear(home);
            if (owner.body != null) owner.body.setRemainingFireTicks(p.getRemainingFireTicks());
            break;
        }
    }

    static void boot(LivingEntity target) {
        Spirits invader = target.getAttached(PILOT);
        if (invader != null) invader.leave(true);
        LostSouls.release(target);
    }

    private void leave(boolean forced) {
        if (host == null) return;
        var old = host;
        host = null;
        old.target.removeAttached(PILOT);
        old.release(player);
        player.setAttached(FORM, FREE);
        flight(true);
        if (forced) {
            Phasing.launch(player, player.getLookAngle().scale(-1));
            player.sendOverlayMessage(Component.translatable("soulwastes.booted"));
        }
        burst(player);
    }

    static void exitHost(ServerPlayer p) {
        var s = of(p);
        if (s != null && s.host != null) s.leave(false);
    }

    static void ability(ServerPlayer p) {
        var s = of(p);
        if (s != null && s.host != null && s.abilityDelay <= 0) s.abilityDelay = s.host.ability(p);
    }

    private void finish(boolean died) {
        if (ACTIVE.remove(player) == null) return;
        leave(false);
        if (procession!=null) procession.release();
        rememberBody();
        var home = origin == null ? null : BodyStore.get(player, origin);
        hideBody();
        if (origin != null) BodyStore.put(player, origin, null);
        player.removeAttached(ORIGIN);
        player.removeAttached(REMAINING);
        player.removeAttached(FORM);
        player.removeAttached(METER);
        player.removeAttached(FLASH);
        flight(false);
        if (origin == null) {
            if (player.hasAttached(BODY_XP)) BodyExperience.load(player, player);
            Possessions.death(player, player.level(), player.position(), true, player.removeAttached(PACK));
        } else if (home != null && home.pack().isPresent()) {
            ServerLevel level = player.level().getServer().getLevel(home.dimension());
            if (level == null) level = player.level();
            Possessions.select(player, home.slot());
            var xp = home.experience().orElseThrow();
            if (died) {
                xp.onDeath(player, level, home.point());
                Possessions.death(player, level, home.point(), false, home.pack().get());
            } else {
                xp.apply(player);
                var point = home.point();
                player.teleportTo(level, point.x, point.y, point.z, Set.of(), player.getYRot(), player.getXRot(), true);
                Possessions.give(player, home.pack().get());
                burst(player);
            }
        }
    }

    static void recover(ServerPlayer p) {
        if (ACTIVE.containsKey(p)) return;
        String origin = p.getAttached(ORIGIN);
        if (origin == null) {
            if (p.hasAttached(PACK)) {
                if (p.hasAttached(BODY_XP)) BodyExperience.load(p, p);
                Possessions.give(p, p.removeAttached(PACK));
                p.gameMode().updatePlayerAbilities(p.getAbilities());
                p.onUpdateAbilities();
            }
            return;
        }
        var s = new Spirits(p, origin);
        var home = BodyStore.get(p, origin);
        if (home != null) {
            // Old versions kept XP on the pilot, even when controlling a mob.
            // Upgrade once, without touching a new save's active host XP.
            if (home.experience().isEmpty() && home.pack().isPresent()) {
                home = home.withExperience(BodyExperience.take(p));
                BodyStore.put(p, origin, home);
            }
            s.appear(home);
        }
        ACTIVE.put(p, s);
        s.preservation = p.getAttachedOrElse(REMAINING, FULL);
        p.setAttached(METER, Math.clamp((s.preservation + 23) / 24, 0, 100));
        if (p.hasAttached(STOWED)) s.host = HostControl.restore(p, p.getAttachedOrThrow(STOWED));
        if (s.host != null) {
            s.host.target.setAttached(PILOT, s);
            s.host.apply(p);
            s.flight(s.host.canFly());
        } else {
            p.removeAttached(STOWED);
            HostControl.clearForm(p);
            p.setAttached(FORM, FREE);
            s.flight(true);
        }
    }

    static void disconnect(ServerPlayer p) {
        SpoulGhoul.release(p);
        GlassPhasing.reset(p);
        PENDING.remove(p);
        var s = of(p);
        if (s == null) return;
        if (s.origin == null) {
            p.kill(p.level());
            return;
        }
        // A living mob's loose soul must still get its body back if the
        // pilot logs out before it arrives. A slain soul has no such claim.
        if (s.host != null) LooseSouls.reclaim(s.host.target);
        p.setAttached(REMAINING, s.preservation);
        // The player's actual inventory is already part of the vanilla save.
        // Only remove the temporary display, never return or transfer gear here.
        if (s.procession!=null) s.procession.release();
        s.rememberBody();
        s.hideBody();
        ACTIVE.remove(p);
        if (s.host != null) {
            s.host.target.removeAttached(PILOT);
            p.removeAttached(WastesMobs.ACTION);
        }
    }

    static void respawn(ServerPlayer old, ServerPlayer next, boolean alive) {
        if (!alive || of(old) == null) return;
        disconnect(old);
        // Returning through the End credits replaces the player entity.
        if (old.hasAttached(ORIGIN)) next.setAttached(ORIGIN, old.getAttachedOrThrow(ORIGIN));
        if (old.hasAttached(STOWED)) next.setAttached(STOWED, old.getAttachedOrThrow(STOWED));
        if (old.hasAttached(REMAINING)) next.setAttached(REMAINING, old.getAttachedOrThrow(REMAINING));
        recover(next);
    }

    static void stop() {
        for (var p : List.copyOf(ACTIVE.keySet())) disconnect(p);
        PENDING.clear();
    }

    static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayer p)) return true;
        var s = of(p);
        if (s != null) {
            s.finish(true);
            return true;
        }
        if (source.is(DamageTypes.GENERIC_KILL) || p.getItemBySlot(EquipmentSlot.HEAD).getItem() != AMULET) return true;
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        p.setHealth(Math.min(6, p.getMaxHealth()));
        if (!separate(p, true)) return true;
        if (p.getY() < p.level().getMinY())
            p.teleportTo(p.getX(), p.level().getMinY() + 3, p.getZ());
        return false;
    }

    // Only free souls use these damage rules. A larva in a vessel is
    // protected by the host's health and armor until the host dies.
    private static boolean soulDamage(LivingEntity target, DamageSource source) {
        if (source.is(AFFECTS_SOULS) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.OUTSIDE_BORDER)) return true;
        boolean melee = source.is(DamageTypeTags.IS_PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.SPEAR)
                || source.is(DamageTypes.MACE_SMASH);
        if (!melee && !source.is(DamageTypeTags.IS_PROJECTILE)) return false;
        // Arrows retain the firing weapon, and tridents carry their own stack.
        var weapon = source.getWeaponItem();
        boolean scythe = weapon != null && weapon.getItem() instanceof SoulScythe;
        var attacker = source.getDirectEntity();
        if (source.is(DamageTypes.PLAYER_ATTACK) && attacker instanceof ServerPlayer p && ghost(p)) return true;
        if (target instanceof LostSoul && melee && attacker instanceof Ripper r && SoulFeast.feeds(r)) {
            Ripper.ripSoul(target,r);
            return false;
        }
        if (target instanceof LostSoul && melee && (scythe || attacker instanceof Ripper || attacker instanceof SoulLarva)) {
            burst(target);
            target.discard();
            return false;
        }
        return scythe || weapon != null && weapon.isEnchanted();
    }

    static boolean damage(LivingEntity target, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) return true;
        if (carried(target)) return false;
        if (spectralMob(target)) return soulDamage(target, source);
        ServerPlayer attacker = source.getDirectEntity() instanceof ServerPlayer p ? p : null;
        boolean scythe = attacker != null && attacker.getMainHandItem().getItem() instanceof SoulScythe;
        if (source.is(DamageTypes.IN_WALL) && PhaseEffect.tier(target) > 0) return false;
        if (form(target) == LOOSE) {
            if (scythe) LooseSouls.slay(target, attacker);
            return false;
        }
        if (!LostSouls.allowHit(target, source)) return false;
        Spirits pilot = target.getAttached(PILOT);
        Spirits owner = target.getAttached(OWNER);
        if (pilot != null || owner != null) {
            Spirits receiver = pilot != null ? pilot : owner;
            if (attacker != null && (receiver.player == attacker || !attacker.canHarmPlayer(receiver.player))) return false;
            receiver.forward(source, amount, pilot == null);
            return false;
        }
        if (target instanceof ServerPlayer p && of(p) != null) {
            var s = of(p);
            if (s.forwarding) return true;
            if (s.host != null && scythe && amount > 0 && SoulScythe.charged(attacker)
                    && attacker != p && attacker.canHarmPlayer(p) && !p.isCreative()) {
                s.leave(true);
                SoulScythe.spend(attacker);
                return false;
            }
            if (s.host == null && !scythe && !(source.getEntity() instanceof Ripper || source.getEntity() instanceof SoulLarva)) return false;
            if (s.host != null && s.host.ignore(source)) return false;
            s.flash(false);
            return true;
        }
        if (scythe && SoulScythe.charged(attacker) && amount > 0) {
            if (target instanceof ServerPlayer p) {
                if (!attacker.canHarmPlayer(p) || p.isCreative() || p.isSpectator()) return false;
                if (!separate(p, false)) return true;
                Phasing.launch(p, p.position().subtract(attacker.position()));
            } else if (!(target instanceof Mob mob) || !LooseSouls.rip(mob, attacker)) return true;
            SoulScythe.spend(attacker);
            return false;
        }
        return true;
    }

    private void flash(boolean red) {
        player.setAttached(FLASH, red ? 1 : 2);
        flashTicks = 8;
    }

    private void forward(DamageSource source, float amount, boolean red) {
        if (forwarding) return;
        forwarding = true;
        try {
            if (player.hurtServer(player.level(), source, amount) && of(player) != null) flash(red);
        } finally {
            forwarding = false;
        }
    }

    static void tick() {
        // Use-item can repeat against the newly spawned mannequin before
        // the client receives the form change from eating a fruit.
        for (var p : PENDING) if (separate(p, false)) of(p).reclaimDelay = 10;
        PENDING.clear();
        for (var s : List.copyOf(ACTIVE.values())) if (of(s.player) == s) s.update();
    }

    private void attractMonsters() {
        // Only redirect monsters that hunt players. Leave neutral mobs and other
        // targets alone. The mannequin remains vulnerable when the owner flies away.
        for (var mob : body.level().getEntitiesOfClass(Monster.class, body.getBoundingBox().inflate(16))) {
            if (mob.isNoAi() || occupied(mob) || mob.getTarget() != null && mob.getTarget() != player) continue;
            if (mob.getTarget() != player && !(mob instanceof net.minecraft.world.entity.monster.zombie.Zombie)
                    && mob.getType() != EntityTypes.SKELETON && mob.getType() != EntityTypes.CREEPER
                    && mob.getType() != EntityTypes.WITHER_SKELETON) continue;
            if (mob.hasLineOfSight(body) && mob.canAttack(body)) mob.setTarget(body);
        }
    }

    private void update() {
        if (!player.isAlive()) { finish(true); return; }
        if (flashTicks > 0 && --flashTicks == 0) player.removeAttached(FLASH);
        if (abilityDelay > 0) abilityDelay--;
        if (reclaimDelay > 0) reclaimDelay--;
        if (procession!=null && !procession.valid()) procession.release();
        if (body != null) {
            if (!body.isAlive()) { player.kill(player.level()); return; }
            if (player.tickCount % 20 == 0) {
                rememberBody();
                ((ServerLevel)body.level()).getChunkSource().addTicketWithRadius(ANCHOR, body.chunkPosition(), 2);
                if (!player.isCreative()) attractMonsters();
            }
        }
        var abilities = player.getAbilities();
        if ((host == null || host.claws != null) && (!abilities.mayfly || !abilities.flying)) flight(true);
        if (host != null) {
            host.tick(player);
            return;
        }
        player.clearFire();
        player.setAirSupply(player.getMaxAirSupply());
        player.resetFallDistance();
        Phasing.tick(this);
        if (origin == null) preservation -= 6;
        else if (body == null) preservation--;
        else if (body.getItemBySlot(EquipmentSlot.HEAD).getItem() != AMULET)
            preservation -= body.level() == player.level() ? 1 + Math.min(12, (int)(player.distanceTo(body) / 16)) : 13;
        if (origin != null && player.tickCount % 20 == 0) player.setAttached(REMAINING, preservation);
        int percent = Math.clamp((preservation + 23) / 24, 0, 100);
        if (player.getAttachedOrElse(METER, -1) != percent) player.setAttached(METER, percent);
        if (preservation <= 0 && player.tickCount % 20 == 0) forward(player.damageSources().wither(), 4, false);
    }
}
