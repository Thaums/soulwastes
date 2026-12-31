package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/** Sample the animated bottle necks once per emission, independently of frame rate. */
final class BottleWisps {
    private static final int RANGE = 24;

    static void tick(ClientLevel level) {
        var mc = Minecraft.getInstance();
        var camera = mc.getCameraEntity();
        var detail = mc.options.particles().get();
        if (camera == null || detail == ParticleStatus.MINIMAL) return;
        int period = detail == ParticleStatus.DECREASED ? 5 : 2;
        if (level.getGameTime()%period != 0) return;
        for (var wearer : level.getEntitiesOfClass(LivingEntity.class, camera.getBoundingBox().inflate(RANGE),
                e -> (e instanceof Collector || e instanceof Regent || e instanceof Player p && SoulWastes.claws(p))
                        && Regalia.Robe.worn(e) == Regalia.Robe.TATTERED)) {
            if (!wearer.isAlive() || wearer.isInvisible() || wearer.isSpectator() || SoulWastes.ghost(wearer)
                    || camera.distanceToSqr(wearer) > RANGE*RANGE
                    || wearer == camera && mc.options.getCameraType().isFirstPerson()) continue;
            LivingEntity model = wearer instanceof Player p ? SoulClient.model(p) : wearer;
            if (!(model instanceof Collector || model instanceof Regent)) continue;
            int index = Math.floorMod(level.getGameTime()/period + wearer.getId(), CollectorKit.BOTTLES);
            var origin = Sampler.neck(wearer, (Ripper)model, index);
            var rng = level.getRandom();
            boolean soul = rng.nextInt(5) == 0;
            var particle = mc.particleEngine.createParticle(soul ? ParticleTypes.SCULK_SOUL : ParticleTypes.GLOW,
                    origin.x, origin.y, origin.z, 0, .02, 0);
            if (particle instanceof SingleQuadParticle mote) {
                mote.setParticleSpeed(rng.triangle(0,.012), .018 + rng.nextDouble()*.014, rng.triangle(0,.012));
                mote.setLifetime(14 + rng.nextInt(9));
                mote.scale(soul ? .45f : .65f);
                mote.setColor(.68f, .93f, 1f);
            }
        }
    }

    // Keep the tick pose separate from the interpolated pose used by the renderer.
    private static final class Sampler {
        static final EliteRipperModel MODEL = create();
        static final List<ModelPart> PARTS = MODEL.flight.getAllParts();
        static final WastesRenderer.State STATE = new WastesRenderer.State();
        static EliteRipperModel create() {
            var mesh = new MeshDefinition();
            EliteRipperModel.define(mesh.getRoot());
            return new EliteRipperModel(LayerDefinition.create(mesh,128,128).bakeRoot());
        }

        static Vec3 neck(LivingEntity wearer, Ripper model, int index) {
            STATE.ageInTicks = wearer.tickCount;
            STATE.bodyRot = wearer.yBodyRot;
            WastesRenderer.flightPose(model,STATE,1);
            if (wearer instanceof Player p) WastesRenderer.pilot(p,STATE,1);
            for (var part : PARTS) part.resetPose();
            MODEL.animate(STATE);
            var stack = new PoseStack();
            MODEL.translateToBottle(stack,index);
            var point = stack.last().pose().transformPosition(new Vector3f(0,3f/16,-2f/16));
            var offset = new Vec3(point.x,1.501-point.y,-point.z).yRot((float)-Math.toRadians(STATE.bodyRot));
            return wearer.position().add(offset.scale(wearer.getScale()));
        }
    }
}
