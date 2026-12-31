package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.CursedChest;
import dev.thaums.soulwastes.CursedChestRenderer;
import dev.thaums.soulwastes.PhantasmalEgg;
import dev.thaums.soulwastes.PhantasmalEggRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderers.class)
abstract class ChestRendererRegistryMixin {
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void soulwastes$register(WritableRegistry<BlockEntityRendererProvider<?, ?>> registry, CallbackInfo ci) {
        BlockEntityRendererProvider<CursedChest.Storage, ChestRenderState> provider = CursedChestRenderer::new;
        Registry.register(registry, Identifier.fromNamespaceAndPath("soulwastes", "cursed_chest"), provider);
        BlockEntityRendererProvider<PhantasmalEgg.Sac, PhantasmalEggRenderer.State> egg = ctx -> new PhantasmalEggRenderer();
        Registry.register(registry, Identifier.fromNamespaceAndPath("soulwastes", "phantasmal_egg"), egg);
    }
}
