package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.SoulWastes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

@Mixin(AbstractClientPlayer.class)
abstract class BorrowedSkinMixin {
    @Unique private ResolvableProfile soulwastes$profile;
    @Unique private Supplier<PlayerSkin> soulwastes$skin;

    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void soulwastes$borrow(CallbackInfoReturnable<PlayerSkin> cir) {
        var profile = ((AbstractClientPlayer)(Object)this).getAttached(SoulWastes.PROFILE);
        if (profile == null) return;
        if (profile != soulwastes$profile) {
            soulwastes$profile = profile;
            soulwastes$skin = Minecraft.getInstance().getSkinManager().createLookup(profile.partialProfile(), true);
        }
        cir.setReturnValue(soulwastes$skin.get());
    }
}
