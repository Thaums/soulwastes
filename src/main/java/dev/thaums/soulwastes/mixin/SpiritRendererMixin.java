package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class SpiritRendererMixin {
    // Apply the pose after the specific renderer has extracted its equipment,
    // but before Minecraft projects the shadow at the rendered position.
    @Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;finalizeRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)V"))
    private void soulwastes$render(Entity entity, float delta, CallbackInfoReturnable<EntityRenderState> cir,
                                  @Local EntityRenderState result) {
        if (!(result instanceof LivingEntityRenderState state)) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        boolean localHost = player != null && player.getAttachedOrElse(SoulWastes.HOST, -1) == entity.getId();
        if (entity.hasAttached(SoulWastes.HOST) || (localHost && mc.options.getCameraType().isFirstPerson())) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = true;
            // Suppress duplicate held items and armor on the invisible controller.
            if (entity == player && SoulWastes.form(player) == SoulWastes.ZOMBIE
                    && state instanceof AvatarRenderState avatar) avatar.isSpectator = true;
            state.nameTag = null;
            state.shadowRadius = 0;
        } else if (localHost) {
            // Use the same frame as the camera. Keep the networked mob untouched.
            state.x = Mth.lerp(delta, player.xOld, player.getX());
            state.y = Mth.lerp(delta, player.yOld, player.getY());
            state.z = Mth.lerp(delta, player.zOld, player.getZ());
            float yaw = player.getViewYRot(delta);
            float body = Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot);
            float turn = Math.clamp(Mth.wrapDegrees(yaw - body), -75f, 75f);
            state.bodyRot = yaw - turn;
            state.yRot = state.isUpsideDown ? -turn : turn;
            float pitch = player.getViewXRot(delta);
            state.xRot = state.isUpsideDown ? -pitch : pitch;
            state.walkAnimationPos = player.walkAnimation.position(delta);
            state.walkAnimationSpeed = player.walkAnimation.speed(delta);
            if (SoulWastes.form(player) == SoulWastes.ZOMBIE && state instanceof HumanoidRenderState humanoid) {
                HumanoidMobRenderer.extractHumanoidRenderState(player, humanoid, delta, mc.getItemModelResolver());
            }
        } else if (SoulWastes.ghost(entity)) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
            state.shadowRadius = 0;
        }
    }
}
