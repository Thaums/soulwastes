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

import java.util.List;
import java.util.Locale;

/** Old busts and two-block figures keep their footprint in existing builds. */
final class FuneraryStatue extends FuneraryStone {
    enum Part implements StringRepresentable {
        BUST(0), LOWER(0), UPPER(1), PLINTH(0), BODY(1), CROWN(2);

        final int offset;
        Part(int offset) { this.offset=offset; }

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
    static final EnumProperty<Part> PART=EnumProperty.create("part",Part.class);
    static final List<Part> FIGURE=List.of(Part.PLINTH,Part.BODY,Part.CROWN);
    private static final List<Part> LEGACY=List.of(Part.LOWER,Part.UPPER);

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
        var lower=super.getStateForPlacement(ctx).setValue(PART,Part.PLINTH);
        for (var part : FIGURE) {
            if (part.offset==0) continue;
            var at=ctx.getClickedPos().above(part.offset);
            if (level.isOutsideBuildHeight(at) || !level.getBlockState(at).canBeReplaced(ctx)
                    || !level.isUnobstructed(lower.setValue(PART,part),at,CollisionContext.empty())) return null;
        }
        return lower;
    }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (level.isClientSide()) return;
        for (var part : FIGURE) if (part.offset>0)
            level.setBlock(pos.above(part.offset),state.setValue(PART,part),Block.UPDATE_ALL);
    }

    @Override protected void affectNeighborsAfterRemoval(BlockState old,ServerLevel level,BlockPos pos,boolean moved) {
        super.affectNeighborsAfterRemoval(old,level,pos,moved);
        var part=old.getValue(PART);
        if (part==Part.BUST || level.getBlockState(pos).is(this)) return;
        var base=pos.below(part.offset);
        // Match the precise part and orientation so stacked statues stay independent.
        for (var other : LEGACY.contains(part) ? LEGACY : FIGURE) {
            if (other==part) continue;
            var at=base.above(other.offset);
            if (level.getBlockState(at)==old.setValue(PART,other)) level.removeBlock(at,false);
        }
    }
}
