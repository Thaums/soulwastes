package dev.thaums.soulwastes;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Ripper sound events and the timing of calls that follow the flying mob. */
final class RipperSounds {
    enum Cue {
        FRACTURE("fracture", 24, 0.85f), MANDIBLE("mandible", 20, 0.70f), WHEEZE("wheeze", 16, 0.60f),
        FLUTTER_SHORT("flutter_short", 16, 0.50f), FLUTTER_LONG("flutter_long", 16, 0.55f),
        NOTICE("notice", 24, 0.90f), STRIKE("strike", 24, 0.95f),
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
    private int nextVoice = 20 + random.nextInt(45), nextFlutter = 12 + random.nextInt(35);
    private int nextNotice, nextStrike, busyUntil, stillTicks, movingTicks;
    private Vec3 heading = Vec3.ZERO;

    private void play(ServerLevel level, Ripper mob, Cue cue) {
        if (!mob.isSilent())
            level.playSound(null, mob, cue.sound, SoundSource.HOSTILE, cue.volume, 0.96f + random.nextFloat() * 0.08f);
    }

    void notice(ServerLevel level, Ripper mob) {
        if (mob.tickCount < nextNotice) return;
        play(level, mob, Cue.NOTICE);
        nextNotice = mob.tickCount + 80;
        busyUntil = Math.max(busyUntil, mob.tickCount + 34);
    }

    void strike(ServerLevel level, Ripper mob) {
        // A Ripper can hit a loose spirit every 12 ticks, much faster than the clip.
        if (mob.tickCount < nextStrike) return;
        play(level, mob, Cue.STRIKE);
        nextStrike = mob.tickCount + 38;
        nextNotice = Math.max(nextNotice, nextStrike);
        busyUntil = Math.max(busyUntil, nextStrike);
    }

    void tick(ServerLevel level, Ripper mob, boolean hunting) {
        if (!mob.isAlive() || mob.isNoAi() || mob.isSilent()) return;
        int now = mob.tickCount;
        var motion = mob.getDeltaMovement();
        if (motion.lengthSqr() < 0.025 * 0.025) {
            movingTicks = 0;
            // Wait out a turn or a momentary stop before taking a breath.
            if (++stillTicks == 10 && now > 60 && nextVoice - now < 40)
                nextVoice = Math.min(nextVoice, now + random.nextInt(10));
        } else {
            boolean takeoff = stillTicks >= 10;
            // On a short out-and-back route the next long hover interval can
            // otherwise land on another rest every time, drowning out Fracture.
            if (takeoff) nextVoice = Math.min(nextVoice, now + 30 + random.nextInt(30));
            stillTicks = 0;
            movingTicks++;
            boolean turning = heading.dot(motion) < 0;
            if (takeoff || turning || movingTicks % 10 == 1) heading = motion;
            if (now >= nextFlutter && (takeoff || turning || movingTicks >= 40)) {
                boolean burst = takeoff || turning;
                play(level, mob, burst ? Cue.FLUTTER_SHORT : Cue.FLUTTER_LONG);
                nextFlutter = now + (burst ? 62 : 104) + random.nextInt(50);
            }
        }

        if (hunting || mob.investigating()) {
            nextVoice = Math.max(nextVoice, now + 40);
            return;
        }
        if (now < nextVoice || now < busyUntil || (stillTicks < 10 && movingTicks < 8)) return;
        // Paired sentries should leave space for one another. Only scan when a call is due.
        if (!level.getEntitiesOfClass(Ripper.class, mob.getBoundingBox().inflate(9),
                r -> r != mob && r.isAlive() && !r.isSilent() && r.tickCount < r.sounds.busyUntil).isEmpty()) {
            nextVoice = now + 25 + random.nextInt(35);
            return;
        }
        boolean hovering = stillTicks >= 10;
        Cue voice = Cue.FRACTURE;
        if (hovering) voice = Cue.WHEEZE;
        else if (mob.patrolling() && random.nextInt(4) == 0) voice = Cue.MANDIBLE;
        play(level, mob, voice);
        busyUntil = now + 66;
        nextVoice = now + (hovering ? 150 : 100) + random.nextInt(61);
    }
}
