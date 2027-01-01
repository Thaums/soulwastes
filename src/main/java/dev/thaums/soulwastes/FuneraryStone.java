package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Common horizontal placement and rotation for funeral carvings. */
class FuneraryStone extends Block {
    private final VoxelShape northSouth, eastWest;

    FuneraryStone(Properties p,int inset,int height) {
        this(p,inset,height,inset);
    }

    FuneraryStone(Properties p,int inset,int height,double depthInset) {
        super(p.noOcclusion());
        northSouth=box(inset,0,depthInset,16-inset,height,16-depthInset);
        eastWest=depthInset==inset ? northSouth : box(depthInset,0,inset,16-depthInset,height,16-inset);
        registerDefaultState(facing(Direction.NORTH));
    }

    BlockState facing(Direction d) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,d);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter level,BlockPos p,CollisionContext ctx) {
        return s.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis()==Direction.Axis.Z ? northSouth : eastWest;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return facing(context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState s,Rotation rotation) {
        return s.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override protected BlockState mirror(BlockState s,Mirror mirror) {
        return s.setValue(BlockStateProperties.HORIZONTAL_FACING, mirror.mirror(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
}
