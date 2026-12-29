package dev.thaums.soulwastes.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface DetachedEntity {
    @Invoker("unsetRemoved") void soulwastes$revive();
    @Invoker("setLevel") void soulwastes$level(Level level);
}
