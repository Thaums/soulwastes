package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Per-wearer client simulation. Never integrate from a render pass, which may
 * run several times per frame, or not at all when a noble is off camera. */
final class NobleJewelry {
    private static final AttachmentType<NobleJewelry> LOOPS=AttachmentRegistry.create(SoulWastes.id("client_noble_loops"));
    private final Loop left=new Loop(), right=new Loop();
    private long lastTick;

    static final class Loop {
        private Vec3 pivot, velocity=Vec3.ZERO;
        private Vec3 previous=Vec3.ZERO, swing=Vec3.ZERO, speed=Vec3.ZERO;

        void step(Vec3 next,boolean reset) {
            if (reset || pivot==null || pivot.distanceToSqr(next)>4) {
                previous=swing=speed=velocity=Vec3.ZERO;
            } else {
                // Small-angle pendulum. The moving clasp accelerates underneath
                // the loop. Gravity pulls it back to vertical even in a dive.
                Vec3 motion=next.subtract(pivot);
                Vec3 kick=velocity.subtract(motion).multiply(1,0,1);
                velocity=motion;
                previous=swing;
                speed=speed.scale(.78).add(kick.scale(1.35)).subtract(swing.scale(.24));
                swing=swing.add(speed);
                if (swing.lengthSqr()>.36) {
                    swing=swing.normalize().scale(.6);
                    speed=speed.scale(.25);
                }
            }
            pivot=next;
        }

        Vec3 sample(float delta,float yaw) {
            return previous.lerp(swing,delta).yRot((float)Math.toRadians(yaw));
        }
    }

    static void tick(ClientLevel level) {
        var camera=Minecraft.getInstance().getCameraEntity();
        if (camera==null) return;
        for (var r:level.getEntitiesOfClass(Ripper.class,camera.getBoundingBox().inflate(56),
                r->r.getType()==WastesMobs.RIPPER && Regalia.Robe.worn(r)==Regalia.Robe.NOBLE))
            tick(r,r);
    }

    // A pilot's render proxy also owns its own pair. Sample a separate baked
    // rig at tick boundaries so the anchors include the full claw animation.
    private static final class Sampler {
        static final RipperModel MODEL=new RipperModel();
        static final WastesRenderer.State STATE=new WastesRenderer.State();
    }

    static void tick(LivingEntity wearer,Ripper proxy) {
        var loops=proxy.getAttached(LOOPS);
        if (loops==null) {
            loops=new NobleJewelry();
            proxy.setAttached(LOOPS,loops);
        }
        var state=Sampler.STATE;
        state.ageInTicks=wearer.tickCount;
        state.bodyRot=wearer.yBodyRot;
        WastesRenderer.flightPose(proxy,state,1);
        if (wearer instanceof Player p) WastesRenderer.pilot(p,state,1);
        Sampler.MODEL.setupAnim(state);
        long now=wearer.level().getGameTime();
        boolean reset=now!=loops.lastTick+1;
        loops.lastTick=now;
        loops.left.step(Sampler.MODEL.clasp(wearer,state.bodyRot,true),reset);
        loops.right.step(Sampler.MODEL.clasp(wearer,state.bodyRot,false),reset);
    }

    static void sample(Ripper proxy,WastesRenderer.State state,float delta) {
        var loops=proxy.getAttached(LOOPS);
        state.leftSway=state.rightSway=state.leftTrail=state.rightTrail=0;
        if (loops==null || proxy.level().getGameTime()-loops.lastTick>1) return;
        Vec3 l=loops.left.sample(delta,state.bodyRot),r=loops.right.sample(delta,state.bodyRot);
        state.leftSway=-(float)l.x;
        state.leftTrail=-(float)l.z;
        state.rightSway=-(float)r.x;
        state.rightTrail=-(float)r.z;
    }
}
