package dev.thaums.soulwastes.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.thaums.soulwastes.ClawHands;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class ClawHandsMixin {
    @Inject(method="submitHandsWithItems", at=@At("TAIL"))
    private void soulwastes$inner(float delta, PoseStack stack, SubmitNodeCollector nodes, PlayerRenderState player,
                                  FirstPersonHandsAndItemsRenderState hands, CallbackInfo ci) {
        ClawHands.inner(player,stack,nodes);
    }

    // Check the stack being rendered so swaps follow the vanilla equip animation.
    @Inject(method="submitArmWithItem", at=@At("HEAD"), cancellable=true)
    private void soulwastes$bare(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack stack, SubmitNodeCollector nodes, int light, CallbackInfo ci) {
        // Also hide an item still lowering during the transition out of the body.
        if (ClawHands.disembodied(player)) {
            ci.cancel();
            return;
        }
        if (hands.isScoping || player.avatarRenderState==null || !ClawHands.active(player)
                || !item.isEmpty()) return;
        var arm = player.avatarRenderState.mainArm;
        if (hand==InteractionHand.OFF_HAND) arm=arm.getOpposite();
        ClawHands.draw(player,arm,stack,nodes,light,swing,equip);
    }

    @Inject(method="submitPlayerHand", at=@At("HEAD"), cancellable=true)
    private void soulwastes$skin(PoseStack stack, SubmitNodeCollector nodes, int light, HumanoidArm arm,
                                  PlayerRenderState player, CallbackInfo ci) {
        if (ClawHands.active(player)) ci.cancel();
    }
}
