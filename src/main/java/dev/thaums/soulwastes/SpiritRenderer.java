package dev.thaums.soulwastes;

import dev.thaums.soulwastes.mixin.AvatarPoseAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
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

public final class SpiritRenderer {
    public static EntityRenderState appearance(Entity entity, float delta, EntityRenderState vanilla) {
        if (!(vanilla instanceof LivingEntityRenderState original)) return vanilla;
        if (SoulWastes.ghost(entity) || PhaseEffect.tier(entity) > 0 && !entity.isInvisible()) {
            original.isInvisible = true;
            original.isInvisibleToPlayer = false;
            original.shadowPieces.clear();
            original.shadowRadius = 0;
            if (SoulWastes.ghost(entity)) return original;
        }
        if (!(entity instanceof Player player) || !player.hasAttached(SoulWastes.HOST)
                || player.hasAttached(SoulWastes.PROFILE)) return original;
        var model = SoulClient.model(player);
        if (model == null) return original;
        model.snapTo(player.position(), player.getYRot(), player.getXRot());
        model.setOldPosAndRot();
        model.tickCount = player.tickCount;
        model.setInvisible(player.isInvisible());
        model.setPose(player.getPose());
        var mc = Minecraft.getInstance();
        var state = (LivingEntityRenderState)mc.getEntityRenderDispatcher().extractEntity(model, delta);
        if (PhaseEffect.tier(entity) > 0 && !entity.isInvisible()) {
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
            state.shadowPieces.clear();
            state.shadowRadius = 0;
        }
        state.x = original.x;
        state.y = original.y;
        state.z = original.z;
        state.lightCoords = original.lightCoords;
        state.nameTag = original.nameTag;
        state.nameTagAttachment = original.nameTagAttachment;
        state.outlineColor = original.outlineColor;
        state.displayFireAnimation = original.displayFireAnimation;
        state.hasRedOverlay = original.hasRedOverlay;
        state.deathTime = original.deathTime;
        state.isInWater = original.isInWater;
        state.isFullyFrozen = original.isFullyFrozen;
        state.walkAnimationPos = original.walkAnimationPos;
        state.walkAnimationSpeed = original.walkAnimationSpeed;
        state.wornHeadAnimationPos = original.wornHeadAnimationPos;
        float yaw = player.getViewYRot(delta);
        float body = Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot);
        state.yRot = Math.clamp(Mth.wrapDegrees(yaw - body), -75f, 75f);
        state.bodyRot = yaw - state.yRot;
        state.xRot = player.getViewXRot(delta);
        if (state instanceof WastesRenderer.State claw && model instanceof Ripper)
            WastesRenderer.pilot(player,claw,delta);
        if (state instanceof ArmedEntityRenderState armed)
            soulwastes$equipment(mc, player, armed, delta);
        else if (state instanceof HoldingEntityRenderState holding)
            HoldingEntityRenderState.extractHoldingEntityRenderState(player, holding, mc.getItemModelResolver());
        return state;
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
