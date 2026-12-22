package grinch.mobile.module.impl;

import grinch.mobile.GrinchMod;
import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Watermark, active module list, FPS counter and GUI theme hue. */
public class HudModule extends Module {
    public HudModule() {
        super("hud", "HUD", "Shows the Grinch watermark and the list of enabled modules", Category.VISUAL);
        add(
            Setting.bool("hud-watermark", "Watermark", true, "Show the client watermark"),
            Setting.bool("hud-module-list", "Module list", true, "Show a list of active modules"),
            Setting.bool("hud-fps", "FPS counter", false, "Show an FPS counter"),
            Setting.bool("hud-lower-case", "Lower case", false, "Use lower case text in the HUD"),
            Setting.bool("hud-background", "Background", true, "Draw a dark background behind the module list"),
            Setting.floatSlider("hud-scale", "Scale", 1.0f, 0.75f, 1.5f, 0.05f, 2, "Scale of the HUD text"),
            Setting.floatSlider("options-gui-hue", "GUI hue", 0.73f, 0.0f, 1.0f, 0.01f, 2, "Hue used by the theme-colored HUD and overlays")
        );
    }

    public static float hue() {
        Module hud = GrinchMod.get().modules().byId("hud");
        return hud == null ? 0.73f : hud.f("options-gui-hue");
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        float scale = f("hud-scale");
        boolean lower = b("hud-lower-case");
        int accent = Palette.hueColor(hue());
        int sw = Render.width();
        int sh = Render.height();

        if (b("hud-watermark")) {
            String name = "GRINCH";
            String ver = " 1.0 mobile";
            if (lower) {
                name = name.toLowerCase(Locale.ROOT);
                ver = ver.toLowerCase(Locale.ROOT);
            }
            int w = Math.round(Render.textWidth(name + ver) * scale);
            int h = Math.round(11 * scale) + 8;
            Render.fill(g, 6, 6, 10 + w + 8, 6 + h, 0xAA111116);
            Render.fill(g, 6, 6, 9, 6 + h, accent);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(15, 10);
            pose.scale(scale, scale);
            Render.textShadow(g, name, 0, 0, accent);
            Render.textShadow(g, ver, Render.textWidth(name), 0, Palette.TEXT_DIM);
            pose.popMatrix();
        }

        if (b("hud-module-list")) {
            List<String> names = new ArrayList<>();
            for (Module m : GrinchMod.get().modules().all()) {
                if (!m.isEnabled() || m == this || m.id.equals("radar")) continue;
                names.add(lower ? m.name.toLowerCase(Locale.ROOT) : m.name);
            }
            names.sort(Comparator.comparingInt(Render::textWidth).reversed());
            int y = 26;
            for (String line : names) {
                int tw = Math.round(Render.textWidth(line) * scale);
                int th = Math.round(11 * scale);
                int right = sw - 4;
                if (b("hud-background")) {
                    Render.fill(g, right - tw - 8, y, right, y + th + 4, 0x88111116);
                    Render.fill(g, right - 2, y, right, y + th + 4, accent);
                }
                var pose = g.pose();
                pose.pushMatrix();
                pose.translate(right - tw - 5, y + 2);
                pose.scale(scale, scale);
                Render.textShadow(g, line, 0, 0, Palette.TEXT);
                pose.popMatrix();
                y += th + 6;
            }
        }

        if (b("hud-fps")) {
            String fps = "FPS " + mc.getFps();
            Render.textShadow(g, fps, 8, sh - 14, Palette.TEXT);
        }
    }
}
