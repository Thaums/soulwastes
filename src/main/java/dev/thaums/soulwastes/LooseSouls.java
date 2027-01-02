package dev.thaums.soulwastes;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.thaums.soulwastes.SoulWastes.*;

final class LooseSouls {
    private static final Map<LivingEntity, LooseSouls> FLYING = new HashMap<>();
    final Mob soul, body;
    final boolean silent, noAi, claws;
    final Vec3 impulse;
    int age, freeTicks;

    private LooseSouls(Mob soul, Mob body, LivingEntity attacker, boolean claws) {
        this.soul = soul;
        this.body = body;
        silent = body.isSilent();
        noAi = body.isNoAi();
        this.claws = claws;
        var away = body.position().subtract(attacker.position()).horizontal();
        if (away.lengthSqr() < .01) away = Vec3.directionFromRotation(0, attacker.getYRot());
        impulse = away.normalize().scale(claws ? .42 : .75).add(0, claws ? .10 : .19, 0);
    }

    static boolean hasSoul(Mob body) {
        return body.isAlive() && form(body) == NORMAL && !(body instanceof LostSoul || body instanceof SoulLarva)
                && !body.hasAttached(EMPTY) && !Spirits.occupied(body)
                && !body.typeHolder().is(EntityTypeTags.UNDEAD) && body.getType() != EntityTypes.ENDER_DRAGON;
    }

    static boolean rip(Mob body, ServerPlayer attacker) {
        return !body.isPassenger() && !body.isVehicle() && eject(body, attacker, false);
    }

    static boolean eject(Mob body, LivingEntity attacker, boolean claws) {
        if (!(body.level() instanceof ServerLevel level) || !hasSoul(body)) return false;
        if (body instanceof Ripper ripper && !ripper.vulnerable()) return false;
        Entity copy = body.getType().create(level, EntitySpawnReason.TRIGGERED);
        if (!(copy instanceof Mob soul)) return false;
        soul.setAttached(FORM, LOOSE);
        if (body instanceof Ripper r && soul instanceof Ripper spirit) r.copySpiritAppearance(spirit);
        soul.snapTo(body.position(), body.getYRot(), body.getXRot());
        soul.setYHeadRot(body.getYHeadRot());
        soul.setYBodyRot(body.yBodyRot);
        soul.setBaby(body.isBaby());
        soul.setNoAi(true);
        soul.setNoGravity(true);
        soul.setSilent(true);
        soul.setPersistenceRequired();
        soul.noPhysics = true;
        soul.setCustomName(body.getCustomName());
        if (!level.addFreshEntity(soul)) return false;
        FLYING.put(soul, new LooseSouls(soul, body, attacker, claws));
        empty(body);
        Spirits.burst(soul);
        Ripper.noticeSoul(level, soul, attacker);
        return true;
    }

    // The original body keeps its inventory. The loose copy receives no gear.
    static void empty(Mob body) {
        if (body instanceof Ripper ripper) {
            ripper.standDown();
            // Only the pose survives extraction, never the bell's vulnerability window.
            ripper.pose(Ripper.STUNNED);
        }
        body.stopRiding();
        body.ejectPassengers();
        body.setAttached(EMPTY, true);
        body.setNoAi(true);
        body.setSilent(true);
        body.setTarget(null);
        body.getNavigation().stop();
        body.setDeltaMovement(Vec3.ZERO);
    }

    static boolean consume(LivingEntity target) {
        var loose = FLYING.get(target);
        if (loose == null) return false;
        target.playSound(net.minecraft.sounds.SoundEvents.SOUL_ESCAPE, 1, 0.6f);
        loose.end(false);
        return true;
    }

    static void slay(LivingEntity target, ServerPlayer attacker) {
        if (consume(target)) SoulScythe.spend(attacker);
    }

    private void end(boolean restore) {
        FLYING.remove(soul);
        if (restore && body.isAlive()) {
            FuneralProcession.interrupt(body);
            Burial.wake(body);
            Spirits.boot(body);
            body.removeAttached(EMPTY);
            body.setNoAi(noAi);
            body.setSilent(silent);
            if (body instanceof Ripper ripper) ripper.standDown();
            Spirits.burst(body);
        }
        soul.discard();
    }

    static void tick() {
        for (var pair : List.copyOf(FLYING.values())) pair.step();
    }

    private void step() {
        ++age;
        // Do not spend the return delay in the Regent's hands. On release
        // the body has time to fall before the spirit can take control.
        if (claws && Spirits.carried(body)) freeTicks=0;
        else ++freeTicks;
        var current = Spirits.physical(body);
        if (age % 20 == 1 && body.isAlive() && current.level() instanceof ServerLevel level) {
            level.getChunkSource().addTicketWithRadius(ANCHOR, current.chunkPosition(), 2);
            level.getChunkSource().addTicketWithRadius(ANCHOR, soul.chunkPosition(), 2);
        }
        if (!soul.isAlive() || freeTicks > 400 || current.level() != soul.level()) { end(true); return; }
        if (!body.isAlive()) {
            if (body.isRemoved() && !body.isDeadOrDying()) { end(true); return; }
            if (age > 100) { end(false); return; }
        }
        // A claw strike should expose the soul in the room, not launch it
        // through a low ceiling. Keep the scythe's longer flight unchanged.
        boolean returning = freeTicks > 48;
        Vec3 move = returning ? current.position().subtract(soul.position()).normalize().scale(.16)
                : age <= (claws ? 12 : 16) ? impulse : Vec3.ZERO;
        if (claws && age <= 12 && !soul.level().noCollision(soul, soul.getBoundingBox().move(move))) {
            move = move.horizontal();
            if (!soul.level().noCollision(soul, soul.getBoundingBox().move(move))) {
                move = new Vec3(0, impulse.y, 0);
                if (!soul.level().noCollision(soul, soul.getBoundingBox().move(move))) move = Vec3.ZERO;
            }
        }
        soul.setDeltaMovement(Vec3.ZERO);
        soul.setPos(soul.position().add(move));
        if (age % 3 == 0) ((ServerLevel)soul.level()).sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                soul.getX(), soul.getY() + soul.getBbHeight() * 0.5, soul.getZ(), claws ? 1 : 3, 0.2, 0.3, 0.2, 0);
        if (returning && body.isAlive() && soul.distanceToSqr(current) < 0.65) end(true);
    }

    static void reclaim(LivingEntity target) {
        for (var pair : List.copyOf(FLYING.values())) {
            if (pair.body == target) pair.end(true);
        }
    }

    static void stop() {
        for (var pair : List.copyOf(FLYING.values())) pair.end(true);
    }
}
