package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class PossessedSand extends SoulSandBlock implements EntityBlock {
    // Store raw points, so a player mining someone else's sand receives exactly
    // what went in, independently of the two players' current levels.
    static final int CAPACITY = 1395; // vanilla cost of reaching level 30 from 0
    static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 5);

    PossessedSand(Properties properties) {
        super(properties.lightLevel(s -> s.getValue(CHARGE) * 2));
        registerDefaultState(defaultBlockState().setValue(CHARGE, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Store(pos, state);
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(85) == 0)
            level.playLocalSound(pos, SoundEvents.SOUL_ESCAPE, SoundSource.BLOCKS, 0.34f, 0.55f + random.nextFloat() * 0.3f, false);
    }

    // Check feet rather than relying on movement callbacks. Standing still
    // should work, and an unattended field of sand shouldn't need any tickers.
    static void tick(ServerPlayer player) {
        if (player.tickCount % 5 != 0 || !player.onGround() || player.isCreative() || player.isSpectator()
                || SoulWastes.ghost(player) || PhaseEffect.protectedFeet(player) || !player.isAlive()) return;
        var level = player.level();
        var pos = player.getOnPos();
        if (level.getBlockState(pos).is(SoulBlocks.SAND) && level.getBlockEntity(pos) instanceof Store store)
            store.deposit(player);
    }

    static final class Store extends BlockEntity {
        private int points;
        Store(BlockPos pos, BlockState state) { super(SoulBlocks.SAND_TYPE, pos, state); }

        int points() { return points; }

        void deposit(ServerPlayer player) {
            if (points >= CAPACITY || !(level instanceof ServerLevel server)) return;
            // totalExperience is unreliable after enchanting or /experience set.
            int available = player.experienceLevel > 0 ? 4
                    : Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
            int amount = Math.min(Math.min(4, available), CAPACITY - points);
            if (amount <= 0) return;
            player.giveExperiencePoints(-amount);
            points += amount;
            setChanged();
            int stage = points == CAPACITY ? 5 : 1 + points * 4 / CAPACITY;
            if (stage != getBlockState().getValue(CHARGE)) {
                server.setBlock(worldPosition, getBlockState().setValue(CHARGE, stage), UPDATE_ALL);
                server.playSound(null, worldPosition, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.5f, 0.5f + stage * 0.15f);
            }
        }

        @Override protected void saveAdditional(ValueOutput out) {
            super.saveAdditional(out);
            out.putInt("points", points);
        }

        @Override protected void loadAdditional(ValueInput in) {
            super.loadAdditional(in);
            points = Math.clamp(in.getIntOr("points", 0), 0, CAPACITY);
        }

        @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
            if (level instanceof ServerLevel server && points > 0) {
                int amount = points;
                points = 0;
                ExperienceOrb.award(server, net.minecraft.world.phys.Vec3.atCenterOf(worldPosition), amount);
            }
            super.preRemoveSideEffects(pos, state);
        }
    }
}
