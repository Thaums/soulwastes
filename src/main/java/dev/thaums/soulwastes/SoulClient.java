package dev.thaums.soulwastes;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.blaze3d.platform.InputConstants;

import static dev.thaums.soulwastes.SoulWastes.*;

public final class SoulClient implements ClientModInitializer {
    public static final KeyMapping LEAVE = new KeyMapping("key.soulwastes.leave", InputConstants.KEY_V, KeyMapping.Category.MISC);
    public static final KeyMapping RIP = new KeyMapping("key.soulwastes.rip", InputConstants.KEY_R, KeyMapping.Category.MISC);
    private record Model(LivingEntity entity, CompoundTag look) {}
    private static final AttachmentType<Model> MODEL = AttachmentRegistry.create(id("client_model"));

    public static LivingEntity model(Player player) {
        var type = player.getAttached(HOST);
        var look = player.getAttached(LOOK);
        if (type == null || look == null) return null;
        var cached = player.getAttached(MODEL);
        if (cached != null && cached.entity.getType() == type && cached.entity.level() == player.level()
                && cached.look == look) return cached.entity;
        if (!(type.create(player.level(), EntitySpawnReason.LOAD) instanceof LivingEntity model)) return null;
        // Item renderers use the entity ID as a stable model seed.
        model.setId(player.getId());
        if (!look.isEmpty()) model.load(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), look));
        player.setAttached(MODEL, new Model(model, look));
        return model;
    }

    private int previousForm = NORMAL;

    @Override
    public void onInitializeClient() {
        EctoplasmMote.register();
        RuinHardware.register();
        WastesArmorModel.register();
        KeyMappingHelper.registerKeyMapping(LEAVE);
        KeyMappingHelper.registerKeyMapping(RIP);
        // A possessed mob is only a render proxy. Feed it the pilot's real
        // movement once per world tick, even in first person or off camera.
        ClientTickEvents.END_LEVEL_TICK.register(level -> {
            for (var p : level.players())
                if (claws(p) && model(p) instanceof Ripper r) {
                    r.flight.tickPilot(p.position(), p.getYRot());
                    ClawSwish.pilot(p,r);
                    if (p.hasAttached(WastesMobs.FEEDING)) EctoplasmMote.breath(p,r);
                    if (r.getType()==WastesMobs.RIPPER && Regalia.Robe.worn(p)==Regalia.Robe.NOBLE) NobleJewelry.tick(p,r);
                } else if (GhoulClimb.possessed(p) && model(p) instanceof SpoulGhoul ghoul) {
                    ghoul.pilotClimb(p);
                }
            ClawSwish.tick(level);
            EctoplasmMote.tickHunters(level);
            NobleJewelry.tick(level);
            BottleWisps.tick(level);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (LEAVE.consumeClick()) {
                if (mc.player != null && mc.player.hasAttached(HOST))
                    ClientPlayNetworking.send(HostAction.LEAVE);
            }
            while (RIP.consumeClick()) {
                if (mc.player != null && claws(mc.player) && mc.gui.screen() == null)
                    ClientPlayNetworking.send(HostAction.RIP);
            }
        });
        // A held use key must not immediately reclaim the body under the crosshair.
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            int current = mc.player == null ? NORMAL : form(mc.player);
            if (current != previousForm && current == FREE) mc.options.keyUse.setDown(false);
            previousForm = current;
        });
        SpiritHud.register();
    }
}
