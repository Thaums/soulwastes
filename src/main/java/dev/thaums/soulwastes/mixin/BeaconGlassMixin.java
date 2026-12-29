package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulSight;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.state.BeaconRenderState;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(BeaconRenderer.class)
abstract class BeaconGlassMixin {
    @Inject(method = "extract", at = @At("TAIL"))
    private static void soulwastes$hideBeam(BlockEntity block, BeaconRenderState state, float delta, Vec3 camera,
                                            CallbackInfo ci) {
        if (block instanceof BeaconBlockEntity && block.hasLevel() && !state.sections.isEmpty()
                && SoulSight.covered(block.getLevel(), block.getBlockPos())) state.sections = List.of();
    }
}
