package dev.thaums.soulwastes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.thaums.soulwastes.mixin.AvatarPoseAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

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
    private static final RenderStateDataKey<RegentCradle> CARRIED=RenderStateDataKey.create();

    private static void captive(Entity body,AvatarRenderState state,float delta) {
        var id=body.getAttached(WastesMobs.BEARER);
        if (id==null || !(body.level().getEntity(id) instanceof Regent bearer)) return;
        int action=bearer.getAttachedOrElse(WastesMobs.ACTION,0);
        if ((action&15)!=Regent.Move.CARRY.ordinal()) return;
        var cradle=RegentCradle.at(WastesRenderer.elapsed(bearer,action,delta));
        // Evaluate from the same interpolated root as the arms. The two
        // entities' movement packets can arrive on different frames.
        state.bodyRot=WastesRenderer.bearing(bearer,delta);
        var center=cradle.center(bearer.getPosition(delta),state.bodyRot);
        state.x=center.x;
        state.y=center.y;
        state.z=center.z;
        state.xRot=9;
        state.yRot=12;
        state.walkAnimationSpeed=state.walkAnimationPos=0;
        state.shadowPieces.clear();
        state.shadowRadius=0;
        state.setData(CARRIED,cradle);
    }

    public static void rotateCaptive(AvatarRenderState state,PoseStack stack) {
        var pose=state.getData(CARRIED);
        if (pose==null) return;
        // Lie face up across both hooks. Rotate all the avatar layers about
        // mid-height (16 pixels above the feet, at vanilla's 15/16 scale).
        stack.rotateDegrees(Axis.ZP,(float)Math.toDegrees(pose.roll()));
        stack.rotateDegrees(Axis.XP,90);
        stack.rotateDegrees(Axis.ZP,-90);
        stack.translate(0,-.9375f,0);
    }

    public static EntityRenderState appearance(Entity entity, float delta, EntityRenderState vanilla) {
        if (!(vanilla instanceof LivingEntityRenderState original)) return vanilla;
        if (original instanceof AvatarRenderState avatar && SoulWastes.form(entity)==SoulWastes.BODY)
            captive(entity,avatar,delta);
        if (SoulWastes.ghost(entity) || PhaseEffect.tier(entity) > 0 && !entity.isInvisible()) {
            // A loose Ripper already has an additive pass. Vanilla spectator
            // translucency would apply another 15% alpha multiplier to it.
            original.isInvisible = !(original instanceof WastesRenderer.State mob && mob.looseRipper);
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
        state.xRot = player.getViewXRot(delta);
        if (state instanceof WastesRenderer.State claw && model instanceof Ripper ripper) {
            if (!ripper.flight.initialized()) claw.bodyRot = yaw;
            WastesRenderer.pilot(player,claw,delta);
        } else state.bodyRot = yaw - state.yRot;
        if (state instanceof WastesRenderer.State bodyState && model instanceof Draugr)
            DraugrModel.extract(player,bodyState,Draugr.ACTIVE,delta);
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
