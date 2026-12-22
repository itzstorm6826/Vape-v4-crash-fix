package grinch.mobile.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

/** Screen-space drawing helpers. All coordinates are GUI coordinates. */
public final class Render {
    public static final class ScreenPos {
        public final float x, y;
        public final boolean visible;

        ScreenPos(float x, float y, boolean visible) {
            this.x = x;
            this.y = y;
            this.visible = visible;
        }
    }

    private static final ScreenPos OFFSCREEN = new ScreenPos(0f, 0f, false);

    private Render() {
    }

    public static Minecraft mc() {
        return Minecraft.getInstance();
    }

    public static int width() {
        return mc().getWindow().getGuiScaledWidth();
    }

    public static int height() {
        return mc().getWindow().getGuiScaledHeight();
    }

    /** Projects a world point into GUI screen coordinates. */
    public static ScreenPos project(double x, double y, double z) {
        Minecraft mc = mc();
        if (mc.gameRenderer == null) return OFFSCREEN;
        Vec3 ndc;
        try {
            ndc = mc.gameRenderer.projectPointToScreen(new Vec3(x, y, z));
        } catch (Throwable t) {
            return OFFSCREEN;
        }
        if (ndc == null || !Double.isFinite(ndc.x) || !Double.isFinite(ndc.y) || !Double.isFinite(ndc.z)) {
            return OFFSCREEN;
        }
        // Behind the camera or outside the depth range: do not draw.
        if (ndc.z < -1.0 || ndc.z > 1.0) return OFFSCREEN;
        if (Math.abs(ndc.x) > 3.0 || Math.abs(ndc.y) > 3.0) return OFFSCREEN;
        float gw = mc.getWindow().getGuiScaledWidth();
        float gh = mc.getWindow().getGuiScaledHeight();
        float sx = (float) ((ndc.x * 0.5 + 0.5) * gw);
        float sy = (float) ((1.0 - (ndc.y * 0.5 + 0.5)) * gh);
        return new ScreenPos(sx, sy, true);
    }

    public static void fill(GuiGraphics g, float x1, float y1, float x2, float y2, int color) {
        int ix1 = Math.round(Math.min(x1, x2));
        int iy1 = Math.round(Math.min(y1, y2));
        int ix2 = Math.round(Math.max(x1, x2));
        int iy2 = Math.round(Math.max(y1, y2));
        if (ix2 <= ix1 || iy2 <= iy1) return;
        g.fill(ix1, iy1, ix2, iy2, color);
    }

    public static void outline(GuiGraphics g, float x, float y, float w, float h, int color, float thickness) {
        float t = Math.max(1f, thickness);
        fill(g, x, y, x + w, y + t, color);
        fill(g, x, y + h - t, x + w, y + h, color);
        fill(g, x, y + t, x + t, y + h - t, color);
        fill(g, x + w - t, y + t, x + w, y + h - t, color);
    }

    public static void line(GuiGraphics g, float x1, float y1, float x2, float y2, int color, float thickness) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.05f || !Float.isFinite(len) || len > 20000f) return;
        float t = Math.max(1f, thickness);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x1, y1);
        pose.rotate((float) Math.atan2(dy, dx));
        int ix = (int) Math.ceil(len);
        int half = Math.max(1, (int) Math.ceil(t / 2f));
        g.fill(0, -half, ix, half, color);
        pose.popMatrix();
    }

    public static void box(GuiGraphics g, float x, float y, float w, float h, int fillColor, int lineColor, float thickness, float rounding) {
        if (w <= 0 || h <= 0) return;
        if ((fillColor >>> 24) != 0) fill(g, x, y, x + w, y + h, fillColor);
        if ((lineColor >>> 24) != 0) outline(g, x, y, w, h, lineColor, thickness);
    }

    public static int text(GuiGraphics g, String text, float x, float y, int color) {
        g.drawString(mc().font, text, Math.round(x), Math.round(y), color, false);
        return Math.round(x) + mc().font.width(text);
    }

    public static int textShadow(GuiGraphics g, String text, float x, float y, int color) {
        g.drawString(mc().font, text, Math.round(x), Math.round(y), color, true);
        return Math.round(x) + mc().font.width(text);
    }

    public static int textWidth(String text) {
        return mc().font.width(text);
    }

    public static int textHeight() {
        return mc().font.lineHeight;
    }

    public static void textCentered(GuiGraphics g, String text, float cx, float y, int color) {
        text(g, text, cx - textWidth(text) / 2f, y, color);
    }

    public static void textRight(GuiGraphics g, String text, float rightX, float y, int color) {
        text(g, text, rightX - textWidth(text), y, color);
    }

    public static void textShadowCentered(GuiGraphics g, String text, float cx, float y, int color) {
        textShadow(g, text, cx - textWidth(text) / 2f, y, color);
    }
}
