package dev.thaums.soulwastes;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import static dev.thaums.soulwastes.SoulWastes.*;

public final class SoulClient implements ClientModInitializer {
    private static final String[] HEART = {".##.##.", "#######", "#######", "#######", ".#####.", "..###..", "...#..."};
    private static final String[] GHOST = {"..###..", ".#####.", ".#.#.#.", ".#.#.#.", ".#####.", ".#####.", ".#.#.#."};

    private int previousForm = NORMAL;

    @Override
    public void onInitializeClient() {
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
