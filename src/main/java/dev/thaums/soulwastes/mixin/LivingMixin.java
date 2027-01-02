package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import dev.thaums.soulwastes.GhoulClimb;
import dev.thaums.soulwastes.Burial;
import dev.thaums.soulwastes.PhaseEffect;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingMixin {
    @Inject(method="tick",at=@At("TAIL"))
    private void soulwastes$burial(CallbackInfo ci) {
        Burial.tick((LivingEntity)(Object)this);
    }

    // Both look goals and combat check this, including Mob.getTarget() for a
    // chase that began before separation. Physical bodies remain valid targets.
    @Inject(method = "canBeSeenByAnyone", at = @At("HEAD"), cancellable = true)
    private void soulwastes$hideSpirit(CallbackInfoReturnable<Boolean> cir) {
        if (SoulWastes.ghost((LivingEntity)(Object)this)) cir.setReturnValue(false);
    }

    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void soulwastes$cradled(CallbackInfoReturnable<Boolean> cir) {
        if (Burial.carried((LivingEntity)(Object)this)) cir.setReturnValue(false);
    }

    // isPushable only excludes a soul as a candidate in someone else's scan.
    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void soulwastes$skipContact(CallbackInfo ci) {
        var e=(LivingEntity)(Object)this;
        if (SoulWastes.incorporeal(e) || Burial.inCustody(e)) ci.cancel();
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void soulwastes$push(CallbackInfoReturnable<Boolean> cir) {
        var e = (LivingEntity)(Object)this;
        if (SoulWastes.ghost(e) || SoulWastes.form(e) == SoulWastes.BODY || e.hasAttached(SoulWastes.EMPTY) || Burial.inCustody(e)) cir.setReturnValue(false);
    }

    @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
    private void soulwastes$portal(boolean passengers, CallbackInfoReturnable<Boolean> cir) {
        var e = (LivingEntity)(Object)this;
        if (SoulWastes.form(e) == SoulWastes.BODY || SoulWastes.form(e) == SoulWastes.LOOSE || SoulWastes.occupied(e)) cir.setReturnValue(false);
    }

    @Inject(method = "getBlockSpeedFactor", at = @At("HEAD"), cancellable = true)
    private void soulwastes$paste(CallbackInfoReturnable<Float> cir) {
        var e = (LivingEntity)(Object)this;
        if (PhaseEffect.protectedFeet(e) && e.level().getBlockState(e.getOnPos()).getBlock() instanceof SoulSandBlock)
            cir.setReturnValue(1f);
    }

    @Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
    private void soulwastes$dim(CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(cir.getReturnValue() * PhaseEffect.visibility((LivingEntity)(Object)this));
    }

    @Invoker("travelInAir") abstract void soulwastes$air(Vec3 movement);

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void soulwastes$grounded(CallbackInfo ci) {
        if (GhoulClimb.possessed((LivingEntity)(Object)this)) ci.cancel();
    }

    @Inject(method = "travelInAir", at = @At("HEAD"), cancellable = true)
    private void soulwastes$climb(Vec3 input,CallbackInfo ci) {
        if (GhoulClimb.travel((LivingEntity)(Object)this,input)) ci.cancel();
    }

    @Inject(method = "travelInWater", at = @At("HEAD"), cancellable = true)
    private void soulwastes$sink(Vec3 move, double gravity, boolean falling, double y, CallbackInfo ci) {
        var e = (LivingEntity)(Object)this;
        int tier = PhaseEffect.tier(e);
        if (tier == 0) return;
        var speed = e.getDeltaMovement();
        if (speed.y > 0) e.setDeltaMovement(speed.horizontal());
        if (tier == 2) {
            soulwastes$air(move.horizontal());
            ci.cancel();
        }
    }

    @Inject(method = "jumpInLiquid", at = @At("HEAD"), cancellable = true)
    private void soulwastes$swim(CallbackInfo ci) {
        var e = (LivingEntity)(Object)this;
        if (e.isInWater() && PhaseEffect.tier(e) > 0) ci.cancel();
    }
}
