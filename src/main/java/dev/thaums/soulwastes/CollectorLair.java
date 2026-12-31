package dev.thaums.soulwastes;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;

import java.util.EnumMap;
import java.util.Optional;

import static dev.thaums.soulwastes.SoulWastes.id;

/** Look for a dry cave floor outside an intact bank of rock. The mouth faces that cave. */
final class CollectorLair extends Structure {
    static final int MOUTH = 16;
    private static final StructurePieceType PIECE = (ctx, tag) -> new Piece(tag);
    private static final StructureType<CollectorLair> TRAVELLER = type(false), INFESTED = type(true);
    private final boolean infested;

    private CollectorLair(StructureSettings settings, boolean infested) {
        super(settings);
        this.infested = infested;
    }

    private static StructureType<CollectorLair> type(boolean infested) {
        MapCodec<CollectorLair> codec = simpleCodec(settings -> new CollectorLair(settings, infested));
        return () -> codec;
    }

    static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id("collector_den"), PIECE);
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id("collector_lair"), TRAVELLER);
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id("infested_collector_lair"), INFESTED);
    }

    @Override public StructureType<?> type() { return infested ? INFESTED : TRAVELLER; }

    private static NoiseColumn column(GenerationContext ctx, BlockPos pos) {
        return ctx.chunkGenerator().getBaseColumn(pos.getX(), pos.getZ(), ctx.heightAccessor(), ctx.randomState());
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        int low = infested ? 35 : -42, high = infested ? 99 : 32;
        var center = ctx.chunkPos().getMiddleBlockPosition(0);
        if (!ctx.couldStructureExistInColumn(center.getX(), center.getZ(), low, high)) return Optional.empty();
        if (infested && RuinSite.overlapsCatacomb(ctx, MOUTH)) return Optional.empty();
        var rock = column(ctx, center);
        // Adjacent approaches share the same bank samples. Only fetch them
        // once a possible entrance has passed the cheaper checks.
        var banks = new EnumMap<Direction, NoiseColumn>(Direction.class);
        Direction face = Direction.Plane.HORIZONTAL.getRandomDirection(ctx.random());
        for (int turn=0; turn<4; turn++, face=face.getClockWise()) {
            var cave = column(ctx, center.relative(face, MOUTH));
            for (int y=low; y<=high; y++) {
                if (!cave.isSolid(y) || !cave.isEmpty(y+1) || !cave.isEmpty(y+2) || !cave.isEmpty(y+3)
                        || !rock.isSolid(y-2) || !rock.isSolid(y+4) || !rock.isSolid(y+12)) continue;
                if (!bank(ctx, center, banks, face.getCounterClockWise(), y)
                        || !bank(ctx, center, banks, face.getClockWise(), y)
                        || !bank(ctx, center, banks, face.getOpposite(), y)) continue;
                var floor = center.atY(y);
                var piece = new Piece(floor, face, infested, ctx.random().nextLong());
                return Optional.of(new GenerationStub(floor, builder -> builder.addPiece(piece)));
            }
        }
        return Optional.empty();
    }

    private static boolean bank(GenerationContext ctx, BlockPos center,
                                EnumMap<Direction, NoiseColumn> banks, Direction side, int y) {
        var col = banks.computeIfAbsent(side, d -> column(ctx, center.relative(d, 7)));
        return col.isSolid(y-2) && col.isSolid(y+9);
    }

    static final class Piece extends StructurePiece {
        final Direction face;
        final boolean infested;
        final long seed;

        Piece(BlockPos floor, Direction face, boolean infested, long seed) {
            super(PIECE, 0, new BoundingBox(floor).inflatedBy(MOUTH, 0, MOUTH)
                    .encapsulate(floor.below(3)).encapsulate(floor.above(13)));
            this.face = face;
            this.infested = infested;
            this.seed = seed;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            face = Direction.from2DDataValue(tag.getIntOr("Mouth", 0));
            infested = tag.getBooleanOr("Infested", false);
            seed = tag.getLongOr("DenSeed", 0);
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putInt("Mouth", face.get2DDataValue());
            tag.putBoolean("Infested", infested);
            tag.putLong("DenSeed", seed);
        }

        @Override public BlockPos getLocatorPosition() {
            return boundingBox.getCenter().atY(boundingBox.minY()+3);
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
            var target = level.getChunk(chunk.x(),chunk.z());
            var mask = target instanceof RuinFootprint.Owner owner ? owner.soulwastes$footprint(true) : null;
            if (mask != null) mask.building = true;
            try {
                var b = new RuinBuilder(level, clip, getLocatorPosition(), seed).facing(face);
                LairInterior.carve(b, seed, infested);
                b.collector(face, infested);
            } finally {
                if (mask != null) mask.building = false;
            }
        }
    }
}
