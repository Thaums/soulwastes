package dev.thaums.soulwastes;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.Collections;
import java.util.function.Predicate;

import static dev.thaums.soulwastes.SoulWastes.*;

/** Short lived view of one host's hands and pack. A mannequin has display
 * copies, so every change must go through its owner's saved inventory. */
final class HostKit {
    private final LivingEntity host;
    private final ServerPlayer owner;
    private final int main;
    private final NonNullList<ItemStack> items=NonNullList.withSize(
            Inventory.INVENTORY_SIZE+Inventory.EQUIPMENT_SLOT_MAPPING.size(),ItemStack.EMPTY);

    HostKit(LivingEntity host) {
        this.host=host;
        owner=Spirits.owner(host);
        if (owner!=null) {
            var home=BodyStore.get(owner,Spirits.of(owner).origin);
            main=home.slot();
            home.pack().orElseThrow().copyInto(items);
        } else {
            main=host.getAttachedOrElse(SELECTED,0);
            var cargo=host.getAttached(CARGO);
            if (cargo!=null) cargo.copyInto(items);
            items.set(main,host.getMainHandItem().copy());
            items.set(Inventory.SLOT_OFFHAND,host.getOffhandItem().copy());
        }
    }

    void save() {
        if (owner!=null) {
            var key=Spirits.of(owner).origin;
            var home=BodyStore.get(owner,key).update(host,ItemContainerContents.fromItems(items));
            BodyStore.put(owner,key,home);
            Possessions.display(host,home);
        } else {
            host.setItemSlot(EquipmentSlot.MAINHAND,items.set(main,ItemStack.EMPTY));
            host.setItemSlot(EquipmentSlot.OFFHAND,items.set(Inventory.SLOT_OFFHAND,ItemStack.EMPTY));
            if (items.stream().allMatch(ItemStack::isEmpty)) host.removeAttached(CARGO);
            else host.setAttached(CARGO,ItemContainerContents.fromItems(items));
        }
    }

    private int find(Predicate<ItemStack> test) {
        if (test.test(weapon())) return main;
        if (test.test(items.get(Inventory.SLOT_OFFHAND))) return Inventory.SLOT_OFFHAND;
        for (int i=0;i<Inventory.INVENTORY_SIZE;i++) if (test.test(items.get(i))) return i;
        return -1;
    }

    ItemStack weapon() { return items.get(main); }

    ItemStack arrow() {
        int i=find(stack->stack.is(ItemTags.ARROWS));
        if (i>=0) return items.get(i);
        // Vanilla archers ordinarily carry their ammunition implicitly.
        return host.typeHolder().is(EntityTypeTags.SKELETONS) || host.getType()==EntityTypes.PILLAGER
                ? new ItemStack(Items.ARROW) : ItemStack.EMPTY;
    }

    boolean equip(boolean preferRanged) {
        boolean ammo=!arrow().isEmpty();
        int ranged=find(s -> s.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(s)
                || ammo && (s.getItem() instanceof BowItem || s.getItem() instanceof CrossbowItem));
        int melee=find(s -> s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) ||
                s.is(Items.TRIDENT) || s.is(Items.MACE) || s.getItem() instanceof SoulScythe);
        int slot=ranged>=0 && (preferRanged || melee<0) ? ranged : melee;
        if (slot>=0 && slot!=main) {
            Collections.swap(items,slot,main);
            save();
        }
        return slot>=0 && slot==ranged;
    }

    boolean recover() {
        boolean undead=host.typeHolder().is(EntityTypeTags.UNDEAD);
        int slot=find(s->{
            if (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE)) return true;
            if (!s.is(Items.POTION)) return false;
            var potion=s.getOrDefault(DataComponents.POTION_CONTENTS,PotionContents.EMPTY);
            return undead ? potion.is(Potions.HARMING) || potion.is(Potions.STRONG_HARMING)
                    : potion.is(Potions.HEALING) || potion.is(Potions.STRONG_HEALING) || potion.is(Potions.REGENERATION);
        });
        if (slot<0) return false;
        var stack=items.get(slot);
        items.set(slot,stack.finishUsingItem(host.level(),host));
        save();
        return true;
    }
}
