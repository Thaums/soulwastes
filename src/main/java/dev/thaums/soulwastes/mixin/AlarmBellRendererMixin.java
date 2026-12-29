package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.thaums.soulwastes.RipperAlarm;
import dev.thaums.soulwastes.RuinHardware;
import net.minecraft.client.renderer.blockentity.BellRenderer;
import net.minecraft.client.renderer.blockentity.state.BellRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BellRenderer.class)
abstract class AlarmBellRendererMixin {
    @Unique private static final SpriteId SOULWASTES_ALARM = new SpriteId(BellRenderer.BELL_TEXTURE.atlasLocation(),
            Identifier.fromNamespaceAndPath("soulwastes","block/crypt/alarm_bell"));

    // Capture the mount while the level is available. The vanilla renderer
    // still animates every swing and submits its own breaking overlay.
    @Inject(method="extractRenderState(Lnet/minecraft/world/level/block/entity/BellBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BellRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
            at=@At("TAIL"))
    private void soulwastes$mount(BellBlockEntity bell, BellRenderState state, float partial, Vec3 camera,
                                  ModelFeatureRenderer.CrumblingOverlay cracks, CallbackInfo ci) {
        state.setData(RuinHardware.ALARM,bell.hasLevel() && RipperAlarm.isAlarm(bell.getLevel(),bell.getBlockPos()));
    }

    @ModifyExpressionValue(method="submit(Lnet/minecraft/client/renderer/blockentity/state/BellRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/blockentity/BellRenderer;BELL_TEXTURE:Lnet/minecraft/client/resources/model/sprite/SpriteId;"))
    private SpriteId soulwastes$bell(SpriteId ordinary, BellRenderState state) {
        return state.getDataOrDefault(RuinHardware.ALARM,false) ? SOULWASTES_ALARM : ordinary;
    }
}
