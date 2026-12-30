package dev.thaums.soulwastes;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

import java.util.List;

final class SoulScythe extends Item {
    SoulScythe(Properties settings) { super(settings); }

    // The same persisted stack component drives the item model and extraction.
    static boolean charged(ServerPlayer p) {
        var stack=p.getMainHandItem();
        return stack.getItem() instanceof SoulScythe && charge(stack)>=capacity(stack);
    }

    private static int capacity(ItemStack stack) { return stack.is(Regalia.SCYTHE) ? 3 : 4; }

    static void spend(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        stack.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        p.playSound(SoundEvents.SOUL_ESCAPE, 1, 0.7f);
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer p) || p.getMainHandItem() != stack) return;
        int count = Math.min(capacity(stack), charge(stack) + 1);
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float)count), List.of(), List.of(), List.of()));
        target.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.5f + 0.32f * count);
    }

    private static int charge(ItemStack stack) {
        Float value = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY).getFloat(0);
        return value == null ? 0 : Math.clamp(value.intValue(), 0, 4);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return charge(stack) > 0 || super.isBarVisible(stack); }
    @Override public int getBarWidth(ItemStack stack) { return charge(stack) > 0 ? charge(stack) * 13 / capacity(stack) : super.getBarWidth(stack); }
    @Override public int getBarColor(ItemStack stack) { return charge(stack) > 0 ? 0xff2334 : super.getBarColor(stack); }
}
