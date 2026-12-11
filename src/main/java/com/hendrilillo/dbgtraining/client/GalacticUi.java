package com.hendrilillo.dbgtraining.client;

import com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Drawing helpers that reuse Dragon Block Galactic's own UI kit (its gold frame, panels,
 * insets, palette and outlined titles), so the training screens look like part of the
 * base mod. The textures are the base mod's, loaded from its jar at runtime.
 */
final class GalacticUi {

    static final ResourceLocation PANEL = new ResourceLocation("dbgalactic", "textures/gui/sheet_panel.png");
    static final ResourceLocation CARD = new ResourceLocation("dbgalactic", "textures/gui/skill_card.png");
    static final ResourceLocation INSET = new ResourceLocation("dbgalactic", "textures/gui/creator/inset.png");

    static final ResourceLocation FRAME = new ResourceLocation("dbgalactic", "textures/gui/creator/frame_gold.png");
    static final ResourceLocation CREST = new ResourceLocation("dbgalactic", "textures/gui/creator/crest.png");

    // Dragon Block Galactic's palette (its GalacticTheme is package-private, so the values are mirrored here).
    static final int TEXT = 0xFFEFE6CE;
    static final int MUTED = 0xFFB0A283;
    static final int FAINT = 0xFF7E7060;
    static final int GOLD = 0xFFD4A94F;
    static final int GOLD_HI = 0xFFF4DA95;
    static final int GOLD_DEEP = 0xFF8A6A2E;
    static final int TEAL = 0xFF43E3D2;
    static final int INK = 0xFF140E06;
    static final int GOOD = 0xFF7FD08A;
    static final int BAD = 0xFFE8735F;

    static final int MUSCLE = 0xFFE06A5A;
    static final int FAT = 0xFFE8C46A;
    static final int ENDURANCE = 0xFF5FB8D8;
    static final int CARDIO = 0xFF7FD08A;
    static final int CONDITIONING = 0xFFB48CF0;

    private GalacticUi() { }

    static void frame(GuiGraphics g, int x, int y, int w, int h) {
        ScreenDraw.drawNine(g, FRAME, x, y, w, h, 8, 64);
    }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        ScreenDraw.drawNine(g, PANEL, x, y, w, h, 8, 32);
    }

    static void card(GuiGraphics g, int x, int y, int w, int h) {
        ScreenDraw.drawNine(g, CARD, x, y, w, h, 8, 32);
    }

    static void inset(GuiGraphics g, int x, int y, int w, int h) {
        ScreenDraw.drawNine(g, INSET, x, y, w, h, 4, 16);
    }

    static void hairline(GuiGraphics g, int x, int y, int w) {
        if (w <= 4) {
            return;
        }
        int steps = Math.max(2, w / 2);
        for (int i = 0; i < steps; ++i) {
            int sx = x + (int) ((long) i * w / steps);
            int ex = x + (int) ((long) (i + 1) * w / steps);
            if (ex <= sx) {
                continue;
            }
            float t = (i + 0.5f) / steps;
            float f = 1f - Math.abs(t * 2f - 1f);
            f = f * f * (3f - 2f * f);
            int a = (int) (f * 205f);
            if (a <= 2) {
                continue;
            }
            g.fill(sx, y, ex, y + 1, a << 24 | 0xB68C3C);
            g.fill(sx, y + 1, ex, y + 2, (int) (f * 80f) << 24 | 0x8A6A2E);
        }
        int cx = x + w / 2;
        g.fill(cx - 1, y, cx + 2, y + 1, GOLD_HI);
        g.fill(cx, y - 1, cx + 1, y + 2, GOLD);
    }

    static int alpha(int color, int a) {
        return ScreenDraw.withAlpha(color, a);
    }

    static int mix(int a, int b, float t) {
        return ScreenDraw.mix(a, b, t);
    }

    /** A filled bar in a gold-edged trough, with a lighter top edge like the base mod's HUD bars. */
    static void bar(GuiGraphics g, int x, int y, int w, int h, float frac, int color) {
        ScreenDraw.drawSteppedPlate(g, x, y, w, h, GOLD_DEEP, ScreenDraw.COL_TROUGH);
        float f = Math.max(0f, Math.min(1f, frac));
        int fw = Math.round((w - 2) * f);
        if (fw > 0) {
            g.fill(x + 1, y + 1, x + 1 + fw, y + h - 1, color);
            g.fill(x + 1, y + 1, x + 1 + fw, y + 2, mix(color, 0xFFFFFFFF, 0.35f));
            if (h > 4) {
                g.fill(x + 1, y + h - 2, x + 1 + fw, y + h - 1, mix(color, 0xFF000000, 0.3f));
            }
        }
    }

    /** Title text with a dark outline, the way the base mod draws its headings. */
    static void outlined(GuiGraphics g, Font font, Component text, int cx, int y, int color, float scale) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1f);
        String s = text.getString();
        int x = -font.width(s) / 2;
        g.drawString(font, s, x - 1, 0, INK, false);
        g.drawString(font, s, x + 1, 0, INK, false);
        g.drawString(font, s, x, -1, INK, false);
        g.drawString(font, s, x, 1, INK, false);
        g.drawString(font, s, x, 0, color, false);
        g.pose().popPose();
    }

    /** A small labelled pill, like the base mod's chips. */
    static int chip(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        int w = font.width(text) + 10;
        g.fill(x, y, x + w, y + 12, 0xD0100C14);
        g.renderOutline(x, y, w, 12, alpha(color, 150));
        g.drawString(font, text, x + 5, y + 2, color, false);
        return w;
    }

    static int chipWidth(Font font, Component text) {
        return font.width(text) + 10;
    }

    /** Label on the left, value on the right of a row. */
    static void row(GuiGraphics g, Font font, Component label, Component value, int x, int y, int w, int valueColor) {
        g.drawString(font, label, x, y, MUTED, false);
        g.drawString(font, value, x + w - font.width(value), y, valueColor, false);
    }
}
