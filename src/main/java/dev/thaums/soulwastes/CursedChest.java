package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

public final class CursedChest extends ChestBlock {
    CursedChest(Properties properties) {
        super(() -> SoulBlocks.CHEST_TYPE, SoundEvents.CHEST_OPEN, SoundEvents.CHEST_CLOSE, properties);
    }

    @Override public Storage newBlockEntity(BlockPos pos, BlockState state) {
        return new Storage(pos, state);
    }

    // Both halves consult the same two inputs, including when an already
    // open chest receives power. Hoppers and comparator reads remain vanilla.
    public static boolean locked(Level level, BlockPos pos, BlockState state) {
        return level.hasNeighborSignal(pos) || state.getValue(TYPE) != ChestType.SINGLE
                && level.hasNeighborSignal(getConnectedBlockPos(pos, state));
    }

    @Override protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return locked(level, pos, state) ? null : super.getMenuProvider(state, level, pos);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        if (!locked(level, pos, state)) return super.useWithoutItem(state, level, pos, player, hit);
        if (!level.isClientSide()) {
            player.sendOverlayMessage(Component.translatable("soulwastes.chest_locked"));
            level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.7f, 0.72f);
        }
        return InteractionResult.SUCCESS;
    }

    public static final class Storage extends ChestBlockEntity {
        Storage(BlockPos pos, BlockState state) { super(SoulBlocks.CHEST_TYPE, pos, state); }

        @Override protected Component getDefaultName() { return Component.translatable("block.soulwastes.cursed_chest"); }

        @Override public boolean canOpen(Player player) {
            return !locked(level, worldPosition, getBlockState()) && super.canOpen(player);
        }

        @Override public boolean stillValid(Player player) {
            return super.stillValid(player) && !locked(level, worldPosition, getBlockState());
        }
    }
}
