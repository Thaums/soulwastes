package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.WastesParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class AmbientParticlesMixin {
    // The ambient list is the last part of the sample. Blocks, fluids and
    // creative markers have already run. Never filter general addParticle calls.
    @Inject(method="doAnimateTick",at=@At(value="FIELD",
            target="Lnet/minecraft/world/attribute/EnvironmentAttributes;AMBIENT_PARTICLES:Lnet/minecraft/world/attribute/EnvironmentAttribute;"),
            cancellable=true)
    private void soulwastes$ambient(int x,int y,int z,int range,RandomSource random,Block marker,
                                   BlockPos.MutableBlockPos pos,CallbackInfo ci) {
        if (WastesParticles.sample((ClientLevel)(Object)this,pos,random)) ci.cancel();
    }
}
