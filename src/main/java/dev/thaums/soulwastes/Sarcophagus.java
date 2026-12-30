package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

/** Facing runs from the effigy's head to its feet. Old single stones remain
 * independent, even if a player has built something beside them. */
final class Sarcophagus extends FuneraryStone {
    enum Section implements StringRepresentable {
        SINGLE, HEAD, FOOT;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    static final EnumProperty<Section> SECTION = EnumProperty.create("section",Section.class);

    Sarcophagus(Properties properties,int height) {
        super(properties.pushReaction(PushReaction.IMMOVEABLE),1,height);
        registerDefaultState(facing(Direction.NORTH).setValue(SECTION,Section.SINGLE));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SECTION);
    }

    @Override protected net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(BlockState s,net.minecraft.world.level.BlockGetter level,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext ctx) {
        if (this!=SoulBlocks.OPEN || s.getValue(SECTION)==Section.SINGLE) return getShape(s,level,pos,ctx);
        return box(1,0,1,15,3,15);
    }

    BlockState part(Direction face, Section which) { return facing(face).setValue(SECTION,which); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var pos=ctx.getClickedPos().relative(ctx.getHorizontalDirection());
        var level=ctx.getLevel();
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.getBlockState(pos).canBeReplaced(ctx)
                || !level.isUnobstructed(defaultBlockState(),pos,net.minecraft.world.phys.shapes.CollisionContext.empty())) return null;
        return part(ctx.getHorizontalDirection().getOpposite(),Section.FOOT);
    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!level.isClientSide()) level.setBlock(pos.relative(state.getValue(HORIZONTAL_FACING).getOpposite()),
                state.setValue(SECTION,Section.HEAD),Block.UPDATE_ALL);
    }

    // Only the broken half drops an item. Do not rely on order of placement
    // or a neighbour check across a chunk boundary during world generation.
    @Override protected void affectNeighborsAfterRemoval(BlockState old,ServerLevel level,BlockPos pos,boolean moved) {
        super.affectNeighborsAfterRemoval(old,level,pos,moved);
        var section=old.getValue(SECTION);
        if (section==Section.SINGLE || level.getBlockState(pos).is(this)) return;
        var face=old.getValue(HORIZONTAL_FACING);
        var other=pos.relative(section==Section.HEAD ? face : face.getOpposite());
        var expected=section==Section.HEAD ? Section.FOOT : Section.HEAD;
        if (level.getBlockState(other)==part(face,expected)) level.removeBlock(other,false);
    }
}
