package dev.thaums.soulwastes;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.*;

import static dev.thaums.soulwastes.SoulWastes.id;

final class Ruins extends Structure {
    static final ResourceKey<LootTable> REMAINS = loot("buried_remains"), CRYPT = loot("crypt"), VAULT = loot("vault"),
            SEALED = loot("sealed_crypt"), SARCOPHAGUS = loot("sarcophagus");
    static final StructurePieceType PIECE = (ctx, tag) -> new Piece(tag);

    enum Kind {
        SHRINE(7), MAUSOLEUM(8), CATACOMBS(48);
        final int radius;
        final StructureType<Ruins> type;
        Kind(int radius) {
            this.radius = radius;
            MapCodec<Ruins> codec = simpleCodec(settings -> new Ruins(settings, this));
            this.type = () -> codec;
        }
        String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private final Kind kind;
    private Ruins(StructureSettings settings, Kind kind) { super(settings); this.kind = kind; }

    static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id("ruin"), PIECE);
        for (var k : Kind.values()) Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id(k.key()), k.type);
    }

    private static ResourceKey<LootTable> loot(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, id("chests/" + name));
    }

    static void chest(WorldGenLevel level, BlockPos pos, ResourceKey<LootTable> loot, long seed) {
        chest(level, pos, SoulBlocks.CHEST.defaultBlockState(), loot, seed);
    }

    static void chest(WorldGenLevel level, BlockPos pos, BlockState state, ResourceKey<LootTable> loot, long seed) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos) instanceof CursedChest.Storage chest) chest.setLootTable(loot, seed);
    }

    @Override public StructureType<?> type() { return kind.type; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        var cp = ctx.chunkPos();
        int x = cp.getMiddleBlockX(), z = cp.getMiddleBlockZ();
        if (!ctx.couldStructureExistInColumn(x, z, 36, 114)) return Optional.empty();
        if (kind != Kind.CATACOMBS && RuinSite.overlapsCatacomb(ctx, kind.radius)) return Optional.empty();
        var axes = kind == Kind.CATACOMBS ? CryptLayout.choose(ctx.seed(), cp) : null;
        if (axes != null && RuinSite.crowded(ctx, axes)) return Optional.empty();
        var generator = ctx.chunkGenerator();
        var center = generator.getBaseColumn(x, z, ctx.heightAccessor(), ctx.randomState());
        record Surface(int y, int score) {}
        var surfaces = new ArrayList<Surface>();
        for (int y = 36; y <= 114; y++) {
            if (!center.isSolid(y)) continue;
            int air = 0;
            while (air < 8 && center.isEmpty(y+air+1)) air++;
            if (air < 6) continue;
            int score = air * 2 - Math.abs(64-y)/3;
            for (int i = 1; i <= 18; i++) if (center.isSolid(y-i)) score++;
            surfaces.add(new Surface(y, score));
        }
        surfaces.sort(Comparator.comparingInt(Surface::score).reversed());
        var rock = RuinSite.terrain(ctx, x, z);
        var centerOffset = axes == null ? BlockPos.ZERO : axes.stairs();
        var footprint = axes == null ? rock : RuinSite.terrain(ctx,x-centerOffset.getX(),z-centerOffset.getZ());
        for (var surface : surfaces) {
            int y = surface.y();

            if (!ctx.validBiome().test(ctx.noiseBiomeResolver().getNoiseBiome(
                    QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z)))) continue;
            int open = 0;
            for (int dx : new int[]{-4,4}) for (int dz : new int[]{-4,4}) {
                var corner = generator.getBaseColumn(x+dx,z+dz,ctx.heightAccessor(),ctx.randomState());
                if (corner.isEmpty(y+4)) open++;
            }
            if (open < 3) continue;
            long seed = ctx.random().nextLong();
            int sink=kind==Kind.MAUSOLEUM && Mausoleum.style(seed)==Mausoleum.Style.SUNKEN ? 2 : 0;
            var entrance=cp.getMiddleBlockPosition(y-sink);
            int levels, extra;
            if (kind==Kind.CATACOMBS) {
                var depth=RuinSite.depth(seed,y,generator.getSeaLevel(),generator.getMinY(),rock,footprint);
                if (depth==null) continue;
                levels=depth.levels();
                extra=depth.extra();
            } else {
                levels=kind==Kind.MAUSOLEUM ? 1 : 0;
                extra=RuinSite.descent(kind,y-sink,rock);
                if (extra<0) continue;
            }
            return Optional.of(new GenerationStub(entrance, builder ->
                    builder.addPiece(new Piece(kind, entrance, seed, extra, levels, axes))));
        }
        return Optional.empty();
    }

    // Save the seed with the bounding box. Every chunk regenerates the same
    // layout, independently of chunk order or the state of the decoration RNG.
    static final class Piece extends StructurePiece {
        final Kind kind;
        final long seed;
        final boolean tiered;
        final boolean burials;
        final int levels;
        final boolean spiral;
        final boolean alignVault, grand;
        final int nurseryHeight;
        final CryptLayout axes;
        private DeepPlan cached;
        long nextQueenCheck; // Server thread only, never serialized.

        Piece(Kind kind, BlockPos entrance, long seed) {
            this(kind, entrance, seed, 0);
        }

        Piece(Kind kind, BlockPos entrance, long seed, int extra) {
            this(kind, entrance, seed, extra, 0);
        }

        Piece(Kind kind, BlockPos entrance, long seed, int extra, int levels) {
            this(kind,entrance,seed,extra,levels,null);
        }

        private static BoundingBox bounds(Kind kind,BlockPos entrance,int extra,int levels,CryptLayout axes) {
            var center=axes!=null ? entrance.subtract(axes.stairs()) : entrance;
            int radius=axes!=null ? CryptMaze.RADIUS : kind.radius;
            int extension=axes==null && levels>=3 ? QueenWing.EXTENSION : 0;
            return new BoundingBox(center.getX()-radius,entrance.getY()-21-extra-DeepPlan.top(levels),center.getZ()-radius,
                    center.getX()+radius+extension,entrance.getY()+8,center.getZ()+radius);
        }

        Piece(Kind kind,BlockPos entrance,long seed,int extra,int levels,CryptLayout axes) {
            super(PIECE,0,bounds(kind,entrance,extra,levels,axes));
            this.kind = kind;
            this.seed = seed;
            this.levels = levels;
            this.axes=axes;
            spiral = levels>=3;
            alignVault = levels>=3;
            grand = levels>=3;
            nurseryHeight = grand ? QueenChamber.HEIGHT : 0;
            tiered = kind==Kind.CATACOMBS;
            burials = kind!=Kind.SHRINE;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            kind = Kind.valueOf(tag.getStringOr("Ruin", "SHRINE"));
            tiered = tag.getBooleanOr("Galleries",false);
            burials = tag.getBooleanOr("Burials",false);
            levels = Math.clamp(tag.getIntOr("DepthLevels",0),0,5);
            // Never put half of a seal or staircase into a partially generated ruin.
            spiral = tag.getBooleanOr("Spiral",false);
            // Don't rotate half a double chest in a partially generated vault.
            axes=levels>=3 && tag.getBooleanOr("CentralSanctum",false) ? CryptLayout.load(tag) : null;
            nurseryHeight = !tag.getBooleanOr("RoyalNursery",false) ? 0
                    : !tag.getBooleanOr("HighVault",false) ? QueenChamber.LEGACY
                    : tag.getBooleanOr("BroodWing",false) ? QueenChamber.HEIGHT : QueenChamber.SINGLE;
            grand = tag.getBooleanOr("GrandShaft",false);
            alignVault = tag.getBooleanOr("AlignVault",false);
            seed = tag.getLongOr("LayoutSeed", 0L);
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putBoolean("Galleries",tiered);
            tag.putBoolean("Burials",burials);
            tag.putString("Ruin", kind.name());
            tag.putInt("DepthLevels",levels);
            tag.putBoolean("CentralSanctum",axes!=null);
            if (axes!=null) axes.save(tag);
            tag.putBoolean("Spiral",spiral);
            tag.putBoolean("GrandShaft",grand);
            tag.putBoolean("RoyalNursery",nurseryHeight>0);
            tag.putBoolean("HighVault",nurseryHeight>=QueenChamber.SINGLE);
            tag.putBoolean("BroodWing",nurseryHeight==QueenChamber.HEIGHT);
            tag.putBoolean("AlignVault",alignVault);
            tag.putLong("LayoutSeed", seed);
        }

        @Override public BlockPos getLocatorPosition() {
            // Legacy catacombs had a horizontal radius of 47 instead of 48.
            var center=boundingBox.getCenter().atY(boundingBox.maxY()-8);
            if (axes!=null) return center.offset(axes.stairs());
            return nurseryHeight>0 ? new BlockPos(boundingBox.minX()+kind.radius,center.getY(),center.getZ()) : center;
        }

        // Chunks may be decorated in parallel. Publish the completed plan once.
        synchronized DeepPlan layout() {
            if (cached==null) cached=new DeepPlan(seed,levels,axes);
            return cached;
        }

        BlockPos paving() {
            var floor=getLocatorPosition().above(RuinBuilder.FLOOR-extraDescent()-DeepPlan.top(levels));
            return axes==null ? floor : floor.subtract(axes.stairs());
        }

        int extraDescent() {
            // The bounds already travel with the piece. Older pieces extend 20 blocks down.
            return Math.max(0, getLocatorPosition().getY() - 21 - DeepPlan.top(levels) - boundingBox.minY());
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
            var target = level.getChunk(chunk.x(),chunk.z());
            var mask = target instanceof RuinFootprint.Owner owner ? owner.soulwastes$footprint(true) : null;
            if (mask!=null) mask.building = true;
            if (mask!=null && nurseryHeight>0) mask.royal=true;
            try {
                new RuinBuilder(level, clip, getLocatorPosition(), seed)
                        .build(kind, extraDescent(), tiered, burials, levels, spiral, alignVault, grand, nurseryHeight, levels>=3 ? layout() : null);
            } finally {
                if (mask!=null) mask.building = false;
            }
        }
    }
}
