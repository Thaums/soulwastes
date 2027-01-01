package dev.thaums.soulwastes;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.client.Minecraft;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static dev.thaums.soulwastes.SoulWastes.*;

public final class SoulClient implements ClientModInitializer {
    private static final String[] HEART = {".##.##.", "#######", "#######", "#######", ".#####.", "..###..", "...#..."};
    private static final String[] GHOST = {"..###..", ".#####.", ".#.#.#.", ".#.#.#.", ".#####.", ".#####.", ".#.#.#."};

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
                    if (r.getType()==WastesMobs.RIPPER && Regalia.Robe.worn(p)==Regalia.Robe.NOBLE) NobleJewelry.tick(p,r);
                } else if (GhoulClimb.possessed(p) && model(p) instanceof SpoulGhoul ghoul) {
                    ghoul.pilotClimb(p);
                }
            ClawSwish.tick(level);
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
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, id("aura"), SoulClient::aura);
        HudElementRegistry.replaceElement(VanillaHudElements.HEALTH_BAR, vanilla -> new HudElement() {
            @Override public void update(DeltaTracker delta) { vanilla.update(delta); }
            @Override public void extractRenderState(GuiGraphicsExtractor g) {
                var p = Minecraft.getInstance().player;
                if (p == null || !ghost(p)) {
                    vanilla.extractRenderState(g);
                    return;
                }
                int color = color(p.getAttachedOrElse(FLASH, 0));
                int hearts = Math.clamp((int)Math.ceil(p.getMaxHealth() / 2), 1, 50);
                int x = g.guiWidth() / 2 - 91, y = g.guiHeight() - 38;
                for (int i = 0; i < hearts; i++)
                    stamp(g, HEART, x + (i % 10) * 8, y - i / 10 * 9, p.getHealth() - i * 2, color);
                int meter = p.getAttachedOrElse(METER, 100);
                for (int i = 0; i < 10; i++)
                    stamp(g, GHOST, x + i * 8, y - ((hearts + 9) / 10) * 9 - 2, meter / 5f - i * 2,
                            meter <= 20 ? 0xffff7456 : 0xff99faff);
            }
        });
    }

    private static int color(int flash) {
        return switch (flash) {
            case 1 -> 0xffff3945;
            case 2 -> 0xffffffff;
            default -> 0xff38bcff;
        };
    }

    private static void stamp(GuiGraphicsExtractor g, String[] sprite, int x, int y, float fill, int color) {
        int pixels = Math.clamp((int)Math.ceil(fill * 3.5f), 0, 7);
        for (int row = 0; row < 7; row++) {
            for (int col = 0; col < 7; col++) {
                if (sprite[row].charAt(col) == '.') continue;
                int px = x + col, py = y + row;
                g.fill(px, py + 1, px + 1, py + 2, 0xff051125);
                g.fill(px, py, px + 1, py + 1, col >= pixels ? 0xff20374e :
                        row == 1 && col == 1 ? 0xffffffff : color);
            }
        }
    }

    private static void aura(GuiGraphicsExtractor g) {
        var p = Minecraft.getInstance().player;
        if (p == null || form(p) == NORMAL) return;
        int flash = p.getAttachedOrElse(FLASH, 0);
        if (!ghost(p) && flash == 0) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int rgb = color(flash) & 0xffffff;
        int extent = Math.min(48, h / 5);
        for (int i = 0; i < extent; ++i) {
            float t = 1 - (float)i / extent;
            int c = ((int)((flash == 0 ? 106 : 178) * t * t) << 24) | rgb;
            g.fill(i, i, w - i, i + 1, c);
            g.fill(i, h - i - 1, w - i, h - i, c);
            g.fill(i, i + 1, i + 1, h - i - 1, c);
            g.fill(w - i - 1, i + 1, w - i, h - i - 1, c);
        }
    }
}
