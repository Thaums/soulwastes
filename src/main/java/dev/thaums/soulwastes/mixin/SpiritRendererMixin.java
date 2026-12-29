package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.thaums.soulwastes.SoulWastes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.client.renderer.entity.state.PiglinRenderState;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.monster.illager.AbstractIllager.IllagerArmPose;
import net.minecraft.world.entity.monster.piglin.PiglinArmPose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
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
            if (entity instanceof Player pilot && SoulWastes.usesHostGear(pilot)
                    && state instanceof AvatarRenderState avatar) avatar.isSpectator = true;
            state.nameTag = null;
            state.shadowRadius = 0;
            return;
        }
        if (localHost) {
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
        }
        // Only the controller holds real items. Observers can render them on
        // the host without duplicating equipment in the world or in saves.
        Integer wearer = entity.getAttached(SoulWastes.WEARER);
        if (wearer != null && entity.level().getEntity(wearer) instanceof Player pilot
                && pilot.getAttachedOrElse(SoulWastes.HOST, -1) == entity.getId()) {
            if (state instanceof ArmedEntityRenderState armed)
                soulwastes$equipment(mc, pilot, armed, delta);
            else if (state instanceof HoldingEntityRenderState holding)
                HoldingEntityRenderState.extractHoldingEntityRenderState(pilot, holding, mc.getItemModelResolver());
        }
        if (SoulWastes.ghost(entity)) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
            state.shadowRadius = 0;
        }
    }

    private static void soulwastes$equipment(Minecraft mc, Player pilot, ArmedEntityRenderState state, float delta) {
        if (state instanceof HumanoidRenderState humanoid) {
            HumanoidMobRenderer.extractHumanoidRenderState(pilot, humanoid, delta, mc.getItemModelResolver());
        } else {
            ArmedEntityRenderState.extractArmedEntityRenderState(pilot, state, mc.getItemModelResolver(), delta);
        }
        state.leftArmPose = AvatarPoseAccessor.soulwastes$pose(pilot, HumanoidArm.LEFT);
        state.rightArmPose = AvatarPoseAccessor.soulwastes$pose(pilot, HumanoidArm.RIGHT);
        boolean aiming = pilot.getUseItem().is(Items.BOW);
        boolean loading = pilot.getUseItem().is(Items.CROSSBOW);
        boolean loaded = CrossbowItem.isCharged(pilot.getMainHandItem()) || CrossbowItem.isCharged(pilot.getOffhandItem());
        if (state instanceof SkeletonRenderState skeleton) {
            skeleton.isHoldingBow = pilot.isHolding(Items.BOW);
            skeleton.isAggressive = aiming;
        } else if (state instanceof IllagerRenderState illager) {
            illager.mainArm = pilot.getMainArm();
            illager.armPose = loading ? IllagerArmPose.CROSSBOW_CHARGE : loaded ? IllagerArmPose.CROSSBOW_HOLD
                    : aiming ? IllagerArmPose.BOW_AND_ARROW : state.swingAnimation > 0 ? IllagerArmPose.ATTACKING : IllagerArmPose.NEUTRAL;
            illager.maxCrossbowChargeDuration = loading ? CrossbowItem.getChargeDuration(pilot.getUseItem(), pilot) : 0;
            illager.ticksUsingItem = pilot.getTicksUsingItem(delta);
        } else if (state instanceof PiglinRenderState piglin) {
            piglin.armPose = loading ? PiglinArmPose.CROSSBOW_CHARGE : loaded ? PiglinArmPose.CROSSBOW_HOLD
                    : state.swingAnimation > 0 ? PiglinArmPose.ATTACKING_WITH_MELEE_WEAPON : PiglinArmPose.DEFAULT;
        }
    }
}
