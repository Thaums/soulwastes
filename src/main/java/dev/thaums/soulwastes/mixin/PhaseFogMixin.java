package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.PhaseEffect;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
abstract class PhaseFogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void soulwastes$fog(Camera camera, int distance, DeltaTracker tracker, float darkening,
                                ClientLevel level, boolean boss, CallbackInfoReturnable<FogData> cir) {
        if (PhaseEffect.tier(camera.entity()) == 0) return;
        var pos = camera.blockPosition();
        var shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty() || !shape.bounds().move(pos).contains(camera.position())) return;
        var fog = cir.getReturnValue();
        fog.environmentalStart = fog.renderDistanceStart = 0;
        fog.environmentalEnd = fog.renderDistanceEnd = fog.skyEnd = fog.cloudEnd = 3.5f;
        fog.color.set(0.17f, 0.27f, 0.34f, 1);
    }
}
