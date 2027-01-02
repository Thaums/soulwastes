package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Stable bounds of the original nursery, independent of the Queen's current room. */
record QueenWard(BlockPos floor, int deck, int height, boolean central) {
    static final StreamCodec<FriendlyByteBuf,QueenWard> CODEC=StreamCodec.composite(
            BlockPos.STREAM_CODEC,QueenWard::floor, ByteBufCodecs.VAR_INT,QueenWard::deck,
            ByteBufCodecs.VAR_INT,QueenWard::height, ByteBufCodecs.BOOL,QueenWard::central,QueenWard::new);

    // Clients sample ambient particles up to 31 blocks away, including through the gate.
    boolean nearby(BlockPos pos) {
        return Math.abs(pos.getX()-floor.getX())<=QueenWing.WIDTH+QueenWing.RADIUS+32
                && Math.abs(pos.getZ()-floor.getZ())<=QueenWing.DEPTH+QueenWing.RADIUS+32
                && Math.abs(pos.getY()-floor.getY())<=32+22+Math.abs(deck);
    }

    boolean contains(BlockPos pos) {
        int x=pos.getX()-floor.getX(), y=pos.getY()-floor.getY(), z=pos.getZ()-floor.getZ();
        if (height!=QueenChamber.HEIGHT) return Math.abs(x)<8 && Math.abs(z)<8 && y>0 && y<height;
        if (Math.abs(x)>QueenWing.WIDTH+QueenWing.RADIUS || Math.abs(z)>QueenWing.DEPTH+QueenWing.RADIUS)
            return false;
        return QueenWing.contains(central,deck,x,y,z);
    }
}
