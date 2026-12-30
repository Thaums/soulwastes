package dev.thaums.soulwastes;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

import static dev.thaums.soulwastes.SoulWastes.*;

final class Regalia {
    static final Item CLAW=item("regent_claw",new Item.Properties().fireResistant(),Item::new);
    static final Item MANTLE=item("regent_mantle",new Item.Properties().fireResistant().stacksTo(1)
            .component(DataComponents.EQUIPPABLE,Equippable.builder(EquipmentSlot.CHEST)
                    .setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID,id("regent"))).build()),Item::new);
    static final Item SEAL=item("regent_seal",new Item.Properties().fireResistant().stacksTo(1),Item::new);
    static final Item SCYTHE=item("regent_scythe",new Item.Properties().fireResistant()
            .sword(ToolMaterial.IRON,3,-2.4f).durability(768),SoulScythe::new);
    static final SoundEvent COMMAND=cue("command"), RAGE=cue("rage");

    private static SoundEvent cue(String name) {
        var key=id("entity.regent."+name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT,key,SoundEvent.createFixedRangeEvent(key,40));
    }
    static void register() {}

    static boolean mantled(LivingEntity wearer) {
        return wearer.getItemBySlot(EquipmentSlot.CHEST).is(MANTLE);
    }

    static void pacify(ServerPlayer p,Ripper r,InteractionHand hand) {
        var seal=p.getItemInHand(hand);
        if (p.isSpectator() || !r.isAlive() || r.isNoAi() || p.distanceToSqr(r)>25 ||
                !p.hasLineOfSight(r) || p.getCooldowns().isOnCooldown(seal)) return;
        r.pacify(240);
        p.getCooldowns().addCooldown(seal,600);
        r.playSound(RipperSounds.Cue.WHEEZE.sound,1,0.65f);
        Spirits.burst(r);
    }
}
