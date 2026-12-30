package dev.thaums.soulwastes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.trading.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** A resident merchant. Its origin travels with it, even through a portal. */
final class Collector extends Ripper implements Merchant {
    private static final int RESTOCK_TICKS = 24000;
    private Player customer;
    private MerchantOffers stock;
    private long restockAt;
    private BlockPos den;

    Collector(EntityType<? extends Collector> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        if (!level.isClientSide()) {
            setItemSlot(EquipmentSlot.CHEST, new ItemStack(infested() ? Regalia.TATTERED : Regalia.TRAVELLER));
            setGuaranteedDrop(EquipmentSlot.CHEST);
        }
    }

    boolean infested() { return getType() == WastesMobs.INFESTED_COLLECTOR; }

    // Keep the physical bell stun and normal Ripper possession rules, but
    // noise, alarm orders and embodied targets never start a merchant hunt.
    @Override boolean hunts() { return infested() && level().getDifficulty() != Difficulty.PEACEFUL; }
    @Override boolean listening() { return false; }
    @Override void hear(BlockPos source, RipperAlarm.Kind kind, RipperAlarm.Group group) {}
    @Override public boolean isPreventingPlayerRest(ServerLevel level, Player player) { return prey == player; }

    @Override boolean sees(LivingEntity e) {
        if (!hunts() || e == null || !e.isAlive() || e.level() != level()) return false;
        if (e instanceof ServerPlayer player && !WastesMobs.prey(player)) return false;
        return (SoulWastes.ghost(e) || e instanceof LostSoul) && distanceToSqr(e) <= 24*24
                && (den == null || den.closerThan(e.blockPosition(), 26)) && hasLineOfSight(e);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (den == null || !den.closerThan(blockPosition(), 48)) den = blockPosition();
        super.customServerAiStep(level);
        if (customer != null && !stillValid(customer)) customer = null;
    }

    @Override void idle(ServerLevel level) {
        var stand = Vec3.atBottomCenterOf(den);
        if (customer == null && position().distanceToSqr(stand) > .35) {
            pose(IDLE);
            glide(stand, .18);
            return;
        }
        brake();
        var visitor = customer != null ? customer : level.getNearestPlayer(this, 9);
        if (visitor != null && hasLineOfSight(visitor)) {
            WastesMobs.face(this, visitor.position().subtract(position()));
            pose(DETECTED);
        } else pose(IDLE);
    }

    private boolean canTrade(Player p) {
        return isAlive() && !isRemoved() && !isNoAi() && !vulnerable() && prey == null
                && !p.isSpectator() && p.isAlive() && SoulWastes.hands(p) && p.level() == level()
                && p.isWithinEntityInteractionRange(this, 4);
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (customer != null || !canTrade(player)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer) {
            if (level().getGameTime() >= restockAt && stock != null) stock.forEach(MerchantOffer::resetUses);
            setTradingPlayer(player);
            openTradingScreen(player, getDisplayName(), 1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void setTradingPlayer(Player p) { customer = p; }
    @Override public Player getTradingPlayer() { return customer; }
    @Override public boolean stillValid(Player p) { return customer == p && canTrade(p); }
    @Override public boolean isClientSide() { return level().isClientSide(); }
    @Override public boolean showProgressBar() { return false; }
    @Override public boolean canRestock() { return true; }
    @Override public void overrideOffers(MerchantOffers offers) { stock = offers; }
    @Override public int getVillagerXp() { return 0; }
    @Override public void overrideXp(int xp) {}
    @Override public void notifyTradeUpdated(ItemStack stack) {}
    @Override public SoundEvent getNotifyTradeSound() {
        return infested() ? SoundEvents.SOUL_ESCAPE.value() : SoundEvents.AMETHYST_BLOCK_CHIME;
    }
    @Override public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        long now = level().getGameTime();
        if (restockAt <= now) restockAt = now + RESTOCK_TICKS;
    }

    @Override public MerchantOffers getOffers() {
        if (stock != null) return stock;
        stock = new MerchantOffers();
        if (infested()) {
            buy(LostSouls.Nature.NEUTRAL, 1, Items.GOLD_INGOT, 6, 8);
            buy(LostSouls.Nature.TIMID, 1, Items.EMERALD, 5, 8);
            buy(LostSouls.Nature.TEASING, 2, Items.DIAMOND, 1, 4);
            buy(LostSouls.Nature.ANGRY, 3, Items.NETHERITE_SCRAP, 1, 2);
            buy(LostSouls.Nature.KIND, 3, Items.ENCHANTED_GOLDEN_APPLE, 1, 1);
        } else {
            sell(5, new ItemCost(Items.WHEAT, 12), SoulWastes.FRUIT, 3, 6);
            sell(8, new ItemCost(Items.HONEY_BOTTLE), PhaseEffect.PASTE, 2, 5);
            sell(12, new ItemCost(Items.GOLD_INGOT, 3), Items.BLAZE_ROD, 2, 4);
            sell(16, new ItemCost(Items.AMETHYST_SHARD, 8), WastesMobs.CLAW, 1, 3);
            sell(22, new ItemCost(Items.DIAMOND, 2), SoulWastes.SCYTHE, 1, 2);
            sell(28, new ItemCost(Items.GOLDEN_APPLE), SoulWastes.AMULET, 1, 1);
            sell(40, new ItemCost(Items.DIAMOND, 5), Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1, 1);
        }
        return stock;
    }

    private void buy(LostSouls.Nature nature, int cost, Item reward, int count, int uses) {
        stock.add(new MerchantOffer(new ItemCost(LostSouls.bottles.get(nature), cost),
                new ItemStack(reward, count), uses, 0, 0));
    }

    private void sell(int emeralds, ItemCost goods, Item reward, int count, int uses) {
        stock.add(new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), Optional.of(goods),
                new ItemStack(reward, count), uses, 0, 0));
    }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (den != null) out.store("Den", BlockPos.CODEC, den);
        if (stock != null) out.store("Offers", MerchantOffers.CODEC, stock);
        out.putLong("RestockAt", restockAt);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        den = in.read("Den", BlockPos.CODEC).orElse(null);
        stock = in.read("Offers", MerchantOffers.CODEC).orElse(null);
        restockAt = in.getLongOr("RestockAt", 0);
    }
}
