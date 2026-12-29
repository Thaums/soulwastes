package dev.thaums.soulwastes;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Per-Ripper follow-through. Distances match the pivots in RipperModel, in model pixels. */
final class RipperSpine {
    static final float SHOULDERS = 7, BACK = 7, TRAIN = 6.5f;
    final Joint head = new Joint();
    final Link back = new Link(BACK);
    final Link train = new Link(TRAIN);
    final Link fringe = new Link(9);
    private final Quaternionf frame = new Quaternionf();
    private final Vector3f anchor = new Vector3f();
    private final Vector3f displacement = new Vector3f();
    private float drag;

    void tick(Vec3 step, float heading, float pitch, float bank, float turn, float pitchChange, boolean reset) {
        // Project a few ticks of look-ahead into the banked frame. Yaw matters less near vertical.
        float yawLead = Math.clamp(turn * 3.8f * (float)Math.cos(pitch), -0.32f, 0.32f);
        float pitchLead = Math.clamp(pitchChange * 3.2f, -0.25f, 0.25f);
        float c = (float)Math.cos(bank), s = (float)Math.sin(bank);
        if (reset) head.reset();
        else head.move(c * yawLead - s * pitchLead, s * yawLead + c * pitchLead, 0.58f);

        // Model axes at heading zero are east, down and north. Keep world-space offsets
        // from the moving origin so a large world coordinate never costs us float precision.
        frame.rotationYXZ(heading, pitch, bank).transformPositiveZ(anchor).mul(SHOULDERS);
        // Let the cloth travel with a fast-moving hunter. Limit relative motion on reversals.
        displacement.set((float)step.x, (float)-step.y, (float)-step.z)
                .mul(16 / (float)Math.sqrt(1 + step.lengthSqr() / 0.04));
        // Brief gaps between tracking packets should not release the tension all at once.
        float target = 0.58f + 0.38f * (float)Math.min(1, step.length() / 0.09);
        drag = reset ? 0.58f : Mth.lerp(0.4f, drag, target);
        back.follow(anchor, drag, reset);
        train.follow(back.tip, drag, reset);
        fringe.follow(train.tip, drag, reset);
    }

    static class Joint {
        private float yaw, oldYaw, pitch, oldPitch;

        void reset() { oldYaw = yaw = oldPitch = pitch = 0; }

        void move(float targetYaw, float targetPitch, float response) {
            oldYaw = yaw;
            oldPitch = pitch;
            yaw += Math.clamp(response * (targetYaw - yaw), -0.155f, 0.155f);
            pitch += Math.clamp(response * (targetPitch - pitch), -0.155f, 0.155f);
        }

        float yaw(float delta) { return Mth.lerp(delta, oldYaw, yaw); }
        float pitch(float delta) { return Mth.lerp(delta, oldPitch, pitch); }
    }

    final class Link extends Joint {
        private final float length;
        private final Vector3f tip = new Vector3f();

        Link(float length) { this.length = length; }

        void follow(Vector3f pivot, float drag, boolean snap) {
            if (snap) {
                reset();
            } else {
                // Aim at last tick's tip in the new parent's local coordinates.
                frame.transformInverse(tip.sub(displacement).sub(pivot));
                // Limit bending to a cone of about 27 degrees around the parent axis.
                float lateral = (float)Math.sqrt(tip.x * tip.x + tip.y * tip.y);
                float scale = drag / Math.max(Math.max(1, tip.z), lateral * 1.85f);
                float x = tip.x * scale;
                float y = tip.y * scale;
                move((float)Math.atan(x), (float)-Math.atan2(y, Math.sqrt(1 + x * x)), 0.74f);
            }
            // Reconstruct the tip at fixed length before solving the next link.
            frame.rotateY(yaw(1)).rotateX(pitch(1)).transformPositiveZ(tip).mul(length).add(pivot);
        }
    }
}
