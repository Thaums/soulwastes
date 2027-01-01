package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;

import java.util.BitSet;

/** Only protochunks touched by a ruin need a mask. Neighbouring decorations
 * can still reach this chunk after its own decoration pass has finished. */
public final class RuinFootprint {
    public interface Owner {
        RuinFootprint soulwastes$footprint(boolean create);
    }

    private final BitSet occupied = new BitSet();
    private final int bottom;
    boolean building, royal;

    public RuinFootprint(int bottom) {
        this.bottom = bottom;
    }

    // The builder writes the room shell, then air, then furnishings. Protect
    // even the air, but only once the entire piece has finished writing.
    public boolean blocks(BlockPos pos) {
        int index = ((pos.getY()-bottom)<<8) | ((pos.getZ()&15)<<4) | (pos.getX()&15);
        if (index<0) return false;
        if (!building) return occupied.get(index);
        occupied.set(index);
        return false;
    }
}
