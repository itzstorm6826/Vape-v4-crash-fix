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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Port of Grinch Player ESP: boxes, health bar, skeleton, armour and name labels. */
public class PlayerEspModule extends Module {
    public PlayerEspModule() {
        super("player-esp", "Player ESP", "Draws boxes, health and names around other players", Category.BASE_FINDING);
        add(
            Setting.floatSlider("range", "Range", 12f, 0f, 64f, 1f, 0, "Maximum range in chunks. 0 = all players"),
            Setting.bool("invisibles", "Invisibles", true, "Also draw ESP for invisible players"),
            Setting.bool("box", "Box", true, "Draw a box around the player"),
            Setting.enumSetting("box-mode", "Box mode", new String[]{"2D fill", "2D outline", "3D fill", "3D outline"}, 1, "Type of box"),
            Setting.floatSlider("box-thickness", "Box thickness", 1.0f, 0.5f, 3.0f, 0.5f, 1, "Thickness of the box outline"),
            Setting.bool("health-bar", "Health bar", true, "Bar on the side of the box that shows health"),
            Setting.bool("show-armour", "Show armour", false, "Show armour points next to the name"),
            Setting.bool("show-held-item", "Show held item", false, "Show the name of the held item"),
            Setting.bool("show-distance", "Show distance", true, "Show distance next to the name"),
            Setting.bool("skeleton", "Skeleton", false, "Draw a simple stick figure inside the box"),
            Setting.bool("tracers", "Tracers", false, "Draw a line from the crosshair to each player"),
            Setting.bool("theme", "Theme color", true, "Use the GUI theme color"),
            Setting.color("color", "Color", 0xFF9B6BFF, "Color used when theme color is off")
        );
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        if (mc.level == null || mc.player == null) return;
        float maxDist = f("range") <= 0f ? 1.0e9f : f("range") * 16f;
        boolean invisibles = b("invisibles");
        boolean boxOn = b("box");
        String boxMode = mode("box-mode");
        float thickness = f("box-thickness");
        int accent = b("theme") ? Palette.hueColor(HudModule.hue()) : Palette.opaque(color("color"));
        float cx = Render.width() / 2f, cy = Render.height() / 2f;
        float now = (System.currentTimeMillis() % 100000L) / 1000f;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Player player) || entity == mc.player) continue;
            if (!player.isAlive() || player.isDeadOrDying() || player.isSpectator()) continue;
            if (player.isInvisible() && !invisibles) continue;
            double dist = mc.player.distanceTo(player);
            if (dist > maxDist) continue;
            AABB box = player.getBoundingBox();
            Render.ScreenPos[] corners = AbstractBlockEspModule.projectBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
            if (corners == null) continue;
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (Render.ScreenPos c : corners) {
                minX = Math.min(minX, c.x);
                maxX = Math.max(maxX, c.x);
                minY = Math.min(minY, c.y);
                maxY = Math.max(maxY, c.y);
            }
            float w = Math.max(2f, maxX - minX), h = Math.max(4f, maxY - minY);
            int col = accent;

            if (boxOn) {
                if (boxMode.equals("3D outline")) {
                    drawBox3D(g, corners, col, thickness);
                } else if (boxMode.equals("2D fill")) {
                    Render.fill(g, minX, minY, maxX, maxY, Palette.alpha(col, 0x30));
                    Render.outline(g, minX, minY, w, h, col, 1f);
                } else if (boxMode.equals("3D fill")) {
                    Render.fill(g, minX, minY, maxX, maxY, Palette.alpha(col, 0x26));
                    Render.outline(g, minX, minY, w, h, col, 1f);
                } else {
                    Render.outline(g, minX, minY, w, h, col, thickness);
                }
            }

            if (b("health-bar")) {
                float frac = Math.max(0f, Math.min(1f, player.getHealth() / Math.max(1f, player.getMaxHealth())));
                int hc = Palette.lerp(Palette.RED, Palette.GREEN, frac);
                Render.fill(g, maxX + 3, minY, maxX + 7, maxY, 0x99000000);
                Render.fill(g, maxX + 3, maxY - h * frac, maxX + 7, maxY, hc);
            }

            if (b("skeleton")) {
                float midX = minX + w * 0.5f;
                Render.line(g, midX, minY + h * 0.22f, midX, minY + h * 0.52f, col, 1.4f);
                float swing = (float) Math.sin(now * 6f) * w * 0.12f;
                Render.line(g, midX, minY + h * 0.26f, minX + w * 0.2f + swing, minY + h * 0.5f, col, 1.2f);
                Render.line(g, midX, minY + h * 0.26f, maxX - w * 0.2f - swing, minY + h * 0.5f, col, 1.2f);
                Render.line(g, midX, minY + h * 0.52f, midX - w * 0.16f + swing, maxY, col, 1.2f);
                Render.line(g, midX, minY + h * 0.52f, midX + w * 0.16f - swing, maxY, col, 1.2f);
                Render.outline(g, midX - h * 0.08f, minY + h * 0.05f, h * 0.16f, h * 0.14f, col, 1.2f);
            }

            StringBuilder label = new StringBuilder(player.getName().getString());
            if (b("show-armour")) label.append("  AR").append(player.getArmorValue());
            if (b("show-held-item") && player instanceof LivingEntity le && !le.getMainHandItem().isEmpty()) {
                label.append("  ").append(le.getMainHandItem().getHoverName().getString());
            }
            if (b("show-distance")) label.append("  ").append(String.format(java.util.Locale.ROOT, "%.1fm", dist));
            String text = label.toString();
            int tw = Render.textWidth(text);
            Render.fill(g, minX - 2, minY - 13, minX + tw + 4, minY - 1, 0xAA111111);
            Render.text(g, text, minX, minY - 11, col);

            if (b("tracers")) {
                Render.line(g, cx, cy, (minX + maxX) / 2f, minY + h * 0.4f, col, 1.3f);
            }
        }
    }

    /** Corner order from projectBox: index = xi * 4 + yi * 2 + zi. */
    public static void drawBox3D(GuiGraphics g, Render.ScreenPos[] c, int col, float thickness) {
        int[][] edges = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7},
            {0, 2}, {1, 3}, {4, 6}, {5, 7},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };
        for (int[] e : edges) {
            Render.ScreenPos a = c[e[0]], b = c[e[1]];
            if (!a.visible || !b.visible) continue;
            Render.line(g, a.x, a.y, b.x, b.y, col, thickness);
        }
    }
}
