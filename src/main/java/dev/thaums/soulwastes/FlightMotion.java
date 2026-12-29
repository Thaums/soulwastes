package dev.thaums.soulwastes;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Client animation history. Each Ripper samples its own tracked position once per tick. */
final class FlightMotion {
    final RipperSpine spine = new RipperSpine();
    private Vec3 previous;
    private Vec3 velocity = Vec3.ZERO;
    private float heading, oldHeading, pitch, oldPitch, bank, oldBank;
    private float stroke, oldStroke, speed, oldSpeed, windup, oldWindup, rage, oldRage;

    void tick(Vec3 position, float yaw, int pose) {
        Vec3 step = previous == null ? Vec3.ZERO : position.subtract(previous);
        boolean reset = previous == null || step.lengthSqr() > 4;
        if (reset) {
            // Spawn / teleport. Never treat a network correction as a high speed dive.
            velocity = Vec3.ZERO;
            heading = yaw;
            pitch = bank = speed = 0;
            stroke = 0;
        }
        previous = position;
        // Keep phases small even on long-lived patrols. Rebase before saving the old sample.
        heading = Mth.wrapDegrees(heading);
        if (stroke >= Mth.TWO_PI) stroke -= Mth.TWO_PI;
        oldHeading = heading;
        oldPitch = pitch;
        oldBank = bank;
        oldSpeed = speed;
        oldStroke = stroke;
        oldWindup = windup;
        oldRage = rage;
        if (!reset) velocity = velocity.lerp(step, 0.52);
        double horizontal = velocity.horizontalDistance();
        double magnitude = velocity.length();
        speed += 0.3f * ((float)Math.min(magnitude / 0.34, 1) - speed);

        // Hold the last heading near the vertical and at rest. Only wrap the difference,
        // so the two render samples always interpolate across the short arc.
        float turn = 0;
        if (horizontal > Math.max(0.012, magnitude * 0.09)) {
            float target = (float)Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
            turn = Math.clamp(0.32f * Mth.wrapDegrees(target - heading), -18, 18);
        }
        heading += turn;
        float incline = magnitude < 0.012 ? 0 : (float)-Math.atan2(velocity.y, horizontal);
        pitch += Math.clamp((incline - pitch) * (magnitude < 0.012 ? 0.13f : 0.32f), -0.21f, 0.21f);
        bank += 0.23f * (-turn * 0.032f * (0.5f + 0.5f * speed) - bank);
        spine.tick(step, heading * Mth.DEG_TO_RAD, pitch, bank, turn * Mth.DEG_TO_RAD, pitch - oldPitch, reset);
        stroke += 0.105f + 0.16f * speed;
        windup = Mth.approach(windup, pose == Ripper.WINDUP ? 1 : 0, pose == Ripper.WINDUP ? 0.05f : 0.22f);
        rage = Mth.approach(rage, pose == Ripper.RAGE ? 1 : 0, 0.16f);
    }

    boolean initialized() { return previous != null; }
    float heading(float delta) { return Mth.lerp(delta, oldHeading, heading); }
    float pitch(float delta) { return Mth.lerp(delta, oldPitch, pitch); }
    float bank(float delta) { return Mth.lerp(delta, oldBank, bank); }
    float speed(float delta) { return Mth.lerp(delta, oldSpeed, speed); }
    float stroke(float delta) { return Mth.lerp(delta, oldStroke, stroke); }
    float windup(float delta) { return Mth.lerp(delta, oldWindup, windup); }
    float rage(float delta) { return Mth.lerp(delta, oldRage, rage); }
}
