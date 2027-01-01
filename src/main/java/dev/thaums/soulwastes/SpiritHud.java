package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import static dev.thaums.soulwastes.SoulWastes.*;

final class SpiritHud {
    private static final Identifier ICONS = id("textures/gui/spirit_hud.png");
    private static final Identifier VIGNETTE = id("textures/gui/spirit_vignette.png");
    private static final HudElement HIDDEN = g -> {};

    static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, id("aura"), SpiritHud::aura);
        inSpirit(VanillaHudElements.HEALTH_BAR, HIDDEN);
        inSpirit(VanillaHudElements.FOOD_BAR, HIDDEN);
        inSpirit(VanillaHudElements.ARMOR_BAR, HIDDEN);
        inSpirit(VanillaHudElements.AIR_BAR, HIDDEN);
        inSpirit(VanillaHudElements.MOUNT_HEALTH, HIDDEN);
        inSpirit(VanillaHudElements.HELD_ITEM_TOOLTIP, HIDDEN);
        inSpirit(VanillaHudElements.HOTBAR, SpiritHud::meters);

        inSpirit(VanillaHudElements.INFO_BAR, HIDDEN);
        inSpirit(VanillaHudElements.EXPERIENCE_LEVEL, HIDDEN);
        inSpirit(VanillaHudElements.INFO_BAR_FOREGROUND, HIDDEN);
    }

    private static void inSpirit(Identifier layer, HudElement replacement) {
        HudElementRegistry.replaceElement(layer, vanilla -> new HudElement() {
            @Override public void update(DeltaTracker delta) { vanilla.update(delta); }

            @Override public void extractRenderState(GuiGraphicsExtractor g) {
                var p = Minecraft.getInstance().player;
                (p != null && ghost(p) ? replacement : vanilla).extractRenderState(g);
            }
        });
    }

    private static void meters(GuiGraphicsExtractor g) {
        var p = Minecraft.getInstance().player;
        int center = g.guiWidth() / 2, y = g.guiHeight() - 39;
        int flash = p.getAttachedOrElse(FLASH, 0);
        int health = (int)Math.ceil(p.getHealth());
        int hearts = Math.clamp((int)Math.ceil(p.getMaxHealth() / 2), 1, 50);
        for (int i = 0; i < hearts; i++) {
            icon(g, center - 91 + i % 10 * 8, y - i / 10 * 10, flash == 0 ? 0 : 9,
                    health - i * 2, flash == 1 ? 0xffff3945 : 0xffffffff);
        }

        int meter = Math.clamp(p.getAttachedOrElse(METER, 100), 0, 100);
        int halfGhosts = (meter + 4) / 5;
        for (int i = 0; i < 10; i++) {
            icon(g, center + 91 - 9 - i * 8, y, 18, halfGhosts - i * 2,
                    meter <= 20 ? 0xffff826a : 0xffffffff);
        }
    }

    // Rows are cyan hearts, flash hearts and preservation. Columns are full, half and empty.
    private static void icon(GuiGraphicsExtractor g, int x, int y, int v, int points, int tint) {
        int u = (2 - Math.clamp(points, 0, 2)) * 9;
        g.blit(GuiPipeline.TEXTURED, ICONS, x, y, u, v, 9, 9, 32, 32, tint);
    }

    private static void aura(GuiGraphicsExtractor g) {
        Player p = Minecraft.getInstance().player;
        if (p == null || form(p) == NORMAL) return;
        int flash = p.getAttachedOrElse(FLASH, 0);
        if (!ghost(p) && flash == 0) return;
        int tint = switch (flash) {
            case 1 -> 0xbcff3945;
            case 2 -> 0xbcffffff;
            default -> 0xff32506b;
        };
        g.blit(GuiPipeline.TEXTURED, VIGNETTE, 0, 0, 0, 0, g.guiWidth(), g.guiHeight(),
                512, 288, 512, 288, tint);
    }
}
