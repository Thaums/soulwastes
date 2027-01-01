package dev.thaums.soulwastes;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Ripper sound events and the timing of calls that follow the flying mob. */
final class RipperSounds {
    enum Cue {
        FRACTURE("fracture", 24, 0.85f), MANDIBLE("mandible", 20, 0.70f), WHEEZE("wheeze", 16, 0.60f),
        FLUTTER_SHORT("flutter_short", 16, 0.50f), FLUTTER_LONG("flutter_long", 16, 0.55f),
        NOTICE("notice", 24, 0.90f), RAGE("rage", 24, 0.90f), STRIKE("strike", 24, 0.95f),
        SWISH("swish", 16, 0.65f),
        HURT("hurt", 20, 1.0f), DEATH("death", 24, 1.0f);

        final SoundEvent sound;
        final int range;
        final float volume;

        Cue(String name, int range, float volume) {
            this.sound = SoundEvent.createFixedRangeEvent(SoulWastes.id("entity.ripper." + name), range);
            this.range = range;
            this.volume = volume;
        }
    }

    static void register() {
        for (var cue : Cue.values())
            Registry.register(BuiltInRegistries.SOUND_EVENT, cue.sound.location(), cue.sound);
    }

    // Keep sound timing independent of the random draws for patrols and combat.
    private final RandomSource random = RandomSource.create();
    private int nextVoice = 40 + random.nextInt(61), nextFlutter = 32 + random.nextInt(61);
    private int nextNotice, nextStrike, nextRage, busyUntil, stillTicks, movingTicks;
    private Vec3 heading = Vec3.ZERO;

    private void play(ServerLevel level, Ripper mob, Cue cue) {
        if (!mob.isSilent())
            level.playSound(null, mob, cue.sound, SoundSource.HOSTILE, cue.volume,
                    mob.callPitch() * (0.96f + random.nextFloat() * 0.08f));
    }

    // Give repeated samples a little variation without touching the mob's AI
    // random stream. The server picks the pitch once for all listeners.
    static float swishPitch(float pitch) {
        return pitch * ThreadLocalRandom.current().nextFloat(.94f, 1.06f);
    }

    // Committed attacks cut the air even if the target dodges. The player
    // or mob is the source so a moving claw stays audible to nearby players.
    static void swish(LivingEntity source, boolean heavy) {
        if (!source.isSilent() && source.level() instanceof ServerLevel level) {
            var cue=Cue.SWISH;
            level.playSound(null,source,cue.sound,source instanceof Ripper ? SoundSource.HOSTILE : SoundSource.PLAYERS,
                    cue.volume, swishPitch(heavy ? .83f : 1.04f));
        }
    }

    private static boolean raging(Ripper mob) {
        // A Regent stays red-eyed permanently and already has its own roar.
        return mob.getType() == WastesMobs.RIPPER
                && mob.getAttachedOrElse(WastesMobs.POSE, Ripper.IDLE) == Ripper.RAGE;
    }

    void notice(ServerLevel level, Ripper mob) {
        if (mob.tickCount < nextNotice || raging(mob)) return;
        play(level, mob, Cue.NOTICE);
        nextNotice = mob.tickCount + 80;
        busyUntil = Math.max(busyUntil, mob.tickCount + 34);
    }

    void strike(ServerLevel level, Ripper mob) {
        // The rage call covers repeated hits on an exposed soul.
        if (mob.tickCount < nextStrike || raging(mob)) return;
        play(level, mob, Cue.STRIKE);
        nextStrike = mob.tickCount + 38;
        nextRage = Math.max(nextRage, mob.tickCount + 32);
        nextNotice = Math.max(nextNotice, nextStrike);
        busyUntil = Math.max(busyUntil, nextStrike);
    }

    void tick(ServerLevel level, Ripper mob) {
        if (!mob.isAlive() || mob.isNoAi() || mob.isSilent()) return;
        int now = mob.tickCount;
        if (raging(mob)) {
            // Keep the cooldown across brief losses of sight. A call follows
            // the hunter and finishes before another can start.
            if (now >= nextRage) {
                play(level, mob, Cue.RAGE);
                nextRage = now + 68 + random.nextInt(23);
                busyUntil = now + 50;
                nextNotice = Math.max(nextNotice, busyUntil);
            }
            nextVoice = Math.max(nextVoice, now + 40);
            return;
        }
        boolean hunting = mob.inCombat();
        var motion = mob.getDeltaMovement();
        if (motion.lengthSqr() < 0.025 * 0.025) {
            movingTicks = 0;
            stillTicks++;
        } else {
            boolean takeoff = stillTicks >= 10;
            // Motion selects the next call. Repeated takeoffs must never shorten its cooldown.
            stillTicks = 0;
            movingTicks++;
            boolean turning = heading.dot(motion) < 0;
            if (takeoff || turning || movingTicks % 10 == 1) heading = motion;
            boolean burst = takeoff || turning;
            // Leave room for the next voice and avoid adding wings over combat cues.
            if (!hunting && now >= nextFlutter && now >= busyUntil && (burst || movingTicks >= 40)
                    && (mob.investigating() || nextVoice - now >= (burst ? 45 : 80))) {
                play(level, mob, burst ? Cue.FLUTTER_SHORT : Cue.FLUTTER_LONG);
                nextFlutter = now + (burst ? 110 : 150) + random.nextInt(61);
            }
        }

        if (hunting || mob.investigating()) {
            nextVoice = Math.max(nextVoice, now + 40);
            return;
        }
        if (now < nextVoice || now < busyUntil || (stillTicks < 20 && movingTicks < 8)) return;
        // Paired sentries should leave space for one another. Only scan when a call is due.
        if (!level.getEntitiesOfClass(Ripper.class, mob.getBoundingBox().inflate(9),
                r -> r != mob && r.isAlive() && !r.isSilent() && r.tickCount < r.sounds.busyUntil).isEmpty()) {
            nextVoice = now + 25 + random.nextInt(35);
            return;
        }
        boolean hovering = stillTicks >= 20;
        Cue voice = Cue.FRACTURE;
        if (hovering) voice = Cue.WHEEZE;
        else if (mob.patrolling() && random.nextInt(4) == 0) voice = Cue.MANDIBLE;
        play(level, mob, voice);
        busyUntil = now + 80;
        nextVoice = now + (hovering ? 200 : 160) + random.nextInt(81);
    }
}
