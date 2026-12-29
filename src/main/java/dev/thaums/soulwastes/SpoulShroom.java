package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

final class SpoulShroom extends Block implements BonemealableBlock {
    // 0 is a single fungus. The lower and upper halves of a pair are 1 and 2.
    static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);
    private static final VoxelShape SMALL = box(3, 0, 3, 13, 9, 13);
    private static final VoxelShape TALL = box(3, 0, 3, 13, 16, 13);

    SpoulShroom(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(STAGE, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return s.getValue(STAGE) == 1 ? TALL : SMALL;
    }

    @Override protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        BlockState floor = level.getBlockState(pos.below());
        if (s.getValue(STAGE) == 2) return floor.is(this) && floor.getValue(STAGE) == 1;
        return floor.is(Blocks.SOUL_SAND) || floor.is(SoulBlocks.SAND) || floor.isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
                                               BlockPos pos, Direction side, BlockPos other, BlockState next, RandomSource random) {
        if (side == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        if (side == Direction.UP && state.getValue(STAGE) == 1 && !next.is(this)) return defaultBlockState();
        return state;
    }

    @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, BonemealSource source) {
        return state.getValue(STAGE) == 0 && pos.getY() < level.getMaxY() && level.isEmptyBlock(pos.above());
    }

    @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state, BonemealSource source) {
        return true;
    }

    @Override public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state, BonemealSource source) {
        plant(level, pos, true);
    }

    void plant(LevelAccessor level, BlockPos pos, boolean pair) {
        level.setBlock(pos, defaultBlockState().setValue(STAGE, pair ? 1 : 0), UPDATE_CLIENTS);
        if (pair) level.setBlock(pos.above(), defaultBlockState().setValue(STAGE, 2), UPDATE_CLIENTS);
    }

    boolean grow(ServerLevel level, BlockPos pos) {
        var root = level.getBlockState(pos).getValue(STAGE) == 2 ? pos.below() : pos;
        var floor = level.getBlockState(root.below());
        if (!floor.is(Blocks.SOUL_SAND) && !floor.is(Blocks.SOUL_SOIL) && !floor.is(SoulBlocks.SAND)) return false;
        return giant(level, root, level.getRandom(), false);
    }

    // Validate the whole trunk and cap before consuming a soul or touching the world.
    static boolean giant(LevelAccessor level, BlockPos root, RandomSource random, boolean shelf) {
        int height = shelf ? 0 : 4 + random.nextInt(4);
        int radius = shelf ? 2 : 2 + random.nextInt(2);
        var top = root.above(height);
        if (top.getY() >= level.getMaxY()) return false;
        for (int i = 0; i < height; i++) {
            var s = level.getBlockState(root.above(i));
            if (!s.isAir() && !(i < 2 && s.is(SoulBlocks.SHROOM))) return false;
        }
        List<BlockPos> cap = new ArrayList<>();
        List<BlockPos> rim = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            int d = x*x + z*z;
            if (d > radius*radius + 1) continue;
            var pos = top.offset(x, 0, z);
            if (!level.isEmptyBlock(pos)) {
                if (shelf) continue;
                return false;
            }
            cap.add(pos);
            if (d >= (radius - 1) * (radius - 1) + 1 && level.isEmptyBlock(pos.below())) rim.add(pos.below());
        }
        if (cap.size() < 6 || rim.isEmpty()) return false;
        for (int i = 0; i < height; i++)
            level.setBlock(root.above(i), SoulBlocks.STEM.defaultBlockState(), UPDATE_CLIENTS);
        for (var pos : cap) level.setBlock(pos, SoulBlocks.CAP.defaultBlockState(), UPDATE_CLIENTS);
        int first = random.nextInt(rim.size());
        for (int i = 0; i < rim.size(); i++) {
            if (i != first && random.nextInt(3) != 0) continue;
            boolean fruit = i == first || random.nextBoolean();
            level.setBlock(rim.get(i), SoulBlocks.VINE.defaultBlockState().setValue(SpoulVine.FRUIT, fruit ? 2 : 0), UPDATE_CLIENTS);
        }
        return true;
    }
}
