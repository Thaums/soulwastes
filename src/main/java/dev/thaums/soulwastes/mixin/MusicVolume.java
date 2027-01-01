package dev.thaums.soulwastes.mixin;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSoundInstance.class)
public interface MusicVolume {
    @Accessor("volume") float soulwastes$gain();
    @Accessor("volume") void soulwastes$gain(float gain);
}
