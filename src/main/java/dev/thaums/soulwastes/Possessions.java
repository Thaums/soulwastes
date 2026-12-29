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

    static void borrow(ServerPlayer p, LivingEntity host, ServerPlayer owner) {
        if (owner != null) {
            give(p, owner.removeAttached(PACK));
        } else if (host instanceof Villager v) {
            var store = v.getInventory();
            for (int i = 0; i < store.getContainerSize(); i++) p.getInventory().setItem(i, store.removeItemNoUpdate(i));
        } else if (form(p) == ZOMBIE) {
            for (var slot : GEAR) {
                p.setItemSlot(slot, host.getItemBySlot(slot));
                host.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    static void relinquish(ServerPlayer p, LivingEntity host, ServerPlayer owner) {
        p.closeContainer();
        p.stopUsingItem();
        if (owner != null) {
            display(host, p);
            owner.setAttached(PACK, take(p));
            return;
        }
        if (host instanceof Villager v) {
            var store = v.getInventory();
            for (int i = 0; i < store.getContainerSize(); ++i) store.setItem(i, p.getInventory().removeItemNoUpdate(i));
        } else if (form(p) == ZOMBIE) {
            for (var slot : GEAR) {
                ItemStack previous = host.getItemBySlot(slot);
                if (!previous.isEmpty()) spill(p, previous, host.position());
                host.setItemSlot(slot, p.getItemBySlot(slot));
                p.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        spillOverflow(p, 0);
    }

    static void spillOverflow(ServerPlayer p, int keep) {
        Inventory inv = p.getInventory();
        for (int i = form(p) == ZOMBIE ? 0 : keep; i < inv.getContainerSize(); ++i) {
            if (form(p) == ZOMBIE && keep > 0 && (i == inv.getSelectedSlot() || i >= Inventory.INVENTORY_SIZE)) continue;
            if (!inv.getItem(i).isEmpty()) spill(p, inv.removeItemNoUpdate(i), p.position());
        }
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
