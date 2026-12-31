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
import net.minecraft.world.phys.shapes.CollisionContext;


/** A legacy one-block mourner becomes a bust without overwriting the block above it. */
final class FuneraryStatue extends FuneraryStone {
    enum Part implements StringRepresentable {
        BUST, LOWER, UPPER;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    static final EnumProperty<Part> PART=EnumProperty.create("part",Part.class);

    FuneraryStatue(Properties p) {
        super(p.pushReaction(PushReaction.IMMOVEABLE),2,16);
        registerDefaultState(facing(Direction.NORTH).setValue(PART,Part.BUST));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var level=ctx.getLevel();
        var above=ctx.getClickedPos().above();
        var lower=super.getStateForPlacement(ctx).setValue(PART,Part.LOWER);
        if (level.isOutsideBuildHeight(above) || !level.getBlockState(above).canBeReplaced(ctx)
                || !level.isUnobstructed(lower.setValue(PART,Part.UPPER),above,CollisionContext.empty())) return null;
        return lower;
    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!level.isClientSide()) level.setBlock(pos.above(),state.setValue(PART,Part.UPPER),Block.UPDATE_ALL);
    }

    @Override protected void affectNeighborsAfterRemoval(BlockState old,ServerLevel level,BlockPos pos,boolean moved) {
        super.affectNeighborsAfterRemoval(old,level,pos,moved);
        var part=old.getValue(PART);
        if (part==Part.BUST || level.getBlockState(pos).is(this)) return;
        boolean base=part==Part.LOWER;
        var other=base ? pos.above() : pos.below();
        if (level.getBlockState(other)==old.setValue(PART,base ? Part.UPPER : Part.LOWER))
            level.removeBlock(other,false);
    }
}
