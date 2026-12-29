package dev.thaums.soulwastes;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import static dev.thaums.soulwastes.SoulWastes.*;

final class Possessions {
    // The mannequin only wears display copies. Each real inventory has one holder,
    // either a saved pack on its owner, or the player currently controlling that body.
    static final EquipmentSlot[] GEAR = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    static void display(LivingEntity body, Player source) {
        for (var slot : GEAR) {
            var item = source.getItemBySlot(slot);
            if (!ItemStack.matches(item, body.getItemBySlot(slot))) body.setItemSlot(slot, item.copy());
        }
    }

    static ItemContainerContents take(ServerPlayer p) {
        p.stopUsingItem();
        p.closeContainer();
        Inventory inv = p.getInventory();
        var items = NonNullList.withSize(inv.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < items.size(); ++i) items.set(i, inv.removeItemNoUpdate(i));
        p.inventoryMenu.broadcastFullState();
        return ItemContainerContents.fromItems(items);
    }

    static void give(ServerPlayer p, ItemContainerContents pack) {
        if (pack == null) return;
        Inventory inv = p.getInventory();
        var items = NonNullList.withSize(inv.getContainerSize(), ItemStack.EMPTY);
        pack.copyInto(items);
        for (int i = 0; i < items.size(); ++i) {
            if (items.get(i).isEmpty()) continue;
            if (!inv.getItem(i).isEmpty()) spill(p, inv.removeItemNoUpdate(i), p.position());
            inv.setItem(i, items.get(i));
        }
        p.inventoryMenu.broadcastFullState();
    }

    // Reserve the host's original hotbar slot for the whole session. Scrolling
    // away must never drop the weapon or return a different stack on exit.
    static int borrow(ServerPlayer p, LivingEntity host, ServerPlayer owner) {
        if (owner != null) {
            give(p, owner.removeAttached(PACK));
            return -1;
        }
        if (!usesHostGear(p)) return -1;
        var inv = p.getInventory();
        int handSlot = host instanceof Villager && host.getMainHandItem().isEmpty() ? -1 : inv.getSelectedSlot();
        for (var slot : GEAR) {
            var item = host.getItemBySlot(slot);
            if (item.isEmpty()) continue;
            host.setItemSlot(slot, ItemStack.EMPTY);
            p.setItemSlot(slot, item);
        }
        if (host instanceof Villager villager) {
            var store = villager.getInventory();
            for (int i = 0; i < store.getContainerSize(); i++)
                inv.setItem(storageSlot(i, handSlot), store.removeItemNoUpdate(i));
        }
        host.setAttached(WEARER, p.getId());
        p.inventoryMenu.broadcastFullState();
        return handSlot;
    }

    private static int storageSlot(int i, int handSlot) {
        return handSlot >= 0 && i >= handSlot ? i + 1 : i;
    }

    static void limitInventory(ServerPlayer p, LivingEntity host, int handSlot) {
        Inventory inv = p.getInventory();
        int storage = host instanceof Villager v ? v.getInventory().getContainerSize() : 0;
        int end = storageSlot(storage, handSlot);
        for (int i = end; i < Inventory.INVENTORY_SIZE; ++i) {
            if (i == handSlot || inv.getItem(i).isEmpty()) continue;
            // Vanilla may put a pickup into slot zero even if we entered on slot eight.
            var item = inv.removeItemNoUpdate(i);
            if (handSlot >= 0 && inv.getItem(handSlot).isEmpty()) inv.setItem(handSlot, item);
            else spill(p, item, p.position());
        }
    }

    static void relinquish(ServerPlayer p, LivingEntity host, ServerPlayer owner, int handSlot) {
        p.stopUsingItem();
        p.closeContainer();
        if (owner != null) {
            display(host, p);
            owner.setAttached(PACK, take(p));
            return;
        }
        Inventory inv = p.getInventory();
        if (usesHostGear(p)) {
            host.removeAttached(WEARER);
            if (host instanceof Villager v) {
                var store = v.getInventory();
                for (int i = 0; i < store.getContainerSize(); ++i)
                    store.setItem(i, inv.removeItemNoUpdate(storageSlot(i, handSlot)));
            }
            for (var slot : GEAR) {
                if (slot == EquipmentSlot.MAINHAND && handSlot < 0) continue;
                ItemStack item;
                if (slot == EquipmentSlot.MAINHAND) item = inv.removeItemNoUpdate(handSlot);
                else {
                    item = p.getItemBySlot(slot);
                    p.setItemSlot(slot, ItemStack.EMPTY);
                }
                if (item.isEmpty()) continue;
                if (!host.isAlive()) {
                    spill(p, item, p.position());
                    continue;
                }
                var previous = host.getItemBySlot(slot);
                if (!previous.isEmpty()) spill(p, previous, host.position());
                host.setItemSlot(slot, item);
            }
        }
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (!inv.getItem(i).isEmpty()) spill(p, inv.removeItemNoUpdate(i), p.position());
        p.inventoryMenu.broadcastFullState();
    }

    static void death(ServerPlayer p, Vec3 point, boolean casing) {
        ItemContainerContents pack = p.removeAttached(PACK);
        if (pack == null) return;
        if (p.level().getGameRules().get(GameRules.KEEP_INVENTORY)) {
            give(p, pack);
            return;
        }
        var drops = pack.nonEmptyItemCopyStream()
                .filter(s -> !EnchantmentHelper.has(s, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
                .toList();
        if (drops.isEmpty()) return;
        if (!casing) {
            for (var stack : drops) spill(p, stack, point);
        } else {
            ItemStack shell = new ItemStack(CASING);
            shell.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(drops));
            spill(p, shell, point);
        }
    }

    static void spill(ServerPlayer p, ItemStack stack, Vec3 point) {
        if (stack.isEmpty()) return;
        var item = new ItemEntity(p.level(), point.x, point.y + 0.4, point.z, stack);
        item.setDefaultPickUpDelay();
        p.level().addFreshEntity(item);
    }

    static final class Casing extends Item {
        Casing(Properties properties) { super(properties); }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack shell = player.getItemInHand(hand);
            if (!shell.has(DataComponents.CONTAINER)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) {
                var contents = shell.remove(DataComponents.CONTAINER);
                p.setItemInHand(hand, ItemStack.EMPTY);
                contents.nonEmptyItemCopyStream().forEach(stack -> {
                    p.getInventory().add(stack);
                    if (!stack.isEmpty()) spill(p, stack, p.position());
                });
            }
            return InteractionResult.SUCCESS;
        }
    }
}
