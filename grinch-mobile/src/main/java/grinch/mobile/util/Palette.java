package grinch.mobile.util;

/** Shared colours and small colour helpers (ARGB). */
public final class Palette {
    public static final int ACCENT = 0xFF9B6BFF;
    public static final int BG0 = 0xFF111116;
    public static final int BG1 = 0xFF1A1A22;
    public static final int BG2 = 0xFF23232E;
    public static final int BG3 = 0xFF2E2E3C;
    public static final int OUTLINE = 0xFF3A3A4C;
    public static final int TEXT = 0xFFF2F2F7;
    public static final int TEXT_DIM = 0xFFA5A5B8;
    public static final int GREEN = 0xFF4ADE80;
    public static final int RED = 0xFFF87171;
    public static final int YELLOW = 0xFFFACC15;
    public static final int ORANGE = 0xFFFB923C;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int BLACK = 0xFF000000;

    private Palette() {
    }

    public static int alpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    public static int withAlpha(int argb, float alpha01) {
        return alpha(argb, Math.round(Math.max(0f, Math.min(1f, alpha01)) * 255f));
    }

    public static int opaque(int argb) {
        return argb | 0xFF000000;
    }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int al = Math.round(aa + (ba - aa) * t);
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    /** HSV hue 0..1 -> opaque accent colour, used by the "Theme color" setting. */
    public static int hueColor(float hue) {
        float h = ((hue % 1f) + 1f) % 1f * 6f;
        int sector = (int) h;
        float frac = h - sector;
        float q = 1f - frac;
        float r, g, b;
        switch (sector % 6) {
            case 0 -> { r = 1f; g = frac; b = 0f; }
            case 1 -> { r = q; g = 1f; b = 0f; }
            case 2 -> { r = 0f; g = 1f; b = frac; }
            case 3 -> { r = 0f; g = q; b = 1f; }
            case 4 -> { r = frac; g = 0f; b = 1f; }
            default -> { r = 1f; g = 0f; b = q; }
        }
        return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }
}
