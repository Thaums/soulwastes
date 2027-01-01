package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class SpoulVine extends Block {
    // Keep the original state IDs. Only the link touching the cap needs fronds.
    static final int STALK = 3, EXTENSION = 4;
    static final IntegerProperty FRUIT = IntegerProperty.create("fruit", 0, EXTENSION);
    private static final VoxelShape VINE = box(2, 0, 2, 14, 16, 14);
    SpoulVine(Properties p) {
        super(p.noCollision().randomTicks().lightLevel(s -> s.getValue(FRUIT) == 2 ? 11 : 0));
        registerDefaultState(defaultBlockState().setValue(FRUIT, 0));
    }

    static BlockState link() {
        return SoulBlocks.VINE.defaultBlockState().setValue(FRUIT, STALK);
    }

    static BlockState extension() {
        return SoulBlocks.VINE.defaultBlockState().setValue(FRUIT, EXTENSION);
    }

    private boolean stalk(BlockState state) {
        return state.is(this) && state.getValue(FRUIT) >= STALK;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FRUIT);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return VINE;
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var above = level.getBlockState(pos.above());
        return stalk(above) || above.isFaceSturdy(level, pos.above(), Direction.DOWN);
    }

    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
                                               BlockPos pos, Direction side, BlockPos other, BlockState next, RandomSource random) {
        return side == Direction.UP && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override protected boolean isRandomlyTicking(BlockState state) { return state.getValue(FRUIT) == 1; }

    @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(FRUIT) != 1 || random.nextInt(3) != 0) return;
        var support = pos.above();
        for (int i=0; i<2 && stalk(level.getBlockState(support)); i++) support = support.above();
        if (level.getBlockState(support).is(SoulBlocks.CAP))
            level.setBlockAndUpdate(pos, state.setValue(FRUIT, 2));
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(FRUIT) != 2) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            server.setBlockAndUpdate(pos, state.setValue(FRUIT, 1));
            popResource(server, pos, new ItemStack(SoulWastes.FRUIT));
            server.playSound(null, pos, SoundEvents.CAVE_VINES_PICK_BERRIES, SoundSource.BLOCKS, 1, 0.8f);
        }
        return InteractionResult.SUCCESS;
    }

    static final class Fruit extends Block {
        static final IntegerProperty BOB = IntegerProperty.create("bob", 0, 7);
        static final IntegerProperty SIDE = IntegerProperty.create("support", 0, 2);
        // Match the two cuboids and the five distinct heights in spoul_fruit.json.
        private static final VoxelShape FLOOR = outline(0), CEILING = outline(7);
        private static final VoxelShape MID = outline(3.5), UP = outline(4.5), DOWN = outline(2.5);
        private static final VoxelShape[] HOVER = {MID, UP, outline(5), UP, MID, DOWN, outline(2), DOWN};

        private static VoxelShape outline(double y) {
            return Shapes.or(box(5,y,5,11,y+7,11), box(6,y+7,6,10,y+9,10));
        }

        Fruit(Properties p) { super(p.noCollision().instabreak().lightLevel(state -> 13)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(SIDE, BOB);
        }

        @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (state.getValue(SIDE) == 0) level.scheduleTick(pos, this, 5);
        }

        @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(SIDE) != 0) return;
            level.setBlock(pos, state.cycle(BOB), UPDATE_CLIENTS);
            level.scheduleTick(pos, this, 5);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            Direction dir = context.getClickedFace();
            if (!dir.getAxis().isVertical()) return null;
            return defaultBlockState().setValue(SIDE, dir == Direction.UP ? 1 : 2);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return switch (state.getValue(SIDE)) {
                case 1 -> FLOOR;
                case 2 -> CEILING;
                default -> HOVER[state.getValue(BOB)];
            };
        }

        @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
                                                   BlockPos pos, Direction side, BlockPos other, BlockState next, RandomSource random) {
            int support = state.getValue(SIDE);
            if ((support == 1 && side == Direction.DOWN || support == 2 && side == Direction.UP) && next.isAir()) {
                ticks.scheduleTick(pos, this, 5);
                return state.setValue(SIDE, 0);
            }
            return state;
        }
    }
}
