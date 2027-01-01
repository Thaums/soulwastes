package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.WardMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
abstract class WardMusicMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private SoundInstance currentMusic;
    @Unique private final WardMusic soulwastes$ward=new WardMusic();

    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void soulwastes$crossfade(CallbackInfo ci) {
        if (minecraft.level==null || minecraft.player==null) {
            soulwastes$ward.reset(minecraft.getSoundManager());
            return;
        }
        if (soulwastes$ward.tick(minecraft.getSoundManager(),currentMusic,WardMusic.inside(minecraft.player))) {
            currentMusic=soulwastes$ward.current();
            ci.cancel();
        }
    }

    // Explicit stops and replacement tracks outside the normal tick (e.g. credits).
    @Inject(method={"stopPlaying()V","startPlaying"},at=@At("HEAD"))
    private void soulwastes$stopFade(CallbackInfo ci) {
        soulwastes$ward.reset(minecraft.getSoundManager());
    }
}
