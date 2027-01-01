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
    private record RestPose(RegentCradle cradle,float halfHeight,float fit) {}
    private static final RenderStateDataKey<RestPose> REST=RenderStateDataKey.create();

    private static void captive(Entity body,LivingEntityRenderState state,float delta) {
        var id=body.getAttached(WastesMobs.BEARER);
        var head=body.getAttached(WastesMobs.TOMB);
        if (id==null && head==null) return;
        RegentCradle cradle=null;
        boolean player=state instanceof AvatarRenderState;
        float height=body.getBbHeight(), width=body.getBbWidth();
        float fit=player && id!=null ? 1 : Math.min(1,Math.min(1.76f/height,.72f/width));
        float half=player ? .9375f : height/(2*state.scale);
        if (id!=null && body.level().getEntity(id) instanceof Regent bearer) {
            int action=bearer.getAttachedOrElse(WastesMobs.ACTION,0);
            if ((action&15)!=Regent.Move.CARRY.ordinal()) return;
            cradle=RegentCradle.at(WastesRenderer.elapsed(bearer,action,delta));
            // Evaluate from the interpolated root used by the lower claws.
            state.bodyRot=WastesRenderer.bearing(bearer,delta);
            var center=cradle.center(bearer.getPosition(delta),state.bodyRot);
            state.x=center.x;
            state.y=center.y;
            state.z=center.z;
        } else if (head!=null) {
            var face=Burial.facing(body.level(),head);
            if (face==null) return;
            state.bodyRot=face.toYRot();
            // Interred Draugr already have a dedicated, recumbent model.
            if (body instanceof Draugr) return;
            // With both sleeves down the model spans 16 pixels across a 12-pixel well.
            if (state instanceof IllagerRenderState) fit=Math.min(fit,.74f/state.scale);
            var center=Burial.center(head,face);
            state.x=center.x;
            state.y=center.y+Math.min(.265,width*.44*fit);
            state.z=center.z;
        } else return;
        // CROSSED hides both real arms and substitutes a mesh whose UVs
        // are transparent on pillagers. Relax the actual arms at the sides.
        if (state instanceof IllagerRenderState illager) {
            illager.isAggressive=false;
            illager.armPose=IllagerArmPose.NEUTRAL;
            illager.rightHandItemState.clear();
            illager.leftHandItemState.clear();
        }
        state.xRot=player && cradle!=null ? 9 : 0;
        state.yRot=player && cradle!=null ? 12 : 0;
        state.walkAnimationSpeed=state.walkAnimationPos=0;
        state.shadowPieces.clear();
        state.shadowRadius=0;
        state.setData(REST,new RestPose(cradle,half,fit));
    }

    public static void rotateCaptive(LivingEntityRenderState state,PoseStack stack) {
        var pose=state.getData(REST);
        if (pose==null) return;
        if (pose.cradle!=null) stack.rotateDegrees(Axis.ZP,(float)Math.toDegrees(pose.cradle.roll()));
        stack.rotateDegrees(Axis.XP,90);
        // Across the arms in flight, along the head-to-foot axis in a tomb.
        if (pose.cradle!=null) stack.rotateDegrees(Axis.ZP,-90);
        stack.scale(pose.fit,pose.fit,pose.fit);
        stack.translate(0,-pose.halfHeight,0);
    }

    public static EntityRenderState appearance(Entity entity, float delta, EntityRenderState vanilla) {
        if (!(vanilla instanceof LivingEntityRenderState original)) return vanilla;
        captive(entity,original,delta);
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
