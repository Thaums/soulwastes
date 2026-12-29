package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulSight;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelExtractor.class)
abstract class SoulSightMixin {
    @Inject(method = "isEntityVisible", at = @At("RETURN"), cancellable = true)
    private void soulwastes$hide(Entity entity, Frustum frustum, double x, double y, double z, float delta,
                                long time, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        var center = entity.getPosition(delta).add(0, entity.getBbHeight() * 0.5, 0);
        if (SoulSight.obscured(entity.level(), new Vec3(x, y, z), center)) cir.setReturnValue(false);
    }
}
