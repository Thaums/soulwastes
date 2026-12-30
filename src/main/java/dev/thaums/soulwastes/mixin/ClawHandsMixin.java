package dev.thaums.soulwastes.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.thaums.soulwastes.ClawHands;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.core.component.DataComponents;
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

    // Empty hands and maps do not follow the normal held item path.
    @Inject(method="submitArmWithItem", at=@At("HEAD"))
    private void soulwastes$bare(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack stack, SubmitNodeCollector nodes, int light, CallbackInfo ci) {
        if (hands.isScoping || player.avatarRenderState==null || !ClawHands.active(player)
                || (!item.isEmpty() && !item.has(DataComponents.MAP_ID))) return;
        var arm = player.avatarRenderState.mainArm;
        if (hand==InteractionHand.OFF_HAND) arm=arm.getOpposite();
        ClawHands.draw(player,arm,stack,nodes,light,swing,equip,false);
    }

    @Inject(method="submitPlayerHand", at=@At("HEAD"), cancellable=true)
    private void soulwastes$skin(PoseStack stack, SubmitNodeCollector nodes, int light, HumanoidArm arm,
                                  PlayerRenderState player, CallbackInfo ci) {
        if (ClawHands.active(player)) ci.cancel();
    }

    @Inject(method="submitArmWithItem", at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void soulwastes$grip(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack stack, SubmitNodeCollector nodes, int light, CallbackInfo ci) {
        if (!ClawHands.active(player)) return;
        var arm = player.avatarRenderState.mainArm;
        if (hand==InteractionHand.OFF_HAND) arm=arm.getOpposite();
        ClawHands.draw(player,arm,stack,nodes,light,swing,equip,true);
    }
}
