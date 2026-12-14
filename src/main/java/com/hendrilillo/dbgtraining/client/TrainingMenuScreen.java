package com.hendrilillo.dbgtraining.client;

import com.hendrilillo.dbgtraining.mental.MentalManager;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.blockyfy.dbgalactic.client.screen.RotatablePreview;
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

    private static final int W = 504;
    private static final int H = 280;
    private static final int COL_W = 166;
    /** Width of the middle column with the character preview. */
    private static final int PREVIEW_W = W - 32 - 2 * COL_W - 20;
    private static final ResourceLocation GROUND_RING = new ResourceLocation("dbgalactic", "textures/gui/sheet/ground_ring.png");
    private static final int CARD_H = 30;
    private static final int CARD_GAP = 4;

    private Packets.StatusS2C status;
    private final List<ExerciseCard> cards = new ArrayList<>();
    private MentalCard mentalCard;
    /** One live-posed portrait per view angle: idle, standing exercises, lying/hanging exercises. */
    private final RotatablePreview idleView = new RotatablePreview().setLivePose(true);
    private final RotatablePreview frontView = new RotatablePreview().setLivePose(true);
    private final RotatablePreview sideView = new RotatablePreview().setLivePose(true);
    {
        idleView.rotate(-25, 0);
        frontView.rotate(-35, 0);
        sideView.rotate(-75, 0);
    }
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
        mentalCard = new MentalCard(left, y0 + 222, W - 32, 34);
        addRenderableWidget(mentalCard);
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
        GalacticUi.frame(g, x0, y0, W, H);

        // Header
        BodyState body = BodyState.values()[Math.max(0, Math.min(BodyState.values().length - 1, status.bodyState()))];
        Component bodyChip = Component.translatable("menu.dbgtraining.body", Component.translatable(body.translationKey()));
        int chipW = GalacticUi.chipWidth(font, bodyChip) + 8;
        GalacticUi.header(g, font, title, Component.translatable("menu.dbgtraining.brand"), x0 + 12, y0 + 8, x0 + W - 16 - chipW);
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
        g.drawString(font, Component.translatable("menu.dbgtraining.fatigue"), tx, fy + 9, GalacticUi.MUTED, true);
        String pct = Math.round(status.fatigue()) + "%";
        g.drawString(font, pct, rx + COL_W - 8 - font.width(pct), fy + 9, fatigueColor(status.fatigue()), true);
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
        drawPreview(g, partialTick);

        GalacticUi.rule(g, x0 + 12, y0 + H - 20, x0 + W - 8);
        g.drawString(font, Component.translatable("menu.dbgtraining.close"), x0 + 16, y0 + H - 13, GalacticUi.MUTED, true);
        Component src = Component.translatable("menu.dbgtraining.source");
        g.drawString(font, src, x0 + W - 16 - font.width(src), y0 + H - 13, GalacticUi.FAINT, true);

        renderWidgets(g, mouseX, mouseY, partialTick);
    }

    /** Exercise (or mental training) the mouse or keyboard is on, -1 for none. */
    private int hoveredPreview() {
        for (ExerciseCard card : cards) {
            if (card.isHoveredOrFocused()) {
                return card.exercise.ordinal();
            }
        }
        if (mentalCard != null && mentalCard.isHoveredOrFocused()) {
            return MentalManager.MEDITATION_ANIM;
        }
        return -1;
    }

    /**
     * The middle column: your character on the character sheet's ground ring. Hovering an exercise
     * (without clicking) poses it doing that exercise; the pose is client-only and stops when the
     * mouse leaves or the menu closes.
     */
    private void drawPreview(GuiGraphics g, float partialTick) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        int px = x0 + 16 + COL_W + 10;
        int top = y0 + 50;
        int bottom = y0 + 214;
        int cx = px + PREVIEW_W / 2;
        int which = hoveredPreview();
        ClientAnimState.preview(player.getUUID(), which);
        Exercise ex = Exercise.byId(which);

        g.fill(px, top, px + PREVIEW_W, bottom, 0x30000000);
        GalacticUi.rule(g, px, top, px + PREVIEW_W);

        Component name;
        Component sub;
        if (ex != null) {
            name = Component.translatable(ex.translationKey());
            sub = Component.translatable("minigame.dbgtraining." + ex.minigame.name().toLowerCase(Locale.ROOT));
        } else if (which == MentalManager.MEDITATION_ANIM) {
            name = Component.translatable("screen.dbgtraining.mental");
            sub = Component.translatable("preview.dbgtraining.meditation");
        } else {
            name = player.getName();
            sub = Component.translatable("preview.dbgtraining.hint");
        }
        GalacticUi.outlined(g, font, Component.literal(font.plainSubstrByWidth(name.getString(), PREVIEW_W - 6)), cx, top + 6,
                ex != null || which >= 0 ? GalacticUi.GOLD_HI : GalacticUi.GOLD, 1f);
        String subText = font.plainSubstrByWidth(sub.getString(), (int) ((PREVIEW_W - 6) / 0.75f));
        g.pose().pushPose();
        g.pose().translate(cx, top + 18, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, subText, -font.width(subText) / 2, 0, GalacticUi.SUB, true);
        g.pose().popPose();

        // Ground ring under the feet (the sheet's own), then the character on it.
        int feet = bottom - 16;
        int rw = PREVIEW_W - 12;
        int rh = rw * 96 / 320;
        RenderSystem.enableBlend();
        g.blit(GROUND_RING, cx - rw / 2, feet - rh / 2, rw, rh, 0f, 0f, 320, 96, 320, 96);

        boolean lying = ex == Exercise.PUSH_UPS || ex == Exercise.PLANK;
        RotatablePreview view = ex == null ? (which >= 0 ? frontView : idleView) : lying || ex == Exercise.PULL_UPS ? sideView : frontView;
        int scale = lying ? 38 : ex == Exercise.PULL_UPS ? 34 : 44;
        int base = ex == Exercise.PULL_UPS ? feet - 22 : feet;
        view.render(g, cx, base, scale, player);
        RenderSystem.enableBlend();
    }

    @Override
    public void removed() {
        var player = Minecraft.getInstance().player;
        ClientAnimState.preview(player == null ? null : player.getUUID(), -1);
        super.removed();
    }

    private void statRow(GuiGraphics g, int x, int y, String key, float value, int color) {
        int w = COL_W - 16;
        g.drawString(font, Component.translatable(key), x, y, GalacticUi.MUTED, true);
        String num = String.valueOf(Math.round(value));
        g.drawString(font, num, x + w - font.width(num), y, GalacticUi.TEXT, true);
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
        return fatigue >= 90 ? GalacticUi.BAD : fatigue >= 60 ? GalacticUi.WARM : GalacticUi.GOOD;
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
            if (hover) {
                GalacticUi.band(g, x, y, x + width, y + height, false);
                g.fill(x, y, x + 1, y + height, GalacticUi.alpha(GalacticUi.GOLD, 150));
            } else {
                g.fill(x, y + height - 1, x + width, y + height, GalacticUi.alpha(GalacticUi.GOLD, active ? 45 : 20));
            }
            int stat = statColor(exercise.stat);
            GalacticUi.medal(g, x + 10, y + height / 2, active ? stat : GalacticUi.mix(stat, 0xFF000000, 0.6f));
            if (active) {
                GalacticUi.link(g, font, getMessage(), x + 23, y + 5, GalacticUi.TEXT, hover);
            } else {
                g.drawString(font, getMessage(), x + 23, y + 5, GalacticUi.FAINT, true);
            }
            Component sub = reason != null ? reason
                    : Component.translatable("physique.dbgtraining." + exercise.stat.name().toLowerCase(Locale.ROOT))
                        .append(" · ").append(Component.translatable("minigame.dbgtraining."
                                + exercise.minigame.name().toLowerCase(Locale.ROOT)));
            int subColor = reason != null ? GalacticUi.alpha(GalacticUi.BAD, 220) : GalacticUi.MUTED;
            g.pose().pushPose();
            g.pose().translate(x + 23, y + 17, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            String text = font.plainSubstrByWidth(sub.getString(), (int) ((width - 27) / 0.75f));
            g.drawString(font, text, 0, 0, subColor, true);
            g.pose().popPose();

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
            int purple = GalacticUi.CONDITIONING;
            if (hover) {
                GalacticUi.band(g, x, y, x + width, y + height, false);
                g.fill(x, y, x + 1, y + height, GalacticUi.alpha(GalacticUi.GOLD, 150));
            } else {
                g.fill(x, y + height - 1, x + width, y + height, GalacticUi.alpha(GalacticUi.GOLD, 45));
            }
            GalacticUi.medal(g, x + 11, y + height / 2, purple);
            GalacticUi.link(g, font, getMessage(), x + 25, y + 7, GalacticUi.TEXT, hover);
            g.pose().pushPose();
            g.pose().translate(x + 25, y + 20, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.drawString(font, Component.translatable("mental.dbgtraining.sub"), 0, 0, GalacticUi.MUTED, true);
            g.pose().popPose();
        }
    }
}
