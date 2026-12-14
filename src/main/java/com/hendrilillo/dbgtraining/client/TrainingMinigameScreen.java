package com.hendrilillo.dbgtraining.client;

import com.blockyfy.dbgalactic.common.TrainingRewards;
import com.hendrilillo.dbgtraining.network.Net;
import com.hendrilillo.dbgtraining.network.Packets;
import com.hendrilillo.dbgtraining.training.Exercise;
import com.hendrilillo.dbgtraining.training.TrainingMath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import org.lwjgl.glfw.GLFW;

/**
 * The exercise minigame. It is a screen so that, while it is open, the player can't
 * walk, attack or open other menus; the world keeps running behind it. ESC stops.
 *
 * Timing is judged here (ping can't spoil it); the server only accepts one rep per
 * the exercise's minimum rep time and judges the ki exercise itself.
 */
public class TrainingMinigameScreen extends ScaledScreen {

    private final Exercise exercise;
    private final float zone;          // 1 = normal size, smaller with gravity/weight
    private final float conditioning;  // for the ki window
    private Packets.SessionS2C state;
    private boolean closingFromServer;

    private long lastNanos = System.nanoTime();
    private long lastRepMs;
    private final RandomSource rng = RandomSource.create();

    // feedback flash
    private Component flash = Component.empty();
    private int flashColor;
    private long flashUntilMs;

    // RHYTHM
    private float rhythmPhase;
    // HOLD_RELEASE / CHARGE
    private boolean holding;
    private float gauge;
    // BALANCE
    private float dotX, dotY, driftX, driftY;
    private float secondTimer, insideTime, nearTime, joltTimer = 2.5f, joltFlash;
    private final long startMs = System.currentTimeMillis();
    private double lastMouseX = Double.NaN, lastMouseY = Double.NaN;
    // CADENCE
    private float level = 0.6f, cycleProgress, cycleInBand, cycleTime;

    public TrainingMinigameScreen(Packets.SessionS2C start) {
        super(Component.translatable("screen.dbgtraining.minigame"), 400, 260);
        this.state = start;
        this.exercise = Exercise.byId(start.exercise());
        this.zone = Math.max(0.05f, start.zoneScale());
        this.conditioning = start.conditioning();
    }

    public void onUpdate(Packets.SessionS2C update) {
        this.state = update;
        if (exercise == Exercise.KI_CONDITIONING) {
            // The server judges the ki charge; show its verdict.
            showVerdict(update.lastResult());
        }
    }

    public void closeFromServer() {
        closingFromServer = true;
        onClose();
    }

    /** Runs however the screen goes away (ESC, another screen opening, disconnect). */
    @Override
    public void removed() {
        if (!closingFromServer && minecraft != null && minecraft.getConnection() != null) {
            closingFromServer = true;
            Net.CHANNEL.sendToServer(new Packets.StopExerciseC2S());
        }
        super.removed();
    }

    @Override
    protected void layout() {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ input

    private boolean isAction(int key) {
        return key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (exercise != null && isAction(key)) {
            actionDown();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (exercise != null && isAction(key)) {
            actionUp();
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (exercise != null && button == 0) {
            actionDown();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (exercise != null && button == 0) {
            actionUp();
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public void mouseMoved(double x, double y) {
        lastMouseX = x;
        lastMouseY = y;
    }

    private boolean repReady() {
        return System.currentTimeMillis() - lastRepMs >= exercise.minRepTicks * 50L + 30L;
    }

    private void actionDown() {
        switch (exercise.minigame) {
            case RHYTHM -> {
                if (!repReady()) {
                    return;
                }
                float d = Math.abs(markerPos() - 0.5f);
                float half = 0.11f * zone;
                int result = d <= half * 0.35f ? TrainingMath.PERFECT : d <= half ? TrainingMath.GOOD : TrainingMath.MISS;
                sendRep(result, 0f);
            }
            case HOLD_RELEASE, CHARGE -> {
                if (repReady()) {
                    holding = true;
                }
            }
            case CADENCE -> level = Math.min(1.05f, level + 0.16f);
            default -> { }
        }
    }

    private void actionUp() {
        if (!holding) {
            return;
        }
        holding = false;
        if (exercise.minigame == Exercise.Minigame.HOLD_RELEASE) {
            float[] band = liftBand();
            float mid = (band[0] + band[1]) / 2f;
            int result = gauge >= band[0] && gauge <= band[1]
                    ? (Math.abs(gauge - mid) <= (band[1] - band[0]) * 0.25f ? TrainingMath.PERFECT : TrainingMath.GOOD)
                    : TrainingMath.MISS;
            sendRep(result, gauge);
        } else {
            sendRep(TrainingMath.MISS, gauge); // the server judges the charge
        }
        gauge = 0f;
    }

    private void sendRep(int result, float value) {
        lastRepMs = System.currentTimeMillis();
        Net.CHANNEL.sendToServer(new Packets.RepC2S(result, value));
        if (exercise != Exercise.KI_CONDITIONING) {
            showVerdict(result);
        }
    }

    private void showVerdict(int result) {
        flashUntilMs = System.currentTimeMillis() + 650;
        switch (result) {
            case TrainingMath.PERFECT -> { flash = Component.translatable("verdict.dbgtraining.perfect"); flashColor = 0xFFFFD84A; }
            case TrainingMath.GOOD -> { flash = Component.translatable("verdict.dbgtraining.good"); flashColor = 0xFF8BE07A; }
            case TrainingMath.MISS -> { flash = Component.translatable("verdict.dbgtraining.miss"); flashColor = 0xFFD9534F; }
            default -> flashUntilMs = 0;
        }
    }

    // ------------------------------------------------------------------ simulation

    private float markerPos() {
        float p = rhythmPhase % 1f;
        return p < 0.5f ? p * 2f : 2f - p * 2f; // triangle 0..1..0
    }

    private float[] liftBand() {
        float w = 0.2f * zone;
        return new float[]{0.72f - w / 2f, 0.72f + w / 2f};
    }

    private void step(float dt) {
        switch (exercise.minigame) {
            case RHYTHM -> rhythmPhase += dt / 1.4f;
            case HOLD_RELEASE -> {
                if (holding) {
                    gauge += dt * 0.75f / (float) Math.sqrt(zone);
                    if (gauge >= 1f) {
                        holding = false;
                        gauge = 0f;
                        sendRep(TrainingMath.MISS, 1f); // dropped the weight
                    }
                }
            }
            case CHARGE -> {
                if (holding) {
                    gauge += dt * 0.5f;
                    if (gauge >= 1f) {
                        holding = false;
                        sendRep(TrainingMath.MISS, 1f);
                        gauge = 0f;
                    }
                }
            }
            case BALANCE -> stepBalance(dt);
            case CADENCE -> stepCadence(dt);
        }
    }

    /**
     * Plank: the dot is unstable (it falls away from the centre on its own, like real
     * balance), shakes harder the longer you hold and with gravity/weight, and gets shoved
     * by sudden jolts every few seconds. The rings are small and a rep needs most of the
     * second inside them.
     */
    private void stepBalance(float dt) {
        float held = (System.currentTimeMillis() - startMs) / 1000f;
        float hard = 1f - zone;
        float tremor = 0.8f + 1.4f * hard + Math.min(1.0f, held / 40f);
        // Unstable balance: the further off centre, the harder it falls further out.
        // Capped so that, however long you hold, the keys can always pull the dot back to the centre.
        float fall = (1.0f + 0.6f * hard) * (1f + Math.min(0.5f, held / 60f));
        driftX += dotX * fall * dt;
        driftY += dotY * fall * dt;
        driftX += (rng.nextFloat() - 0.5f) * 8.0f * tremor * dt;
        driftY += (rng.nextFloat() - 0.5f) * 8.0f * tremor * dt;
        joltTimer -= dt;
        if (joltTimer <= 0f) {
            double angle = rng.nextDouble() * Math.PI * 2;
            float push = 0.35f + 0.15f * tremor; // sized so the keys can catch it
            driftX += (float) Math.cos(angle) * push;
            driftY += (float) Math.sin(angle) * push;
            joltTimer = Math.max(1.6f, 3.2f - held / 30f) + rng.nextFloat() * 1.2f;
            joltFlash = 0.25f;
        }
        joltFlash = Math.max(0f, joltFlash - dt);
        // WASD / arrows (or your own movement keys) push the dot; it keeps falling on its own.
        float inX = (held(GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT, minecraft.options.keyRight) ? 1f : 0f)
                - (held(GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT, minecraft.options.keyLeft) ? 1f : 0f);
        float inY = (held(GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_DOWN, minecraft.options.keyDown) ? 1f : 0f)
                - (held(GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_UP, minecraft.options.keyUp) ? 1f : 0f);
        if (inX != 0f && inY != 0f) {
            inX *= 0.7071f;
            inY *= 0.7071f;
        }
        dotX += inX * 2.4f * dt;
        dotY += inY * 2.4f * dt;
        float damp = (float) Math.pow(0.25, dt);
        driftX *= damp;
        driftY *= damp;
        dotX = Math.max(-1.6f, Math.min(1.6f, dotX + driftX * dt * 2f));
        dotY = Math.max(-1.6f, Math.min(1.6f, dotY + driftY * dt * 2f));
        float r = (float) Math.sqrt(dotX * dotX + dotY * dotY);
        float radius = balanceRadius();
        if (r <= radius * 0.4f) {
            insideTime += dt;
        }
        if (r <= radius) {
            nearTime += dt;
        }
        secondTimer += dt;
        if (secondTimer >= 1.0f) {
            int result = insideTime >= 0.85f ? TrainingMath.PERFECT : nearTime >= 0.8f ? TrainingMath.GOOD : TrainingMath.MISS;
            if (repReady()) {
                sendRep(result, 0f);
            }
            secondTimer = 0f;
            insideTime = 0f;
            nearTime = 0f;
        }
    }

    private boolean held(int key, int arrow, net.minecraft.client.KeyMapping mapping) {
        long window = minecraft.getWindow().getWindow();
        if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, key)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, arrow)) {
            return true;
        }
        com.mojang.blaze3d.platform.InputConstants.Key bound = mapping.getKey();
        return bound.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM
                && com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, bound.getValue());
    }

    private float balanceRadius() {
        return 0.30f + 0.25f * zone;
    }

    private void stepCadence(float dt) {
        level -= dt * 0.55f;
        float[] band = cadenceBand();
        cycleTime += dt;
        boolean in = level >= band[0] && level <= band[1];
        if (in) {
            cycleProgress += dt / 0.9f;
            cycleInBand += dt;
        }
        if (level <= 0f || level >= 1.05f) {
            if (repReady()) {
                sendRep(TrainingMath.MISS, 0f);
            }
            level = 0.6f;
            cycleProgress = 0f;
            cycleInBand = 0f;
            cycleTime = 0f;
        } else if (cycleProgress >= 1f) {
            float ratio = cycleTime <= 0 ? 0 : cycleInBand / cycleTime;
            int result = ratio >= 0.85f ? TrainingMath.PERFECT : ratio >= 0.5f ? TrainingMath.GOOD : TrainingMath.MISS;
            if (repReady()) {
                sendRep(result, 0f);
            }
            cycleProgress = 0f;
            cycleInBand = 0f;
            cycleTime = 0f;
        }
    }

    private float[] cadenceBand() {
        float w = 0.3f * zone;
        return new float[]{0.6f - w / 2f, 0.6f + w / 2f};
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void drawScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1.0E9f);
        lastNanos = now;
        if (exercise == null) {
            onClose();
            return;
        }
        step(dt);

        int cx = width / 2;
        drawHeader(g, cx);

        int by = height - 74;
        switch (exercise.minigame) {
            case RHYTHM -> drawRhythm(g, cx, by);
            case HOLD_RELEASE -> drawGauge(g, cx, by, liftBand(), 0xFFE06A5A);
            case CHARGE -> {
                double[] w = TrainingMath.kiWindow(conditioning, zone);
                drawGauge(g, cx, by, new float[]{(float) w[0], (float) w[1]}, 0xFF6FD0F0);
            }
            // Off to the right so the character in the middle of the screen stays visible.
            case BALANCE -> drawBalance(g, width - 30 - Math.round(1.6f * 44), height / 2 + 14);
            // Off to the right so the character stays visible.
            case CADENCE -> drawCadence(g, width - 60, height / 2 + 60);
        }

        Component hint = Component.translatable("hint.dbgtraining." + exercise.configKey());
        Component stop = Component.translatable("hint.dbgtraining.stop");
        g.drawCenteredString(font, hint, cx, height - 30, GalacticUi.TEXT);
        g.drawCenteredString(font, stop, cx, height - 19, GalacticUi.MUTED);

        long left = flashUntilMs - System.currentTimeMillis();
        if (left > 0) {
            float age = 1f - left / 650f;
            float pop = age < 0.15f ? 1.25f + (age / 0.15f) * 0.45f : 1.7f;
            GalacticUi.outlined(g, font, flash, cx, by - 34, flashColor, pop);
        }
        renderWidgets(g, mouseX, mouseY, partialTick);
    }

    /** Session header on the character sheet's smoke card: name, reps/perfect/combo chips, growth, stamina and fatigue. */
    private void drawHeader(GuiGraphics g, int cx) {
        int w = 300;
        int h = 72;
        int x = cx - w / 2;
        int y = 6;
        GalacticUi.smoke(g, x, y, w, h, 20, 190);
        GalacticUi.outlined(g, font, Component.translatable(exercise.translationKey()), cx, y + 6, GalacticUi.GOLD, 1.5f);
        GalacticUi.rule(g, x + 8, y + 20, x + w);

        Component reps = Component.translatable("hud.dbgtraining.c.reps", state.reps());
        Component perf = Component.translatable("hud.dbgtraining.c.perfect", state.perfects());
        Component combo = Component.translatable("hud.dbgtraining.c.combo", state.combo());
        int total = GalacticUi.chipWidth(font, reps) + GalacticUi.chipWidth(font, perf) + GalacticUi.chipWidth(font, combo) + 8;
        int chipX = cx - total / 2;
        chipX += GalacticUi.chip(g, font, reps, chipX, y + 24, GalacticUi.TEXT) + 4;
        chipX += GalacticUi.chip(g, font, perf, chipX, y + 24, GalacticUi.GOLD_HI) + 4;
        GalacticUi.chip(g, font, combo, chipX, y + 24, state.combo() >= 5 ? GalacticUi.GOLD_HI : GalacticUi.MUTED);

        GalacticUi.outlined(g, font, Component.translatable("hud.dbgtraining.growth", TrainingRewards.formatGrowth(state.growth())),
                cx, y + 40, GalacticUi.GOOD, 1f);

        int barY = y + 54;
        int half = (w - 32) / 2;
        Component sta = Component.translatable("hud.dbgtraining.stamina");
        Component fat = Component.translatable("menu.dbgtraining.fatigue");
        int lx = x + 14;
        g.drawString(font, sta, lx, barY, GalacticUi.TEXT, true);
        GalacticUi.gauge(g, GalacticUi.GAUGE_STAMINA, lx + font.width(sta) + 5, barY + 1, half - font.width(sta) - 9, 6, state.staminaFraction());
        int rx = cx + 4;
        g.drawString(font, fat, rx, barY, GalacticUi.TEXT, true);
        GalacticUi.bar(g, rx + font.width(fat) + 5, barY + 1, half - font.width(fat) - 9, 6, state.fatigue() / 100f,
                TrainingMenuScreen.fatigueColor(state.fatigue()));
    }

    /** The plate every bar-style minigame sits on. */
    private void plate(GuiGraphics g, int cx, int y, int w) {
        // No backing panel: only the track itself, so the character stays visible.
    }

    private void drawRhythm(GuiGraphics g, int cx, int y) {
        int w = 240;
        int x0 = cx - w / 2;
        plate(g, cx, y, w);
        GalacticUi.inset(g, x0, y, w, 12);
        float half = 0.11f * zone;
        fillFrac(g, x0, y, w, 0.5f - half, 0.5f + half, 0xC03E8E5A);
        fillFrac(g, x0, y + 1, w, 0.5f - half * 0.35f, 0.5f + half * 0.35f, GalacticUi.GOLD, 10);
        marker(g, x0 + Math.round(markerPos() * w), y, repReady());
    }

    private void drawGauge(GuiGraphics g, int cx, int y, float[] band, int fillColor) {
        int w = 240;
        int x0 = cx - w / 2;
        plate(g, cx, y, w);
        GalacticUi.inset(g, x0, y, w, 12);
        fillFrac(g, x0, y, w, 0f, gauge, fillColor);
        fillFrac(g, x0, y + 1, w, 0f, gauge, GalacticUi.mix(fillColor, 0xFFFFFFFF, 0.35f), 1);
        fillFrac(g, x0, y, w, band[0], band[1], 0x703E8E5A);
        float mid = (band[0] + band[1]) / 2f;
        float q = (band[1] - band[0]) * 0.25f;
        fillFrac(g, x0, y, w, mid - q, mid + q, 0x80E8B840);
        int bx0 = x0 + Math.round(Math.max(0f, band[0]) * w);
        int bx1 = x0 + Math.round(Math.min(1f, band[1]) * w);
        g.fill(bx0, y - 3, bx0 + 1, y + 15, GalacticUi.GOLD_HI);
        g.fill(bx1 - 1, y - 3, bx1, y + 15, GalacticUi.GOLD_HI);
        if (!repReady() && !holding) {
            g.fill(x0, y, x0 + w, y + 12, 0x90000000);
        }
    }

    /** Cream pointer with a dark outline and a small arrow above, greyed while the rep cools down. */
    private static void marker(GuiGraphics g, int mx, int y, boolean ready) {
        int c = ready ? 0xFFFFF4D6 : 0xFF6A6A70;
        g.fill(mx - 2, y - 4, mx + 3, y + 16, GalacticUi.INK);
        g.fill(mx - 1, y - 3, mx + 2, y + 15, c);
        g.fill(mx - 3, y - 7, mx + 4, y - 6, c);
        g.fill(mx - 2, y - 6, mx + 3, y - 5, c);
        g.fill(mx - 1, y - 5, mx + 2, y - 4, c);
    }

    private void drawBalance(GuiGraphics g, int cx, int cy) {
        int scale = 44;
        float radius = balanceRadius();
        int outer = Math.round(radius * scale);
        int inner = Math.max(3, Math.round(radius * 0.4f * scale));
        int area = Math.round(1.6f * scale) + 10;
        com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw.fillEllipse(g, cx, cy, outer, outer,
                joltFlash > 0f ? 0x40E8735F : 0x283E8E5A);
        com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw.ellipse(g, cx, cy, outer, outer, 1.5f,
                joltFlash > 0f ? GalacticUi.BAD : 0xFF5FB070);
        com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw.fillEllipse(g, cx, cy, inner, inner, 0x50E8B840);
        com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw.ellipse(g, cx, cy, inner, inner, 1.2f, GalacticUi.GOLD_HI);
        g.fill(cx - area + 6, cy, cx + area - 6, cy + 1, 0x30FFFFFF);
        g.fill(cx, cy - area + 6, cx + 1, cy + area - 6, 0x30FFFFFF);
        int dx = cx + Math.round(dotX * scale);
        int dy = cy + Math.round(dotY * scale);
        com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw.fillEllipse(g, dx, dy, 5, 5, GalacticUi.INK);
        com.blockyfy.dbgalactic.client.screen.widget.ScreenDraw.fillEllipse(g, dx, dy, 4, 4, 0xFFFFF4D6);
        g.fill(dx - 2, dy - 2, dx, dy, 0xFFFFFFFF);
    }

    private void drawCadence(GuiGraphics g, int cx, int y) {
        int h = 96;
        int x0 = cx - 8;
        int y0 = y - h + 14;
        GalacticUi.inset(g, x0, y0, 16, h);
        float[] band = cadenceBand();
        g.fill(x0 + 1, y0 + Math.round((1 - band[1]) * h), x0 + 15, y0 + Math.round((1 - band[0]) * h), 0xC03E8E5A);
        int ly = y0 + Math.round((1 - Math.max(0, Math.min(1, level))) * h);
        g.fill(x0 - 5, ly - 2, x0 + 21, ly + 3, GalacticUi.INK);
        g.fill(x0 - 4, ly - 1, x0 + 20, ly + 2, 0xFFFFF4D6);
        GalacticUi.bar(g, cx + 22, y0 + h - 10, 44, 8, cycleProgress, GalacticUi.GOOD);
    }

    private static void fillFrac(GuiGraphics g, int x0, int y, int w, float a, float b, int color) {
        fillFrac(g, x0, y, w, a, b, color, 12);
    }

    private static void fillFrac(GuiGraphics g, int x0, int y, int w, float a, float b, int color, int h) {
        float lo = Math.max(0f, Math.min(1f, a));
        float hi = Math.max(0f, Math.min(1f, b));
        if (hi > lo) {
            g.fill(x0 + Math.round(lo * w), y, x0 + Math.round(hi * w), y + h, color);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, float r, int color) {
        int steps = 48;
        for (int i = 0; i < steps; i++) {
            double a = i * Math.PI * 2 / steps;
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + 2, y + 2, color);
        }
    }
}
