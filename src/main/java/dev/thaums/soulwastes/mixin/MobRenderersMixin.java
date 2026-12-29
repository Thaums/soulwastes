package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.WastesRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderers.class)
abstract class MobRenderersMixin {
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void soulwastes$register(WritableRegistry<EntityRendererProvider<?>> registry, CallbackInfo ci) {
        WastesRenderer.register(registry);
    }
}
