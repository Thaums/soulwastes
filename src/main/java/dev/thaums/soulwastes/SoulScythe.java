package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

import java.util.List;

final class SoulScythe extends Item {
    private record Combo(ItemStack weapon, int hits, int until) {}
    private static final AttachmentType<Combo> COMBO = AttachmentRegistry.create(SoulWastes.id("combo"));

    SoulScythe(Properties settings) { super(settings); }

    private static int hits(ServerPlayer p, ItemStack stack) {
        Combo c = p.getAttached(COMBO);
        return c != null && c.weapon == stack && c.until > p.tickCount ? c.hits : 0;
    }

    static boolean charged(ServerPlayer p) { return hits(p, p.getMainHandItem()) == 4; }

    static void spend(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        p.removeAttached(COMBO);
        stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        stack.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        p.playSound(SoundEvents.SOUL_ESCAPE, 1, 0.7f);
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer p) || p.getMainHandItem() != stack) return;
        int count = Math.min(4, hits(p, stack) + 1);
        p.setAttached(COMBO, new Combo(stack, count, p.tickCount + (count == 4 ? 100 : 50)));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float)count), List.of(), List.of(), List.of()));
        target.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.5f + 0.32f * count);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity user, EquipmentSlot slot) {
        if (user instanceof ServerPlayer p && stack.has(DataComponents.CUSTOM_MODEL_DATA) && hits(p, stack) == 0)
            stack.remove(DataComponents.CUSTOM_MODEL_DATA);
    }

    private int charge(ItemStack stack) {
        Float value = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY).getFloat(0);
        return value == null ? 0 : value.intValue();
    }

    @Override public boolean isBarVisible(ItemStack stack) { return charge(stack) > 0 || super.isBarVisible(stack); }
    @Override public int getBarWidth(ItemStack stack) { return charge(stack) > 0 ? charge(stack) * 13 / 4 : super.getBarWidth(stack); }
    @Override public int getBarColor(ItemStack stack) { return charge(stack) > 0 ? 0xff2334 : super.getBarColor(stack); }
}
