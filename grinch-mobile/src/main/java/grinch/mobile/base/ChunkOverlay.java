package grinch.mobile.base;

import grinch.mobile.base.FindMath.Chunk;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.gui.GuiGraphics;

/** Draws chunk tiles, beams, tracers and labels for the base-finding modules. */
public final class ChunkOverlay {
    private ChunkOverlay() {
    }

    /** Draws a 16x16 chunk tile at the given Y. Optionally draws a 16-high box. */
    public static boolean tile(GuiGraphics g, Chunk c, double height, int color, boolean box, boolean bright) {
        if (!FindMath.validChunk(c)) return false;
        double x0 = c.x() * 16.0, z0 = c.z() * 16.0, x1 = x0 + 16.0, z1 = z0 + 16.0;
        Render.ScreenPos p0 = Render.project(x0, height, z0);
        Render.ScreenPos p1 = Render.project(x0, height, z1);
        Render.ScreenPos p2 = Render.project(x1, height, z1);
        Render.ScreenPos p3 = Render.project(x1, height, z0);
        if (!p0.visible || !p1.visible || !p2.visible || !p3.visible) return false;
        float minX = Math.min(Math.min(p0.x, p1.x), Math.min(p2.x, p3.x));
        float maxX = Math.max(Math.max(p0.x, p1.x), Math.max(p2.x, p3.x));
        float minY = Math.min(Math.min(p0.y, p1.y), Math.min(p2.y, p3.y));
        float maxY = Math.max(Math.max(p0.y, p1.y), Math.max(p2.y, p3.y));
        Render.fill(g, minX, minY, maxX, maxY, Palette.alpha(color, bright ? 75 : 26));
        float lineWidth = bright ? 1.7f : 1f;
        int lineCol = Palette.alpha(color, bright ? 240 : 110);
        Render.line(g, p0.x, p0.y, p1.x, p1.y, lineCol, lineWidth);
        Render.line(g, p1.x, p1.y, p2.x, p2.y, lineCol, lineWidth);
        Render.line(g, p2.x, p2.y, p3.x, p3.y, lineCol, lineWidth);
        Render.line(g, p3.x, p3.y, p0.x, p0.y, lineCol, lineWidth);
        if (box) {
            Render.ScreenPos u0 = Render.project(x0, height + 16.0, z0);
            Render.ScreenPos u1 = Render.project(x0, height + 16.0, z1);
            Render.ScreenPos u2 = Render.project(x1, height + 16.0, z1);
            Render.ScreenPos u3 = Render.project(x1, height + 16.0, z0);
            if (u0.visible && u1.visible && u2.visible && u3.visible) {
                int topCol = Palette.alpha(color, 150);
                Render.line(g, u0.x, u0.y, u1.x, u1.y, topCol, 1f);
                Render.line(g, u1.x, u1.y, u2.x, u2.y, topCol, 1f);
                Render.line(g, u2.x, u2.y, u3.x, u3.y, topCol, 1f);
                Render.line(g, u3.x, u3.y, u0.x, u0.y, topCol, 1f);
                int sideCol = Palette.alpha(color, 100);
                Render.line(g, p0.x, p0.y, u0.x, u0.y, sideCol, 1f);
                Render.line(g, p1.x, p1.y, u1.x, u1.y, sideCol, 1f);
                Render.line(g, p2.x, p2.y, u2.x, u2.y, sideCol, 1f);
                Render.line(g, p3.x, p3.y, u3.x, u3.y, sideCol, 1f);
            }
        }
        return true;
    }

    /** Vertical beam at a chunk's center. */
    public static void beam(GuiGraphics g, Chunk c, double height, int color) {
        double x = c.x() * 16.0 + 8.0, z = c.z() * 16.0 + 8.0;
        Render.ScreenPos a = Render.project(x, height, z);
        Render.ScreenPos b = Render.project(x, height + 96.0, z);
        if (a.visible && b.visible) {
            Render.line(g, a.x, a.y, b.x, b.y, Palette.alpha(color, 170), 2f);
        }
    }

    /** Line from the crosshair to a world point. */
    public static void tracer(GuiGraphics g, double x, double y, double z, int color, float thickness) {
        Render.ScreenPos p = Render.project(x, y, z);
        if (!p.visible) return;
        Render.line(g, Render.width() / 2f, Render.height() / 2f, p.x, p.y, color, thickness);
    }

    /** Small dark label with the colored text. */
    public static void label(GuiGraphics g, String text, float x, float y, int color, boolean centered) {
        int w = Render.textWidth(text);
        float lx = centered ? x - w / 2f : x;
        Render.fill(g, lx - 4, y - 2, lx + w + 4, y + 10, 0xDC111116);
        Render.outline(g, lx - 4, y - 2, w + 8, 12, Palette.alpha(color, 120), 1f);
        Render.text(g, text, lx, y, color);
    }
}
