package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.Vec3;

/** A single-use redstone output. Consume the seal even in Peaceful and never
 * stock a lootable dispenser with spawn eggs. Short observer pulses latch. */
final class GraveSeal extends Block {
    GraveSeal(Properties properties) { super(properties); }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos,
                                               Block source, Orientation orientation, boolean moving) {
        if (level instanceof ServerLevel server && server.hasNeighborSignal(pos))
            server.scheduleTick(pos,this,8);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlockAndUpdate(pos,Blocks.SOUL_SAND.defaultBlockState());
        level.levelEvent(2001,pos,Block.getId(state));
        level.playSound(null,pos,SoundEvents.SOUL_ESCAPE,SoundSource.BLOCKS,1.5f,0.55f);
        if (level.getDifficulty()==Difficulty.PEACEFUL) return;
        int count = 0;
        for (var side : new Direction[]{Direction.UP,Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST}) {
            var at = pos.relative(side);
            if (!level.hasChunkAt(at) || !level.getFluidState(at).isEmpty()) continue;
            var ghoul = WastesMobs.GHOUL.create(level,EntitySpawnReason.TRIGGERED);
            if (ghoul==null) return;
            ghoul.snapTo(Vec3.atBottomCenterOf(at));
            if (!level.noCollision(ghoul) || !level.isUnobstructed(ghoul)) continue;
            ghoul.emergeFromSeal();
            if (level.addFreshEntity(ghoul) && ++count==2) break;
        }
    }
}
