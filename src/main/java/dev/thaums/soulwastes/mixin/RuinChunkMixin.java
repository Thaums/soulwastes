package dev.thaums.soulwastes.mixin;

import dev.thaums.soulwastes.RuinFootprint;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ProtoChunk.class)
abstract class RuinChunkMixin implements RuinFootprint.Owner {
    @Unique private RuinFootprint soulwastes$ruin;

    @Override public RuinFootprint soulwastes$footprint(boolean create) {
        if (create && soulwastes$ruin==null)
            soulwastes$ruin = new RuinFootprint(((ProtoChunk)(Object)this).getMinY());
        return soulwastes$ruin;
    }
}
