package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

/** Each stone owns its own drops, even when a tomb straddles a chunk boundary.
 * Both ends present the same inventory, head rows first. */
final class ClosedSarcophagus extends Sarcophagus implements EntityBlock {
    private static final VoxelShape LID=box(0,0,0,16,9,16);
    private static final VoxelShape FACE=box(4,9,6,12,14,14);
    private static final Map<Direction,VoxelShape> SINGLE=Shapes.rotateHorizontal(Shapes.or(LID,FACE,
            box(4,9,3,12,12,6)));
    // Split the effigy's arms and folded hands at the block boundary.
    private static final Map<Direction,VoxelShape> HEAD=Shapes.rotateHorizontal(Shapes.or(LID,FACE,
            box(1,9,0,15,12,5),box(4,9,5,12,12,6),box(1,12,0,15,14,1)));
    private static final Map<Direction,VoxelShape> FOOT=Shapes.rotateHorizontal(Shapes.or(LID,
            box(4,9,1,12,12,5),box(3,9,5,13,12,13),box(1,9,13,15,14,16)));

    ClosedSarcophagus(Properties properties) { super(properties); }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        var shapes=switch (s.getValue(SECTION)) {
            case SINGLE -> SINGLE;
            case HEAD -> HEAD;
            case FOOT -> FOOT;
        };
        return shapes.get(s.getValue(HORIZONTAL_FACING));
    }

    @Override public Storage newBlockEntity(BlockPos pos,BlockState state) { return new Storage(pos,state); }

    private static BlockPos partner(BlockState s,BlockPos pos) {
        var dir=s.getValue(HORIZONTAL_FACING);
        return pos.relative(s.getValue(SECTION)==Section.HEAD ? dir : dir.getOpposite());
    }

    private record Pair(Storage head, Storage foot) {
        Container inventory() { return foot==null ? head : new CompoundContainer(head,foot); }
    }

    private Pair pair(BlockState s,Level level,BlockPos p) {
        if (!(level.getBlockEntity(p) instanceof Storage here)) return null;
        if (s.getValue(SECTION)==Section.SINGLE) return new Pair(here,null);
        boolean head=s.getValue(SECTION)==Section.HEAD;
        var q=partner(s,p);
        if (!level.hasChunkAt(q) || level.getBlockState(q)!=part(s.getValue(HORIZONTAL_FACING),head ? Section.FOOT : Section.HEAD)
                || !(level.getBlockEntity(q) instanceof Storage there)) return null;
        return head ? new Pair(here,there) : new Pair(there,here);
    }

    boolean hasLoot(BlockState state,Level level,BlockPos at) {
        var ends=pair(state,level,at);
        return ends!=null && (ends.head.getLootTable()!=null || ends.foot!=null && ends.foot.getLootTable()!=null
                || !ends.inventory().isEmpty());
    }

    @Override protected MenuProvider getMenuProvider(BlockState s,Level level,BlockPos p) {
        var pair=pair(s,level,p);
        if (pair==null) return null;
        if (pair.foot==null) return pair.head;
        var title=pair.foot.getCustomName()!=null ? pair.foot.getDisplayName() : pair.head.getDisplayName();
        return new SimpleMenuProvider((id,inv,player) -> {
            if (!pair.head.canOpen(player) || !pair.foot.canOpen(player)) return null;
            pair.head.unpackLootTable(player);
            pair.foot.unpackLootTable(player);
            return ChestMenu.sixRows(id,inv,pair.inventory());
        },title);
    }

    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos p,Player player,BlockHitResult hit) {
        if (!level.isClientSide()) {
            var menu=getMenuProvider(s,level,p);
            if (menu!=null && player.openMenu(menu).isPresent())
                level.playSound(null,p,SoundEvents.GRINDSTONE_USE,SoundSource.BLOCKS,.4f,.62f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }

    @Override protected int getAnalogOutputSignal(BlockState s,Level level,BlockPos p,Direction dir) {
        var pair=pair(s,level,p);
        return pair==null ? 0 : AbstractContainerMenu.getRedstoneSignalFromContainer(pair.inventory());
    }

    static final class Storage extends RandomizableContainerBlockEntity {
        private NonNullList<ItemStack> items=NonNullList.withSize(27,ItemStack.EMPTY);

        Storage(BlockPos pos,BlockState state) { super(SoulBlocks.TOMB_TYPE,pos,state); }

        @Override public int getContainerSize() { return items.size(); }
        @Override protected NonNullList<ItemStack> getItems() { return items; }
        @Override protected void setItems(NonNullList<ItemStack> contents) { items=contents; }
        @Override protected Component getDefaultName() { return SoulBlocks.TOMB.getName(); }
        @Override protected AbstractContainerMenu createMenu(int id,Inventory inv) { return ChestMenu.threeRows(id,inv,this); }

        @Override protected void saveAdditional(ValueOutput out) {
            super.saveAdditional(out);
            if (!trySaveLootTable(out)) ContainerHelper.saveAllItems(out,items);
        }

        @Override protected void loadAdditional(ValueInput in) {
            super.loadAdditional(in);
            items.clear();
            if (!tryLoadLootTable(in)) ContainerHelper.loadAllItems(in,items);
        }

        @Override public void setChanged() {
            super.setChanged();
            var s=getBlockState();
            if (level==null || s.getValue(SECTION)==Section.SINGLE) return;
            var other=partner(s,worldPosition);
            if (level.hasChunkAt(other)) level.updateNeighbourForOutputSignal(other,s.getBlock());
        }
    }
}
