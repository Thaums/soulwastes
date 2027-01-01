package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Set;

/** The royal post survives chunk unloading. A dead Queen releases only her own crypt. */
public final class CatacombSpawns {
    private static final AttachmentType<Set<BlockPos>> CLEARED=AttachmentRegistry.createPersistent(
            SoulWastes.id("cleared_catacombs"),BlockPos.CODEC.listOf().xmap(Set::copyOf,java.util.List::copyOf));

    static void register() { WardProtection.register(); }

    static Set<BlockPos> cleared(ServerLevel level) { return level.getAttachedOrElse(CLEARED,Set.of()); }

    static void defeated(ServerLevel level,BlockPos heart) {
        var cleared=new HashSet<>(level.getAttachedOrElse(CLEARED,Set.of()));
        if (cleared.add(heart.immutable())) {
            level.setAttached(CLEARED,Set.copyOf(cleared));
            WardProtection.defeated(level,heart);
        }
    }

    public static boolean blocked(ServerLevelAccessor world,EntitySpawnReason reason,BlockPos pos) {
        if (reason!=EntitySpawnReason.NATURAL && reason!=EntitySpawnReason.CHUNK_GENERATION) return false;
        if (world instanceof WorldGenRegion region) {
            // The generation worker already has this chunk's exact carved mask.
            // Never request structure starts or live entity data on that thread.
            if (region.getChunk(pos.getX()>>4,pos.getZ()>>4) instanceof RuinFootprint.Owner owner) {
                var mask=owner.soulwastes$footprint(false);
                return mask!=null && mask.royal && mask.blocks(pos);
            }
            return false;
        }
        if (!(world instanceof ServerLevel level)) return false;
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return false;
        for (var structure:chunk.getAllReferences().keySet()) {
            if (structure.type()!=Ruins.Kind.CATACOMBS.type) continue;
            var start=level.structureManager().getStructureWithPieceAt(pos.getX(),pos.getY(),pos.getZ(),structure);
            if (start==null) continue;
            for (var part:start.getPieces()) {
                if (part instanceof Ruins.Piece piece && protectedAt(level,piece,pos)) return true;
            }
        }
        return false;
    }

    static boolean protectedAt(ServerLevel level,Ruins.Piece piece,BlockPos pos) {
        if (piece.nurseryHeight==0 || piece.kind!=Ruins.Kind.CATACOMBS || !piece.getBoundingBox().isInside(pos))
            return false;
        var floor=piece.paving();
        // The structure box extends to the surface across the entire maze.
        // Above the crypt roofs only the entrance and stairwell belong to it.
        int roof=piece.axes==null ? 27 : Math.max(23,DeepPlan.top(piece.levels)+8);
        if (pos.getY()>floor.getY()+roof) {
            var door=piece.getLocatorPosition();
            if (Math.abs(pos.getX()-door.getX())>6 || Math.abs(pos.getZ()-door.getZ())>6) return false;
        }
        if (level.getAttachedOrElse(CLEARED,Set.of()).contains(floor)) return false;
        // Older worlds never recorded deaths. Infer one only when the entire
        // ward is present, including its entities. Never load chunks to check.
        if (level.getGameTime()>=piece.nextQueenCheck) {
            piece.nextQueenCheck=level.getGameTime()+100;
            if (emptyWard(level,piece,floor)) {
                defeated(level,floor);
                return false;
            }
        }
        return true;
    }

    private static boolean emptyWard(ServerLevel level,Ruins.Piece piece,BlockPos floor) {
        var nest=piece.axes!=null ? floor : floor.offset(QueenChamber.landing(piece.layout())).east(QueenChamber.OFFSET);
        int x=nest.getX(), z=nest.getZ();
        int r=piece.axes!=null ? QueenWing.SPAN+QueenWing.RADIUS : QueenWing.RADIUS;
        boolean wing=piece.axes==null && piece.nurseryHeight==QueenChamber.HEIGHT;
        int east=x+r+(wing ? QueenWing.WIDTH : 0);
        int north=z-r-(wing ? QueenWing.DEPTH : 0);
        for (int cx=(x-r)>>4;cx<=east>>4;cx++)
            for (int cz=north>>4;cz<=(z+r)>>4;cz++)
                if (!level.areEntitiesActuallyLoadedAndTicking(new ChunkPos(cx,cz))) return false;
        return level.getEntitiesOfClass(RipperQueen.class,AABB.of(piece.getBoundingBox()),
                q->q.isAlive() && q.belongsTo(floor)).isEmpty();
    }
}
