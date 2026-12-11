package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.network.Net;
import com.hendrilillo.dbgtraining.network.Packets;
import com.hendrilillo.dbgtraining.physique.BodyState;
import com.hendrilillo.dbgtraining.physique.PhysiqueStat;
import com.hendrilillo.dbgtraining.training.Exercise;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The training menu, drawn with Dragon Block Galactic's own UI kit: exercise cards on the
 * left, what you're training under (gravity, weight, multipliers, growth rate) and your
 * fatigue and body on the right.
 */
public class TrainingMenuScreen extends ScaledScreen {

    private static final int W = 380;
    private static final int H = 280;
    private static final int COL_W = 166;
    private static final int CARD_H = 30;
    private static final int CARD_GAP = 4;

    private Packets.StatusS2C status;
    private final List<ExerciseCard> cards = new ArrayList<>();
    private int x0;
    private int y0;

    public TrainingMenuScreen(Packets.StatusS2C status) {
        super(Component.translatable("screen.dbgtraining.menu"), W + 16, H + 16);
        this.status = status;
    }

    public void refresh(Packets.StatusS2C status) {
        this.status = status;
        updateCards();
    }

    @Override
    protected void layout() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        cards.clear();
        int left = x0 + 16;
        int top = y0 + 50;
        for (Exercise e : Exercise.values()) {
            ExerciseCard card = new ExerciseCard(left, top + e.ordinal() * (CARD_H + CARD_GAP), COL_W, CARD_H, e);
            cards.add(card);
            addRenderableWidget(card);
        }
        addRenderableWidget(new MentalCard(left, y0 + 222, W - 32, 34));
        updateCards();
    }

    private void updateCards() {
        for (ExerciseCard card : cards) {
            boolean ok = (status.available() & (1 << card.exercise.ordinal())) != 0;
            card.active = ok;
            card.reason = ok ? null : Component.translatable(blockedKey(card.exercise));
            card.setTooltip(Tooltip.create(Component.translatable(card.exercise.translationKey() + ".desc")));
        }
    }

    private String blockedKey(Exercise e) {
        if (status.fatigue() >= 100f) {
            return "refuse.dbgtraining.overtrained";
        }
        if (e == Exercise.DUMBBELLS && !status.holdingDumbbell()) {
            return "refuse.dbgtraining.need_dumbbell";
        }
        if (e == Exercise.PULL_UPS && !status.barOverhead()) {
            return "refuse.dbgtraining.need_bar";
        }
        if (e == Exercise.KI_CONDITIONING) {
            return "refuse.dbgtraining.need_ki_or_stamina";
        }
        return "refuse.dbgtraining.generic";
    }

    @Override
    protected void drawScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GalacticUi.frame(g, x0, y0, W, H);

        // Header
        g.blit(GalacticUi.CREST, x0 + 18, y0 + 15, 16, 16, 0f, 0f, 32, 32, 32, 32);
        g.drawString(font, Component.translatable("menu.dbgtraining.brand"), x0 + 40, y0 + 12, GalacticUi.FAINT, false);
        g.pose().pushPose();
        g.pose().translate(x0 + 40, y0 + 23, 0);
        g.pose().scale(1.4f, 1.4f, 1f);
        g.drawString(font, title, 0, 0, GalacticUi.GOLD_HI, false);
        g.pose().popPose();
        BodyState body = BodyState.values()[Math.max(0, Math.min(BodyState.values().length - 1, status.bodyState()))];
        Component bodyChip = Component.translatable("menu.dbgtraining.body", Component.translatable(body.translationKey()));
        GalacticUi.chip(g, font, bodyChip, x0 + W - 16 - GalacticUi.chipWidth(font, bodyChip), y0 + 19, GalacticUi.TEAL);
        GalacticUi.hairline(g, x0 + 16, y0 + 42, W - 32);

        int rx = x0 + W - 16 - COL_W;
        int ry = y0 + 50;
        int iw = COL_W - 16;

        // Conditions
        GalacticUi.panel(g, rx, ry, COL_W, 64);
        int tx = rx + 8;
        int ty = ry + 7;
        GalacticUi.row(g, font, Component.translatable("menu.dbgtraining.l.gravity"),
                Component.literal("x" + fmt(status.gravity())), tx, ty, iw, GalacticUi.TEXT);
        GalacticUi.row(g, font, Component.translatable("menu.dbgtraining.l.weight"),
                Component.literal((int) status.kilograms() + " kg"), tx, ty + 10, iw, GalacticUi.TEXT);
        GalacticUi.row(g, font, Component.translatable("menu.dbgtraining.l.multiplier"),
                Component.literal("x" + fmt(status.gymFactor())), tx, ty + 20, iw, GalacticUi.GOLD_HI);
        GalacticUi.row(g, font, Component.translatable("menu.dbgtraining.l.rate"),
                Component.translatable("menu.dbgtraining.per_min", rate(status.perMinute())), tx, ty + 32, iw, GalacticUi.GOOD);
        GalacticUi.row(g, font, Component.translatable("menu.dbgtraining.l.charge"),
                Component.translatable("menu.dbgtraining.per_min", rate(status.chargePerMinute())), tx, ty + 42, iw, GalacticUi.TEAL);

        // Fatigue
        int fy = ry + 68;
        GalacticUi.panel(g, rx, fy, COL_W, 26);
        g.drawString(font, Component.translatable("menu.dbgtraining.fatigue"), tx, fy + 9, GalacticUi.MUTED, false);
        String pct = Math.round(status.fatigue()) + "%";
        g.drawString(font, pct, rx + COL_W - 8 - font.width(pct), fy + 9, fatigueColor(status.fatigue()), false);
        GalacticUi.bar(g, tx + 52, fy + 9, iw - 52 - font.width("100%") - 6, 8, status.fatigue() / 100f, fatigueColor(status.fatigue()));

        // Physique
        int py = fy + 30;
        GalacticUi.panel(g, rx, py, COL_W, 68);
        statRow(g, tx, py + 7, "physique.dbgtraining.muscle", status.muscle(), GalacticUi.MUSCLE);
        statRow(g, tx, py + 18, "physique.dbgtraining.fat", status.fat(), GalacticUi.FAT);
        statRow(g, tx, py + 29, "physique.dbgtraining.endurance", status.endurance(), GalacticUi.ENDURANCE);
        statRow(g, tx, py + 40, "physique.dbgtraining.cardio", status.cardio(), GalacticUi.CARDIO);
        statRow(g, tx, py + 51, "physique.dbgtraining.conditioning", status.conditioning(), GalacticUi.CONDITIONING);

        // Footer
        g.drawString(font, Component.translatable("menu.dbgtraining.close"), x0 + 16, y0 + H - 15, GalacticUi.FAINT, false);
        Component src = Component.translatable("menu.dbgtraining.source");
        g.drawString(font, src, x0 + W - 16 - font.width(src), y0 + H - 15, GalacticUi.FAINT, false);

        renderWidgets(g, mouseX, mouseY, partialTick);
    }

    private void statRow(GuiGraphics g, int x, int y, String key, float value, int color) {
        int w = COL_W - 16;
        g.drawString(font, Component.translatable(key), x, y, GalacticUi.MUTED, false);
        String num = String.valueOf(Math.round(value));
        g.drawString(font, num, x + w - font.width(num), y, GalacticUi.TEXT, false);
        GalacticUi.bar(g, x + 66, y + 1, w - 66 - 24, 7, (float) (value / PhysiqueStat.MAX), color);
    }

    static int statColor(PhysiqueStat stat) {
        return switch (stat) {
            case MUSCLE -> GalacticUi.MUSCLE;
            case FAT -> GalacticUi.FAT;
            case ENDURANCE -> GalacticUi.ENDURANCE;
            case CARDIO -> GalacticUi.CARDIO;
            case CONDITIONING -> GalacticUi.CONDITIONING;
        };
    }

    static int fatigueColor(float fatigue) {
        return fatigue >= 90 ? GalacticUi.BAD : fatigue >= 60 ? 0xFFE8A84A : GalacticUi.GOOD;
    }

    private static String rate(float perMinute) {
        return perMinute <= 0f ? "0" : String.format(Locale.ROOT, perMinute < 0.1f ? "%.3f" : "%.2f", perMinute);
    }

    static String fmt(float v) {
        return String.format(Locale.ROOT, v >= 10 ? "%.0f" : "%.2f", v);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** One exercise as a base-mod style card: stat stripe, name, what it trains, or why it's locked. */
    private static final class ExerciseCard extends Button {
        final Exercise exercise;
        Component reason;

        ExerciseCard(int x, int y, int w, int h, Exercise exercise) {
            super(x, y, w, h, Component.translatable(exercise.translationKey()),
                    b -> Net.CHANNEL.sendToServer(new Packets.StartExerciseC2S(exercise.ordinal())), DEFAULT_NARRATION);
            this.exercise = exercise;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            var font = Minecraft.getInstance().font;
            int x = getX();
            int y = getY();
            boolean hover = active && isHoveredOrFocused();
            GalacticUi.card(g, x, y, width, height);
            if (!active) {
                g.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0x90000000);
            }
            if (hover) {
                g.renderOutline(x, y, width, height, GalacticUi.TEAL);
                g.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0x1830C8C0);
            }
            int stat = statColor(exercise.stat);
            g.fill(x + 4, y + 4, x + 7, y + height - 4, GalacticUi.alpha(stat, active ? 255 : 90));
            g.drawString(font, getMessage(), x + 12, y + 6, active ? (hover ? GalacticUi.GOLD_HI : GalacticUi.TEXT) : GalacticUi.FAINT, false);
            Component sub = reason != null ? reason
                    : Component.translatable("physique.dbgtraining." + exercise.stat.name().toLowerCase(Locale.ROOT))
                        .append(" · ").append(Component.translatable("minigame.dbgtraining."
                                + exercise.minigame.name().toLowerCase(Locale.ROOT)));
            int subColor = reason != null ? GalacticUi.alpha(GalacticUi.BAD, 220) : GalacticUi.MUTED;
            g.pose().pushPose();
            g.pose().translate(x + 12, y + 17, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            String text = font.plainSubstrByWidth(sub.getString(), (int) ((width - 18) / 0.75f));
            g.drawString(font, text, 0, 0, subColor, false);
            g.pose().popPose();
            if (active) {
                g.drawString(font, "›", x + width - 10, y + 10, hover ? GalacticUi.GOLD_HI : GalacticUi.GOLD_DEEP, false);
            }
        }
    }

    /** The mental training entry: a wide purple card under the exercises. */
    private static final class MentalCard extends Button {
        MentalCard(int x, int y, int w, int h) {
            super(x, y, w, h, Component.translatable("screen.dbgtraining.mental"),
                    b -> Net.CHANNEL.sendToServer(new Packets.OpenMentalC2S()), DEFAULT_NARRATION);
            setTooltip(Tooltip.create(Component.translatable("mental.dbgtraining.desc")));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            var font = Minecraft.getInstance().font;
            int x = getX();
            int y = getY();
            boolean hover = isHoveredOrFocused();
            int purple = 0xFFB48CF0;
            GalacticUi.card(g, x, y, width, height);
            g.fill(x + 2, y + 2, x + width - 2, y + height - 2, hover ? 0x40553C80 : 0x28402C60);
            g.renderOutline(x, y, width, height, hover ? purple : GalacticUi.alpha(purple, 120));
            g.fill(x + 4, y + 4, x + 7, y + height - 4, purple);
            g.drawString(font, getMessage(), x + 12, y + 7, hover ? GalacticUi.GOLD_HI : GalacticUi.TEXT, false);
            g.pose().pushPose();
            g.pose().translate(x + 12, y + 20, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.drawString(font, Component.translatable("mental.dbgtraining.sub"), 0, 0, GalacticUi.MUTED, false);
            g.pose().popPose();
            g.drawString(font, "›", x + width - 10, y + 13, hover ? GalacticUi.GOLD_HI : purple, false);
        }
    }
}
