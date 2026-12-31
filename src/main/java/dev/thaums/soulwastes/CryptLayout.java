package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;

import java.util.SplittableRandom;

/** Both sides point away from the Queen. Choose them before sampling terrain,
 * so adjacent structures can reconstruct the footprint without loading chunks. */
record CryptLayout(Direction entrance, int flank, Direction shaft) {
    static final CryptLayout ORIGINAL = new CryptLayout(Direction.NORTH, 0, Direction.WEST);
    private static final int OFFSET = 32;

    private static SplittableRandom random(long seed, ChunkPos start) {
        return new SplittableRandom(seed ^ start.pack() ^ 0x43415441434f4d42L);
    }

    static CryptLayout choose(long seed, ChunkPos start) {
        var random = random(seed, start);
        // An off-centre stair leaves the middle bay for the Grand Shaft
        // even when both rolls pick the same side.
        return new CryptLayout(Direction.from2DDataValue(random.nextInt(4)),
                random.nextBoolean() ? OFFSET : -OFFSET, Direction.from2DDataValue(random.nextInt(4)));
    }

    static long priority(long seed, ChunkPos start) {
        return random(seed, start).nextLong();
    }

    BlockPos stairs() {
        return BlockPos.ZERO.relative(entrance, CryptMaze.INNER).relative(entrance.getClockWise(), flank);
    }

    BlockPos throne() { return BlockPos.ZERO.relative(shaft, CryptMaze.INNER); }

    BlockPos landing(int deck) {
        return throne().above(deck).relative(shaft.getCounterClockWise(), deck - 6);
    }

    BlockPos gate(int deck) {
        return landing(deck).relative(shaft.getOpposite(), GrandShaft.RADIUS).above(2);
    }

    // The shaft template faces west while RuinBuilder.facing turns local north.
    Direction shaftFacing() { return shaft.getClockWise(); }

    void save(CompoundTag tag) {
        tag.putInt("EntranceSide", entrance.get2DDataValue());
        tag.putInt("EntranceFlank", flank);
        tag.putInt("RegentSide", shaft.get2DDataValue());
    }

    static CryptLayout load(CompoundTag tag) {
        int flank = tag.getIntOr("EntranceFlank", 0);
        if (Math.abs(flank) != OFFSET) return ORIGINAL;
        return new CryptLayout(Direction.from2DDataValue(tag.getIntOr("EntranceSide", 2)), flank,
                Direction.from2DDataValue(tag.getIntOr("RegentSide", 1)));
    }
}
