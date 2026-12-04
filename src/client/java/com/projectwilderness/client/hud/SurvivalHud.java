package com.projectwilderness.client.hud;

import com.projectwilderness.WildernessMod;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Compact survival readout above the hunger bar (thirst, body temperature, energy, bleeding) plus
 * full-screen cues: frost creeping in when freezing, a heat shimmer tint when overheating,
 * darkened edges when exhausted and a pulsing red rim while bleeding.
 */
public final class SurvivalHud {
    private SurvivalHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register(SurvivalHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ClientSurvival.received || !WildernessMod.CONFIG.survival
                || mc.player.isCreative() || mc.player.isSpectator()) {
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        float time = mc.player.tickCount + delta.getGameTimeDeltaPartialTick(false);
        overlays(g, w, h, time);
        if (!WildernessMod.CONFIG.showSurvivalHud) {
            return;
        }
        Font font = mc.font;
        int right = w / 2 + 91;
        int y = h - 39 - 10 - (mc.player.getArmorValue() > 0 || mc.player.getAirSupply() < mc.player.getMaxAirSupply() ? 10 : 0) - 12;
        int barW = 40;
        int x = right - barW;
        if (WildernessMod.CONFIG.thirst) {
            bar(g, x, y, barW, ClientSurvival.thirst / 20f, 0xFF3A8EDC, 0xFF1B3550);
            label(g, font, x - 2, y - 2, "≈", 0xFF7FC3FF);
            y -= 7;
        }
        if (WildernessMod.CONFIG.temperature) {
            float t = Mth.clamp((ClientSurvival.bodyTemp - 33f) / 8f, 0f, 1f);
            int col = ClientSurvival.bodyTemp < 35.8f ? 0xFF7FD0FF : ClientSurvival.bodyTemp > 38.2f ? 0xFFFF7A3A : 0xFF9BE08A;
            bar(g, x, y, barW, t, col, 0xFF30302E);
            int mid = x + (int) (barW * ((37f - 33f) / 8f));
            g.fill(mid, y - 1, mid + 1, y + 4, 0xAAFFFFFF);
            label(g, font, x - 2, y - 2, "°", col);
            y -= 7;
        }
        if (WildernessMod.CONFIG.fatigue) {
            bar(g, x, y, barW, 1f - ClientSurvival.fatigue / 100f, 0xFFE6C850, 0xFF3A3320);
            label(g, font, x - 2, y - 2, "✦", 0xFFE6C850);
            y -= 7;
        }
        if (ClientSurvival.bleeding) {
            int a = (int) (180 + 75 * Mth.sin(time * 0.3f));
            g.drawString(font, Component.translatable("hud.wilderness.bleeding"), x - 18, y - 4, (a << 24) | 0xE03030, true);
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int w, float frac, int col, int bg) {
        g.fill(x - 1, y - 1, x + w + 1, y + 4, 0xC0000000);
        g.fill(x, y, x + w, y + 3, bg);
        g.fill(x, y, x + Math.round(w * Mth.clamp(frac, 0f, 1f)), y + 3, col);
    }

    private static void label(GuiGraphics g, Font font, int rightX, int y, String s, int col) {
        g.drawString(font, s, rightX - font.width(s), y, col, true);
    }

    private static void overlays(GuiGraphics g, int w, int h, float time) {
        float cold = Mth.clamp((35.8f - ClientSurvival.bodyTemp) / 2.0f, 0f, 1f);
        float hot = Mth.clamp((ClientSurvival.bodyTemp - 38.5f) / 2.0f, 0f, 1f);
        float tired = Mth.clamp((ClientSurvival.fatigue - 75f) / 25f, 0f, 1f);
        if (cold > 0) {
            vignette(g, w, h, 0xB0D8F0, cold * 0.55f);
        }
        if (hot > 0) {
            g.fill(0, 0, w, h, ((int) (hot * 40) << 24) | 0xFF8030);
        }
        if (tired > 0) {
            float pulse = 0.75f + 0.25f * Mth.sin(time * 0.05f);
            vignette(g, w, h, 0x000000, tired * 0.7f * pulse);
        }
        if (ClientSurvival.bleeding) {
            vignette(g, w, h, 0x900000, 0.25f + 0.15f * Mth.sin(time * 0.25f));
        }
    }

    /** Edge vignette built from nested translucent frames. */
    private static void vignette(GuiGraphics g, int w, int h, int rgb, float strength) {
        int steps = 12;
        int maxInset = Math.min(w, h) / 4;
        for (int i = 0; i < steps; i++) {
            float f = 1f - (float) i / steps;
            int a = (int) (strength * f * f * 60f);
            if (a <= 0) {
                continue;
            }
            int inset = maxInset * i / steps;
            int thick = maxInset / steps + 1;
            int c = (a << 24) | rgb;
            g.fill(inset, inset, w - inset, inset + thick, c);
            g.fill(inset, h - inset - thick, w - inset, h - inset, c);
            g.fill(inset, inset + thick, inset + thick, h - inset - thick, c);
            g.fill(w - inset - thick, inset + thick, w - inset, h - inset - thick, c);
        }
    }
}
