package grinch.mobile.module.impl;

import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** Port of Grinch Radar: a small rotating radar in the corner of the screen. */
public class RadarModule extends Module {
    public RadarModule() {
        super("radar", "Radar", "Shows nearby players and mobs in a small corner radar", Category.BASE_FINDING);
        add(
            Setting.enumSetting("target-type", "Target type", new String[]{"Players", "Entities", "All"}, 2, "Type of entities to show"),
            Setting.floatSlider("distance", "Distance", 96f, 16f, 256f, 1f, 0, "Distance in blocks that the radar scans"),
            Setting.floatSlider("scale", "Scale", 1.0f, 0.5f, 1.5f, 0.05f, 2, "Scale of the radar"),
            Setting.bool("theme", "Theme color", true, "Use the GUI theme color for players"),
            Setting.color("color", "Color", 0xFF9B6BFF, "Player color when theme color is off")
        );
    }

    private static boolean match(Entity e, String type) {
        return switch (type) {
            case "Players" -> e instanceof Player;
            case "Entities" -> e instanceof Enemy || e instanceof Animal;
            default -> true;
        };
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        if (mc.level == null || mc.player == null) return;
        int sw = Render.width(), sh = Render.height();
        float radius = 62f * f("scale");
        radius = Math.min(radius, Math.min(sw, sh) * 0.28f);
        if (radius < 24f) return;
        float x = sw - radius * 2f - 8f;
        float y = sh - radius * 2f - 8f;
        float cx = x + radius, cy = y + radius;
        float dist = Math.max(4f, f("distance"));
        String type = mode("target-type");
        int playerCol = b("theme") ? Palette.hueColor(HudModule.hue()) : Palette.opaque(color("color"));

        Render.fill(g, x, y, x + radius * 2f, y + radius * 2f, 0xB0111116);
        Render.outline(g, x, y, radius * 2f, radius * 2f, 0xCC2E2E3C, 1f);
        Render.line(g, x, cy, x + radius * 2f, cy, 0x33FFFFFF, 1f);
        Render.line(g, cx, y, cx, y + radius * 2f, 0x33FFFFFF, 1f);

        float yaw = (float) Math.toRadians(mc.player.getYRot());
        float sin = (float) Math.sin(yaw), cos = (float) Math.cos(yaw);
        double px = mc.player.getX(), pz = mc.player.getZ();

        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || !(e instanceof LivingEntity le) || !le.isAlive() || le.isDeadOrDying()) continue;
            if (!match(e, type)) continue;
            if (e instanceof Player p && p.isSpectator()) continue;
            double dx = e.getX() - px, dz = e.getZ() - pz;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > dist) continue;
            float sx = (float) (-dx * cos - dz * sin);
            float sy = (float) (dx * sin - dz * cos);
            float scale = (float) (d / dist) * radius;
            float mx = cx + (sx / Math.max(0.001f, (float) d)) * scale;
            float my = cy + (sy / Math.max(0.001f, (float) d)) * scale;
            int col;
            if (e instanceof Player) col = playerCol;
            else if (e instanceof Enemy) col = Palette.RED;
            else if (e instanceof Animal) col = Palette.GREEN;
            else col = Palette.YELLOW;
            float dot = e instanceof Player ? 3.5f : 2.5f;
            Render.fill(g, mx - dot, my - dot, mx + dot, my + dot, col);
        }
        // self marker
        Render.fill(g, cx - 2.5f, cy - 2.5f, cx + 2.5f, cy + 2.5f, Palette.WHITE);
        Render.text(g, "RADAR " + Math.round(dist) + "m", x + 4, y + 4, Palette.TEXT_DIM);
    }
}
