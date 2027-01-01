package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Mining prediction and the server must agree even when the Queen's chunk
 * is unloaded. Derive this flag from the saved defeat once per loaded chunk,
 * without rewriting the thousands of blocks lining a sanctum. */
public final class WardProtection {
    private static final AttachmentType<Boolean> RELEASED=AttachmentRegistry.create(SoulWastes.id("unsealed"),
            b -> b.syncWith(ByteBufCodecs.BOOL,AttachmentSyncPredicate.all()));

    static void register() {
        ServerChunkEvents.CHUNK_LOAD.register((level,chunk,fresh) -> loaded(level,chunk));
        CryptLanding.register();
    }

    // Structure references point at the entrance chunk. Older layouts put
    // the origin there. Later layouts offset the centre from the entrance.
    static void loaded(ServerLevel level, LevelChunk chunk) {
        if (CatacombSpawns.cleared(level).isEmpty() || chunk.hasAttached(RELEASED) || chunk.getAllReferences().isEmpty()) return;
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (entry.getKey().type()!=Ruins.Kind.CATACOMBS.type) continue;
            for (var section : chunk.getSections()) {
                if (!section.maybeHas(CryptWard::protectedBlock)) continue;
                for (long start : entry.getValue()) {
                    var cp=ChunkPos.unpack(start);
                    var middle=cp.getMiddleBlockPosition(0);
                    var axes=CryptLayout.choose(level.getSeed(),cp);
                    for (var floor : CatacombSpawns.cleared(level)) {
                        var at=floor.atY(0);
                        if (at.equals(middle) || at.offset(axes.stairs()).equals(middle)
                                || at.offset(CryptLayout.ORIGINAL.stairs()).equals(middle)) {
                            chunk.setAttached(RELEASED,true);
                            return;
                        }
                    }
                }
                break;
            }
        }
    }

    static void defeated(ServerLevel level,BlockPos heart) {
        // Include the long eastern annex on the older, asymmetric floor plan.
        int radius=Math.max(CryptMaze.RADIUS,48+QueenWing.EXTENSION);
        for (int x=(heart.getX()-radius)>>4;x<=(heart.getX()+radius)>>4;x++)
            for (int z=(heart.getZ()-radius)>>4;z<=(heart.getZ()+radius)>>4;z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if (chunk!=null) loaded(level,chunk);
            }
    }

    public static boolean released(BlockState state, BlockGetter world, BlockPos pos) {
        if (!CryptWard.protectedBlock(state) || !(world instanceof Level level)) return false;
        var chunk=level.getChunk(pos.getX()>>4,pos.getZ()>>4,ChunkStatus.FULL,false);
        return chunk!=null && chunk.hasAttached(RELEASED);
    }
}
