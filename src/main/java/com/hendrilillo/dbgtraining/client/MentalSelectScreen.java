package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.network.Net;
import com.hendrilillo.dbgtraining.network.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Mental training: pick a Dragon Block Galactic fighter and how strong it should be compared
 * to you, then meditate to fight it in the mind void.
 */
public class MentalSelectScreen extends ScaledScreen {

    private static final int W = 404;
    private static final int H = 262;
    private static final int ROWS = 8;
    private static final int ROW_H = 22;
    private static final int LIST_W = 214;
    /** Same order as MentalManager.Difficulty. */
    private static final String[] DIFFICULTIES = {"easy", "even", "hard", "extreme", "canon"};
    private static final double[] POWER = {0.75, 1.0, 1.4, 2.0, 0.0};
    private static final double[] REWARD = {0.6, 1.0, 1.6, 2.5, 0.0};

    private Packets.MentalRosterS2C roster;
    private int page;
    private int selected = -1;
    private int difficulty = 1;
    private int x0;
    private int y0;
    private final List<Button> rows = new ArrayList<>();

    public MentalSelectScreen(Packets.MentalRosterS2C roster) {
        super(Component.translatable("screen.dbgtraining.mental"), W + 16, H + 16);
        this.roster = roster;
        if (!roster.entries().isEmpty()) {
            selected = closestToEven();
            page = selected / ROWS;
        }
    }

    public void refresh(Packets.MentalRosterS2C roster) {
        this.roster = roster;
        rebuildWidgets();
    }

    private int closestToEven() {
        int best = 0;
        double bestGap = Double.MAX_VALUE;
        for (int i = 0; i < roster.entries().size(); i++) {
            double gap = Math.abs(Math.log(roster.entries().get(i).canonPower() / Math.max(1.0, roster.playerPower())));
            if (gap < bestGap) {
                bestGap = gap;
                best = i;
            }
        }
        return best;
    }

    private int pages() {
        return Math.max(1, (roster.entries().size() + ROWS - 1) / ROWS);
    }

    @Override
    protected void layout() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        rows.clear();
        int lx = x0 + 16;
        int ly = y0 + 50;
        for (int r = 0; r < ROWS; r++) {
            final int slot = r;
            int index = page * ROWS + r;
            if (index >= roster.entries().size()) {
                break;
            }
            Button b = new RowButton(lx, ly + r * ROW_H, LIST_W, ROW_H - 2, index, () -> selected == page * ROWS + slot,
                    btn -> selected = page * ROWS + slot);
            rows.add(b);
            addRenderableWidget(b);
        }
        int py = ly + ROWS * ROW_H + 2;
        addRenderableWidget(new FlatButton(lx, py, 22, 14, Component.literal("‹"), b -> { if (page > 0) { page--; rebuildWidgets(); } },
                () -> false, GalacticUi.GOLD_HI));
        addRenderableWidget(new FlatButton(lx + LIST_W - 22, py, 22, 14, Component.literal("›"),
                b -> { if (page < pages() - 1) { page++; rebuildWidgets(); } }, () -> false, GalacticUi.GOLD_HI));

        int rx = x0 + 16 + LIST_W + 10;
        int rw = W - 32 - LIST_W - 10;
        int dy = y0 + 92;
        for (int i = 0; i < DIFFICULTIES.length; i++) {
            final int d = i;
            int bw = (rw - 16 - 4) / 2;
            int bx = rx + 8 + (i % 2) * (bw + 4);
            int by = dy + (i / 2) * 18;
            if (i == DIFFICULTIES.length - 1) {
                bx = rx + 8;
                bw = rw - 16;
            }
            addRenderableWidget(new FlatButton(bx, by, bw, 15, Component.translatable("mental.dbgtraining.diff." + DIFFICULTIES[i]),
                    b -> difficulty = d, () -> difficulty == d, diffColor(i)));
        }
        Button go = new FlatButton(rx + 8, y0 + H - 50, rw - 16, 20, Component.translatable("mental.dbgtraining.start"), b -> {
            if (selected >= 0 && selected < roster.entries().size()) {
                Net.CHANNEL.sendToServer(new Packets.StartMentalC2S(roster.entries().get(selected).id(), difficulty));
                onClose();
            }
        }, () -> false, GalacticUi.GOOD);
        go.active = roster.refusalJson().isEmpty() && selected >= 0;
        addRenderableWidget(go);
    }

    private static int diffColor(int i) {
        return switch (i) {
            case 0 -> GalacticUi.GOOD;
            case 1 -> GalacticUi.TEAL;
            case 2 -> GalacticUi.WARM;
            case 3 -> GalacticUi.BAD;
            default -> 0xFFB48CF0;
        };
    }

    private double ratio(Packets.RosterEntry e) {
        return e.canonPower() / Math.max(1.0, roster.playerPower());
    }

    /** BP as the HUD shows it (the base mod displays battle power times 10). */
    private static String bp(double raw) {
        return String.format(Locale.ROOT, "%,d", Math.round(raw * 10.0));
    }

    private static String fmt(double v) {
        return v >= 100 ? String.format(Locale.ROOT, "%.0f", v) : v >= 10 ? String.format(Locale.ROOT, "%.1f", v)
                : String.format(Locale.ROOT, "%.2f", v);
    }

    @Override
    protected void drawScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        GalacticUi.frame(g, x0, y0, W, H);
        Component yours = Component.translatable("mental.dbgtraining.your_bp", bp(roster.playerPower()));
        int chipW = GalacticUi.chipWidth(font, yours) + 8;
        GalacticUi.header(g, font, title, Component.translatable("menu.dbgtraining.brand"), x0 + 12, y0 + 8, x0 + W - 16 - chipW);
        GalacticUi.chip(g, font, yours, x0 + W - 16 - GalacticUi.chipWidth(font, yours), y0 + 19, GalacticUi.TEAL);
        GalacticUi.hairline(g, x0 + 16, y0 + 42, W - 32);

        String pageText = (page + 1) + " / " + pages();
        g.drawCenteredString(font, pageText, x0 + 16 + LIST_W / 2, y0 + 50 + ROWS * ROW_H + 5, GalacticUi.MUTED);
        if (roster.entries().isEmpty()) {
            g.drawString(font, Component.translatable("mental.dbgtraining.none"), x0 + 20, y0 + 56, GalacticUi.MUTED, true);
        }

        int rx = x0 + 16 + LIST_W + 10;
        int rw = W - 32 - LIST_W - 10;
        GalacticUi.panel(g, rx, y0 + 50, rw, H - 50 - 22);
        if (selected >= 0 && selected < roster.entries().size()) {
            Packets.RosterEntry e = roster.entries().get(selected);
            Component name = Component.translatable(e.nameKey());
            GalacticUi.outlined(g, font, name, rx + rw / 2, y0 + 58, GalacticUi.GOLD_HI, 1.1f);
            g.drawCenteredString(font, Component.translatable("mental.dbgtraining.canon", bp(e.canonPower()), fmt(ratio(e))),
                    rx + rw / 2, y0 + 72, GalacticUi.MUTED);
            g.drawString(font, Component.translatable("mental.dbgtraining.difficulty"), rx + 8, y0 + 82, GalacticUi.FAINT, true);

            double power = difficulty == 4 ? ratio(e) : POWER[difficulty];
            double reward = difficulty == 4 ? Math.max(0.3, Math.min(3.0, ratio(e))) : REWARD[difficulty];
            int iy = y0 + 150;
            double rivalRaw = difficulty == 4 ? e.canonPower() : Math.max(1, Math.round(roster.playerPower() * power));
            GalacticUi.row(g, font, Component.translatable("mental.dbgtraining.power"),
                    Component.literal(bp(rivalRaw) + " (x" + fmt(power) + ")"), rx + 8, iy, rw - 16, GalacticUi.TEXT);
            GalacticUi.row(g, font, Component.translatable("mental.dbgtraining.reward"),
                    Component.literal("x" + fmt(reward)), rx + 8, iy + 11, rw - 16, GalacticUi.GOOD);
            List<net.minecraft.util.FormattedCharSequence> lines =
                    font.split(Component.translatable("mental.dbgtraining.rules"), (int) ((rw - 16) / 0.75f));
            g.pose().pushPose();
            g.pose().translate(rx + 8, iy + 26, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                g.drawString(font, lines.get(i), 0, i * 10, GalacticUi.MUTED, true);
            }
            g.pose().popPose();
        }
        if (!roster.refusalJson().isEmpty()) {
            Component why = Component.Serializer.fromJson(roster.refusalJson());
            if (why != null) {
                g.drawCenteredString(font, why, rx + rw / 2, y0 + H - 62, GalacticUi.BAD);
            }
        }
        g.drawString(font, Component.translatable("menu.dbgtraining.close"), x0 + 16, y0 + H - 13, GalacticUi.MUTED, true);
        renderWidgets(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int before = page;
        page = Math.max(0, Math.min(pages() - 1, page - (int) Math.signum(delta)));
        if (page != before) {
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** An opponent row: name on the left, canon strength vs you on the right. */
    private final class RowButton extends Button {
        private final int index;
        private final BooleanSupplier isSelected;

        RowButton(int x, int y, int w, int h, int index, BooleanSupplier isSelected, OnPress onPress) {
            super(x, y, w, h, Component.translatable(roster.entries().get(index).nameKey()), onPress, DEFAULT_NARRATION);
            this.index = index;
            this.isSelected = isSelected;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            var font = Minecraft.getInstance().font;
            boolean sel = isSelected.getAsBoolean();
            boolean hover = isHoveredOrFocused();
            int x = getX();
            int y = getY();
            if (sel || hover) {
                GalacticUi.band(g, x, y, x + width, y + height, sel);
                g.fill(x, y, x + 1, y + height, sel ? GalacticUi.GOLD : GalacticUi.alpha(GalacticUi.GOLD, 150));
            } else {
                g.fill(x, y + height - 1, x + width, y + height, GalacticUi.alpha(GalacticUi.GOLD, 45));
            }
            double r = ratio(roster.entries().get(index));
            int c = r < 0.8 ? GalacticUi.GOOD : r <= 1.25 ? GalacticUi.TEAL : r <= 3 ? GalacticUi.WARM : GalacticUi.BAD;
            GalacticUi.medal(g, x + 10, y + height / 2, c);
            String name = font.plainSubstrByWidth(getMessage().getString(), width - 70);
            GalacticUi.link(g, font, Component.literal(name), x + 22, y + (height - 8) / 2, sel ? GalacticUi.GOLD_HI : GalacticUi.TEXT, sel || hover);
            String chip = "x" + fmt(r);
            g.drawString(font, chip, x + width - 6 - font.width(chip), y + (height - 8) / 2, c, true);
        }
    }

    /** A button drawn like an entry of the base mod's character sheet menu. */
    private static final class FlatButton extends Button {
        private final BooleanSupplier isSelected;
        private final int color;

        FlatButton(int x, int y, int w, int h, Component text, OnPress onPress, BooleanSupplier isSelected, int color) {
            super(x, y, w, h, text, onPress, DEFAULT_NARRATION);
            this.isSelected = isSelected;
            this.color = color;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            GalacticUi.button(g, Minecraft.getInstance().font, getX(), getY(), width, height, getMessage(), active,
                    isSelected.getAsBoolean(), isHoveredOrFocused(), color);
        }
    }
}
