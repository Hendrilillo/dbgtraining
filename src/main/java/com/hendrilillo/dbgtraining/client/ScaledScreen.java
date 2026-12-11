package com.hendrilillo.dbgtraining.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A screen that always fits, whatever Minecraft's GUI scale and window size.
 *
 * Each screen is laid out for a design size. When the scaled window is smaller than that
 * (a big GUI scale, a small window), the whole screen is drawn smaller to fit and the mouse
 * is mapped back, so buttons, hover and tooltips line up. When there is room, nothing changes:
 * the game's own GUI scale decides the size as usual.
 */
public abstract class ScaledScreen extends Screen {

    private final int designW;
    private final int designH;
    /** 1 = normal; below 1 when the screen had to shrink to fit. */
    protected float uiScale = 1f;

    protected ScaledScreen(Component title, int designW, int designH) {
        super(title);
        this.designW = designW;
        this.designH = designH;
    }

    private int virtW = -1;
    private int virtH = -1;

    /**
     * Minecraft sets width/height to the real scaled window, then calls this. Work out the
     * fit, switch width/height to the virtual size and lay out in it. A rebuild of the widgets
     * calls this again with the virtual size already in place: keep the scale then.
     */
    @Override
    protected final void init() {
        if (width != virtW || height != virtH) {
            uiScale = Math.min(1f, Math.min(width / (float) designW, height / (float) designH));
            width = (int) Math.floor(width / uiScale);
            height = (int) Math.floor(height / uiScale);
            virtW = width;
            virtH = height;
        }
        layout();
    }

    /** What init() used to do: build the widgets, in the virtual width/height. */
    protected abstract void layout();

    private double v(double real) {
        return real / uiScale;
    }

    private net.minecraft.client.gui.components.Tooltip pendingTooltip;
    private net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner pendingPositioner;

    /** Draws the screen, scaled to fit; mouse coordinates passed on are in the virtual size. */
    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int vx = (int) v(mouseX);
        int vy = (int) v(mouseY);
        g.pose().pushPose();
        if (uiScale < 1f) {
            g.pose().scale(uiScale, uiScale, 1f);
        }
        pendingTooltip = null;
        drawScaled(g, vx, vy, partialTick);
        // Widget tooltips are drawn here, inside the scale, so they sit next to their widget.
        if (pendingTooltip != null && minecraft != null) {
            g.renderTooltip(font, pendingTooltip.toCharSequence(minecraft), pendingPositioner, vx, vy);
        }
        g.pose().popPose();
    }

    /** The screen's own drawing (what render() used to be), in the virtual size. */
    protected abstract void drawScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick);

    /** Draws the widgets (Screen.render). */
    protected void renderWidgets(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void setTooltipForNextRenderPass(net.minecraft.client.gui.components.Tooltip tooltip,
                                            net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner,
                                            boolean focused) {
        if (pendingTooltip == null || focused) {
            pendingTooltip = tooltip;
            pendingPositioner = positioner;
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(v(x), v(y), button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return super.mouseReleased(v(x), v(y), button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return super.mouseDragged(v(x), v(y), button, v(dx), v(dy));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        return super.mouseScrolled(v(x), v(y), delta);
    }

    @Override
    public void mouseMoved(double x, double y) {
        super.mouseMoved(v(x), v(y));
    }
}
