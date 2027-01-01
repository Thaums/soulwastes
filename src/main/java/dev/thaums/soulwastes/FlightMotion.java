package dev.thaums.soulwastes;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Per-tick animation history. The Queen also uses it for server-side passenger positions. */
final class FlightMotion {
    private enum Steering { VELOCITY, TURN_AT_REST, PILOT, QUEEN }

    final RipperSpine spine = new RipperSpine();
    private Vec3 previous;
    private Vec3 velocity = Vec3.ZERO;
    private float heading, oldHeading, pitch, oldPitch, bank, oldBank;
    private float stroke, oldStroke, speed, oldSpeed, windup, oldWindup, rage, oldRage;
    private int rageTicks, previousPose = Ripper.IDLE;
    private float drive, oldDrive, rummage, oldRummage;
    private float hover = 1, oldHover = 1, stun, oldStun;

    void tick(Vec3 position, float yaw, int pose) {
        tick(position,yaw,pose,false);
    }

    void tick(Vec3 position,float yaw,int pose,boolean followYaw) {
        tick(position,yaw,pose,followYaw ? Steering.TURN_AT_REST : Steering.VELOCITY);
    }

    void tickPilot(Vec3 position, float yaw) {
        tick(position,yaw,Ripper.IDLE,Steering.PILOT);
    }

    void tickQueen(Vec3 position,float yaw,int pose) {
        tick(position,yaw,pose,Steering.QUEEN);
    }

    private void tick(Vec3 position, float yaw, int pose, Steering steering) {
        Vec3 step = previous == null ? Vec3.ZERO : position.subtract(previous);
        boolean reset = previous == null || step.lengthSqr() > 4;
        if (reset) {
            // Spawn / teleport. Never treat a network correction as a high speed dive.
            velocity = Vec3.ZERO;
            heading = yaw;
            pitch = bank = speed = 0;
            hover = 1;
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
        oldHover = hover;
        oldStroke = stroke;
        oldWindup = windup;
        oldRage = rage;
        oldStun = stun;
        oldRummage = rummage;
        if (!reset) velocity = velocity.lerp(step, 0.52);
        double horizontal = velocity.horizontalDistance();
        double magnitude = velocity.length();
        speed += 0.3f * ((float)Math.min(magnitude / 0.34, 1) - speed);
        // Fold the mantle at rest but let it stream at ordinary patrol speed.
        float glide = Math.clamp((float)(magnitude-0.012)/0.062f,0,1);
        hover += (1-glide*glide*(3-2*glide)-hover)*(glide>0.5f ? 0.25f : 0.15f);

        // Hold the last heading near the vertical and at rest. Only wrap the difference,
        // so the two render samples always interpolate across the short arc.
        float turn = 0;
        if (steering==Steering.QUEEN) {
            // Keep watching an intruder while swimming backwards.
            turn=Math.clamp(.34f*Mth.wrapDegrees(yaw-heading),-7,7);
            // Project velocity along the face direction. Retreating from a
            // player should not send the shell streaming into the same pose
            // as a forward pass at the same speed.
            float a=heading*Mth.DEG_TO_RAD;
            float forward=(float)(velocity.z*Mth.cos(a)-velocity.x*Mth.sin(a));
            oldDrive=reset ? 0 : drive;
            drive=Mth.lerp(.18f,oldDrive,Math.clamp(forward/.085f,-1,1));
        } else if (steering==Steering.PILOT) {
            // Let the shoulders follow a strafe without turning the claws
            // away from the crosshair when flying backwards or straight up.
            double angle = yaw * Mth.DEG_TO_RAD;
            double lateral = -velocity.x * Math.cos(angle) - velocity.z * Math.sin(angle);
            float target = yaw + 32 * (float)(lateral / Math.max(0.09, magnitude));
            turn = Math.clamp(0.36f * Mth.wrapDegrees(target - heading), -16, 16);
        } else if (pose==Ripper.WINDUP && magnitude<.17) {
            turn=Math.clamp(.38f*Mth.wrapDegrees(yaw-heading),-18,18);
        } else if (horizontal > Math.max(0.012, magnitude * 0.09)) {
            float target = (float)Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
            turn = Math.clamp(0.28f * Mth.wrapDegrees(target - heading), -12, 12);
        } else if ((pose==Ripper.INSPECT || pose==Ripper.RUMMAGE || steering==Steering.TURN_AT_REST) && magnitude<0.012)
            turn=Math.clamp(0.15f*Mth.wrapDegrees(yaw-heading),-5,5);
        heading += turn;
        float incline = magnitude < 0.012 ? 0 : (float)-Math.atan2(velocity.y, horizontal);
        pitch += Math.clamp((incline - pitch) * (magnitude < 0.012 ? 0.13f : 0.29f), -0.17f, 0.17f);
        bank += 0.23f * (-turn * 0.032f * (0.5f + 0.5f * speed) - bank);
        spine.tick(step, heading * Mth.DEG_TO_RAD, pitch, bank, turn * Mth.DEG_TO_RAD, pitch - oldPitch, reset);
        stroke += 0.105f + 0.16f * speed;
        windup = Mth.approach(windup, pose == Ripper.WINDUP ? 1 : 0, pose == Ripper.WINDUP ? 0.05f : 0.22f);
        rummage = Mth.approach(rummage,pose==Ripper.RUMMAGE ? 1 : 0,pose==Ripper.RUMMAGE ? .09f : .18f);
        stun = Mth.approach(stun, pose == Ripper.STUNNED ? 1 : 0, 0.18f);
        if (steering == Steering.VELOCITY) {
            // A short startle on first detection. Only a red-eyed chase sustains it.
            if (oldRage == 0) rageTicks = 0;
            boolean startle = pose == Ripper.DETECTED && (previousPose == Ripper.IDLE
                    || previousPose == Ripper.DETECTED && oldRage > 0 && rageTicks < 5);
            float target = pose == Ripper.RAGE ? 1 : startle ? .52f : 0;
            rage = Mth.approach(rage, target, target > 0 ? .34f : .2f);
            if (rage > 0 || oldRage > 0) rageTicks++;
            previousPose = pose;
        } else {
            rage = Mth.approach(rage, pose == Ripper.RAGE ? 1 : 0, .16f);
        }
    }

    boolean initialized() { return previous != null; }
    float drive(float delta) { return Mth.lerp(delta,oldDrive,drive); }
    float heading(float delta) { return Mth.lerp(delta, oldHeading, heading); }
    float pitch(float delta) { return Mth.lerp(delta, oldPitch, pitch); }
    float bank(float delta) { return Mth.lerp(delta, oldBank, bank); }
    float speed(float delta) { return Mth.lerp(delta, oldSpeed, speed); }
    float hover(float delta) { return Mth.lerp(delta, oldHover, hover); }
    float stroke(float delta) { return Mth.lerp(delta, oldStroke, stroke); }
    float windup(float delta) { return Mth.lerp(delta, oldWindup, windup); }
    float rummage(float delta) { return Mth.lerp(delta,oldRummage,rummage); }
    float stun(float delta) { return Mth.lerp(delta, oldStun, stun); }
    float rageAge(float delta) { return Math.max(0, rageTicks - 1 + delta); }
    float rage(float delta) { return Mth.lerp(delta, oldRage, rage); }
}
