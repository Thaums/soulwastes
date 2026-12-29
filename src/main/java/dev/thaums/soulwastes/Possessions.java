package dev.thaums.soulwastes;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.world.entity.Mob;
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

    static void display(LivingEntity body, BodyStore home) {
        var items = NonNullList.withSize(Inventory.INVENTORY_SIZE + Inventory.EQUIPMENT_SLOT_MAPPING.size(), ItemStack.EMPTY);
        home.pack().orElseThrow().copyInto(items);
        body.setItemSlot(EquipmentSlot.MAINHAND, items.get(home.slot()).copy());
        Inventory.EQUIPMENT_SLOT_MAPPING.forEach((Integer index, EquipmentSlot slot) ->
                body.setItemSlot(slot, items.get(index).copy()));
    }

    static void select(ServerPlayer p, int slot) {
        if (p.getInventory().getSelectedSlot() == slot) return;
        p.getInventory().setSelectedSlot(slot);
        p.connection.send(new ClientboundSetHeldSlotPacket(slot));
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

    // Gear and villager storage remain vanilla slots on a vacant host.
    // The remaining stacks travel on the host in a persistent attachment.
    static void borrow(ServerPlayer p, LivingEntity host) {
        if (!usesHostGear(p)) return;
        var inv = p.getInventory();
        select(p, host.getAttachedOrElse(SELECTED, inv.getSelectedSlot()));
        host.removeAttached(SELECTED);
        give(p, host.removeAttached(CARGO));
        for (var slot : GEAR) {
            var item = host.getItemBySlot(slot);
            if (item.isEmpty()) continue;
            host.setItemSlot(slot, ItemStack.EMPTY);
            p.setItemSlot(slot, item);
        }
        if (host instanceof Villager villager) {
            var store = villager.getInventory();
            for (int i = 0; i < store.getContainerSize(); i++) {
                int index = storageSlot(i, inv.getSelectedSlot());
                inv.setItem(index, store.removeItemNoUpdate(i));
            }
        }
        p.inventoryMenu.broadcastFullState();
    }

    private static int storageSlot(int i, int handSlot) {
        return i >= handSlot ? i + 1 : i;
    }

    static void relinquish(ServerPlayer p, LivingEntity host) {
        p.stopUsingItem();
        p.closeContainer();
        if (!usesHostGear(p)) return;
        var inv = p.getInventory();
        int selected = inv.getSelectedSlot();
        host.setAttached(SELECTED, selected);
        for (var slot : GEAR) {
            var item = p.getItemBySlot(slot);
            p.setItemSlot(slot, ItemStack.EMPTY);
            host.setItemSlot(slot, item);
            if (host instanceof Mob mob && !item.isEmpty()) mob.setGuaranteedDrop(slot);
        }
        if (host instanceof Villager v) {
            var store = v.getInventory();
            for (int i = 0; i < store.getContainerSize(); ++i)
                store.setItem(i, inv.removeItemNoUpdate(storageSlot(i, selected)));
        }
        if (host instanceof Mob mob) mob.setPersistenceRequired();
        var cargo = take(p);
        if (cargo.nonEmptyItemCopyStream().findAny().isPresent()) host.setAttached(CARGO, cargo);
    }

    static void dropCargo(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        var cargo = e.removeAttached(CARGO);
        if (cargo != null) drop(level, cargo, e.position());
    }

    static void drop(ServerLevel level, ItemContainerContents pack, Vec3 point) {
        pack.nonEmptyItemCopyStream()
                .filter(s -> !EnchantmentHelper.has(s, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
                .forEach(s -> spill(level, s, point));
    }

    static void death(ServerPlayer p, ServerLevel level, Vec3 point, boolean casing, ItemContainerContents pack) {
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
            for (var stack : drops) spill(level, stack, point);
        } else {
            ItemStack shell = new ItemStack(CASING);
            shell.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(drops));
            spill(level, shell, point);
        }
    }

    static void spill(ServerPlayer p, ItemStack stack, Vec3 point) {
        spill(p.level(), stack, point);
    }

    static void spill(ServerLevel level, ItemStack stack, Vec3 point) {
        if (stack.isEmpty()) return;
        var item = new ItemEntity(level, point.x, point.y + 0.4, point.z, stack);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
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
