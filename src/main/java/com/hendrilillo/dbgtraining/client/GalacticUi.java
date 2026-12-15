package com.hendrilillo.dbgtraining.client;

import com.blockyfy.dbgalactic.client.hud.KiHudOverlay;
import com.blockyfy.dbgalactic.client.hud.QuestLine;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Drawing helpers in the style of Dragon Block Galactic 0.3's character sheet (the V menu): a
 * feathered smoke card instead of a framed panel, gold outlined headings, gold rules that fade to
 * the right, menu rows lit by a gold band, ring medals, and the HUD's own body / ki / stamina gauges.
 * Wherever the base mod exposes the drawing code publicly (QuestLine, KiHudOverlay) it
 * is called directly, so the look follows the base mod.
 */
final class GalacticUi {

    static final ResourceLocation CREST = new ResourceLocation("dbgalactic", "textures/gui/creator/crest.png");

    // The character sheet's palette.
    static final int TEXT = 0xFFEAE6DC;
    static final int MUTED = 0xFFB9B2A4;
    static final int FAINT = 0xFF8C8578;
    static final int SUB = 0xFFE9C98A;
    static final int GOLD = 0xFFF2C14E;
    static final int GOLD_HI = 0xFFFFE9A0;
    static final int GOLD_DEEP = 0xFF9A6418;
    static final int TEAL = 0xFF5FE0E0;
    static final int INK = 0xFF24182D;
    static final int SOCKET = 0x90403848;
    static final int GOOD = 0xFF7FD08A;
    static final int BAD = 0xFFD56B5A;
    static final int WARM = 0xFFFFB27A;
    static final int RELEASE = 0xFF9F8CFF;

    static final int BAND = 0x70F2C14E;
    static final int BAND_SOFT = 0x38F2C14E;
    static final int BAND_END = 0x00F2C14E;

    static final int MUSCLE = 0xFFE06A5A;
    static final int FAT = 0xFFF2C14E;
    static final int ENDURANCE = 0xFF5FB8D8;
    static final int CARDIO = 0xFF7FD08A;
    static final int CONDITIONING = 0xFFB48CF0;

    /** Rows of the base mod's HUD gauges. */
    static final int GAUGE_BODY = 0;
    static final int GAUGE_KI = 1;
    static final int GAUGE_STAMINA = 2;

    private GalacticUi() { }

    // ------------------------------------------------------------------ surfaces

    /** The sheet's card: dark smoke with feathered edges, no frame. */
    static void frame(GuiGraphics g, int x, int y, int w, int h) {
        g.flush();
        QuestLine.smokeCard(g, x, y, x + w, y + h, 26, 214);
        RenderSystem.enableBlend();
    }

    /** A lighter smoke card, for HUD strips over the world. */
    static void smoke(GuiGraphics g, int x, int y, int w, int h, int feather, int peak) {
        g.flush();
        QuestLine.smokeCard(g, x, y, x + w, y + h, feather, peak);
        RenderSystem.enableBlend();
    }

    /** A section inside the card: a faint darker well under a gold rule. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0x38000000);
        rule(g, x, y, x + w);
    }

    /** A card inside a section. */
    static void card(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0x30000000);
        g.fill(x, y, x + 1, y + h, alpha(GOLD, 90));
    }

    /** A sunken socket, like the sheet's bar troughs. */
    static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SOCKET);
    }

    /** The sheet's gold rule that fades out to the right. */
    static void rule(GuiGraphics g, int x0, int y, int x1) {
        g.flush();
        QuestLine.ruleFadingRight(g, x0, y, x1);
        RenderSystem.enableBlend();
    }

    static void hairline(GuiGraphics g, int x, int y, int w) {
        rule(g, x, y, x + w);
    }

    /** The gold band that lights a menu row, fading out to the right. */
    static void band(GuiGraphics g, int x0, int y0, int x1, int y1, boolean strong) {
        g.flush();
        int a = strong ? BAND : BAND_SOFT;
        gradientRight(g, x0, y0, x1, y1, a, BAND_END);
        RenderSystem.enableBlend();
    }

    // ------------------------------------------------------------------ medals

    /** A coloured ring medal, like the sheet's menu (skills, loadout). */
    static void medal(GuiGraphics g, int cx, int cy, int color) {
        QuestLine.ringMedal(g, cx, cy, color);
    }

    /** A larger gold-ringed socket with the base mod's crest in it, for screen headers. */
    static void crestMedal(GuiGraphics g, int cx, int cy) {
        QuestLine.ring(g, cx, cy, 11.5f, 13f, INK, INK);
        QuestLine.ring(g, cx, cy, 9.5f, 11.5f, GOLD, GOLD_DEEP);
        QuestLine.disc(g, cx, cy, 9.5f, 0xFF1C1826);
        RenderSystem.enableBlend();
        g.blit(CREST, cx - 8, cy - 8, 16, 16, 0f, 0f, 32, 32, 32, 32);
    }

    /** A gold ring around an item slot (16×16 at ix, iy). */
    static void itemMedal(GuiGraphics g, int ix, int iy) {
        int cx = ix + 8;
        int cy = iy + 8;
        QuestLine.ring(g, cx, cy, 10f, 11.4f, INK, INK);
        QuestLine.ring(g, cx, cy, 8.6f, 10f, GOLD, GOLD_DEEP);
        QuestLine.disc(g, cx, cy, 8.6f, 0xFF1C1826);
    }

    /** A small gold diamond (step markers and such). */
    static void gem(GuiGraphics g, float cx, float cy, boolean lit) {
        int x = Math.round(cx);
        int y = Math.round(cy);
        diamond(g, x, y, 4, INK);
        diamond(g, x, y, 3, lit ? GOLD_HI : GOLD);
        g.fill(x - 1, y - 2, x, y - 1, lit ? 0xFFFFFFFF : GOLD_HI);
    }

    static void diamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int span = r - Math.abs(i);
            g.fill(cx - span, cy + i, cx + span + 1, cy + i + 1, color);
        }
    }

    // ------------------------------------------------------------------ bars

    /** The base mod's own painted HUD gauge (body, ki or stamina), as the sheet draws its pools. */
    static void gauge(GuiGraphics g, int row, int x, int y, int w, int h, float frac) {
        KiHudOverlay.drawRowGauge(g, row, x, y, w, h, Math.max(0f, Math.min(1f, frac)));
        RenderSystem.enableBlend();
    }

    /** A bar drawn like the sheet's growth bar: ink edge, socket, lit top, dark foot, tenths ticks. */
    static void bar(GuiGraphics g, int x, int y, int w, int h, float frac, int color) {
        float f = Math.max(0f, Math.min(1f, frac));
        g.fill(x, y, x + w, y + h, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SOCKET);
        int fill = Math.round((w - 2) * f);
        if (fill > 0) {
            g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, color);
            g.fill(x + 1, y + 1, x + 1 + fill, y + 2, mix(color, 0xFFFFFFFF, 0.55f));
            if (h > 3) {
                g.fill(x + 1, y + h - 2, x + 1 + fill, y + h - 1, mix(color, 0xFF000000, 0.4f));
            }
        }
        if (w >= 40) {
            for (int i = 1; i < 10; i++) {
                int mx = x + 1 + (w - 2) * i / 10;
                g.fill(mx, y + 1, mx + 1, y + h - 1, 0x55000000);
            }
        }
    }

    // The base mod's ScreenDraw helpers changed between its versions, so these few are drawn here.

    /** A filled box whose colour runs from left to right. */
    private static void gradientRight(GuiGraphics g, int x0, int y0, int x1, int y1, int left, int right) {
        int w = x1 - x0;
        if (w <= 0) {
            return;
        }
        int step = Math.max(1, w / 48);
        for (int x = x0; x < x1; x += step) {
            g.fill(x, y0, Math.min(x1, x + step), y1, mix(left, right, (x - x0 + step * 0.5f) / w));
        }
    }

    /** A filled ellipse of radii rx, ry about (cx, cy). */
    static void fillEllipse(GuiGraphics g, int cx, int cy, int rx, int ry, int color) {
        if (rx <= 0 || ry <= 0) {
            return;
        }
        for (int dy = -ry; dy < ry; dy++) {
            double k = (dy + 0.5) / ry;
            int half = (int) Math.round(rx * Math.sqrt(Math.max(0.0, 1.0 - k * k)));
            if (half > 0) {
                g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
            }
        }
    }

    /** The outline of an ellipse, about `thick` pixels wide. */
    static void ellipse(GuiGraphics g, int cx, int cy, int rx, int ry, float thick, int color) {
        int t = Math.max(1, Math.round(thick));
        int steps = Math.max(24, (rx + ry) * 4);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps;
            int x = cx + (int) Math.round(Math.cos(a) * rx);
            int y = cy + (int) Math.round(Math.sin(a) * ry);
            g.fill(x - t / 2, y - t / 2, x - t / 2 + t, y - t / 2 + t, color);
        }
    }

    static int alpha(int color, int a) {
        return color & 0x00FFFFFF | (a & 0xFF) << 24;
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int ca = a >>> shift & 0xFF;
            int cb = b >>> shift & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    // ------------------------------------------------------------------ text

    /** Centred heading with the sheet's 8-way ink outline. */
    static void outlined(GuiGraphics g, Font font, Component text, int cx, int y, int color, float scale) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1f);
        QuestLine.outlined(g, font, text.getVisualOrderText(), -font.width(text) / 2, 0, color);
        g.pose().popPose();
    }

    /** Left-aligned outlined text at any scale. */
    static void outlinedAt(GuiGraphics g, Font font, Component text, int x, int y, int color, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        QuestLine.outlined(g, font, text.getVisualOrderText(), 0, 0, color);
        g.pose().popPose();
    }

    /** Left-aligned outlined text (HUD lines). Alpha in the colour also fades the outline. */
    static void outlinedLeft(GuiGraphics g, Font font, String s, int x, int y, int color) {
        int ink = (color >>> 24) << 24 | (INK & 0xFFFFFF);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    g.drawString(font, s, x + dx, y + dy, ink, false);
                }
            }
        }
        g.drawString(font, s, x, y, color, false);
    }

    /** The sheet's screen header: crest medal, big gold name, a warm sub line, and a rule under it. */
    static void header(GuiGraphics g, Font font, Component title, Component sub, int x, int y, int right) {
        crestMedal(g, x + 13, y + 13);
        int tx = x + 32;
        float k = font.width(title) * 2 <= right - tx ? 2f : 1.5f;
        outlinedAt(g, font, title, tx, y + 1, GOLD, k);
        g.drawString(font, sub, tx, y + (k >= 2f ? 19 : 15), SUB, true);
    }

    /** A small label on a soft gold band. */
    static int chip(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        int w = chipWidth(font, text);
        band(g, x, y, x + w, y + 12, false);
        g.fill(x, y, x + 1, y + 12, alpha(GOLD, 200));
        g.drawString(font, text, x + 5, y + 2, color, true);
        return w;
    }

    static int chipWidth(Font font, Component text) {
        return font.width(text) + 10;
    }

    /** Label on the left, value on the right of a row. */
    static void row(GuiGraphics g, Font font, Component label, Component value, int x, int y, int w, int valueColor) {
        g.drawString(font, label, x, y, MUTED, true);
        g.drawString(font, value, x + w - font.width(value), y, valueColor, true);
    }

    /** A gold link: outlined, brighter and underlined when lit (the sheet's highlighted menu entry). */
    static int link(GuiGraphics g, Font font, Component text, int x, int y, int color, boolean lit) {
        int c = lit ? GOLD_HI : color;
        QuestLine.outlined(g, font, text.getVisualOrderText(), x, y, c);
        int w = font.width(text);
        if (lit) {
            g.fill(x, y + 9, x + w, y + 10, mix(c, 0xFF000000, 0.25f));
        }
        return w;
    }

    // ------------------------------------------------------------------ buttons

    /**
     * A button drawn like an entry of the sheet's menu: no box, a gold band when hovered (stronger
     * when selected), an outlined label that turns pale gold and underlined when lit.
     */
    static void button(GuiGraphics g, Font font, int x, int y, int w, int h, Component label, boolean active, boolean selected,
                       boolean hover, int accent) {
        boolean lit = active && hover;
        if (selected || lit) {
            band(g, x, y, x + w, y + h, selected);
            g.fill(x, y, x + 1, y + h, selected ? GOLD : alpha(GOLD, 150));
        } else {
            g.fill(x, y + h - 1, x + w, y + h, alpha(GOLD, active ? 50 : 25));
        }
        String msg = font.plainSubstrByWidth(label.getString(), w - 6);
        Component m = Component.literal(msg);
        int tx = x + (w - font.width(msg)) / 2;
        int ty = y + (h - 8) / 2;
        if (!active && !selected) {
            g.drawString(font, msg, tx, ty, FAINT, true);
            return;
        }
        int normal = accent == GOLD_HI || accent == GOLD ? TEXT : accent;
        link(g, font, m, tx, ty, selected ? GOLD_HI : normal, lit || selected);
    }

    /** A coloured ring medal at the left of a list row (replaces the old accent stripe). */
    static void tab(GuiGraphics g, int x, int y, int h, int color) {
        medal(g, x + 6, y + h / 2, color);
    }
}
