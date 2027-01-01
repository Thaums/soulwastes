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
    static final Item RIPPER_CLOAK = robe("ripper_cloak", "ripper_cloak");
    static final Item NOBLE_CLOAK = robe("noble_ripper_cloak", "noble_ripper_cloak");
    static final Item MANTLE = robe("regent_mantle", "regent");
    static final Item TRAVELLER = robe("travellers_robe", "travellers_robe");
    static final Item TATTERED = robe("tattered_robe", "tattered_robe");

    static final Item QUEEN_MANTLE = robe("queens_mantle", "queens_mantle");
    static final Item QUEEN_CROWN = apparel("queens_crown", "queens_crown", EquipmentSlot.HEAD);

    private static Item robe(String name, String texture) {
        return apparel(name,texture,EquipmentSlot.CHEST);
    }

    private static Item apparel(String name,String texture,EquipmentSlot slot) {
        return item(name, new Item.Properties().fireResistant().stacksTo(1)
                .component(DataComponents.EQUIPPABLE, Equippable.builder(slot)
                        .setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID,id(texture))).build()),Item::new);
    }

    enum Robe {
        NONE, MANTLE, TRAVELLER, TATTERED, RIPPER, NOBLE;
        static Robe worn(LivingEntity wearer) {
            var stack = wearer.getItemBySlot(EquipmentSlot.CHEST);
            if (stack.is(Regalia.RIPPER_CLOAK)) return RIPPER;
            if (stack.is(Regalia.NOBLE_CLOAK)) return NOBLE;
            if (stack.is(Regalia.MANTLE)) return MANTLE;
            if (stack.is(Regalia.TRAVELLER)) return TRAVELLER;
            if (stack.is(Regalia.TATTERED)) return TATTERED;
            return NONE;
        }
    }

    static final Item SEAL=item("regent_seal",new Item.Properties().fireResistant().stacksTo(1),Item::new);
    static final Item SCYTHE=item("regent_scythe",new Item.Properties().fireResistant()
            .sword(ToolMaterial.IRON,3,-2.4f).durability(768),SoulScythe::new);
    static final SoundEvent SCREECH=Registry.register(BuiltInRegistries.SOUND_EVENT,id("entity.ripper_queen.screech"),
            SoundEvent.createFixedRangeEvent(id("entity.ripper_queen.screech"),156));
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
        r.playSound(RipperSounds.Cue.WHEEZE.sound,1,0.65f * r.callPitch());
        Spirits.burst(r);
    }
}
