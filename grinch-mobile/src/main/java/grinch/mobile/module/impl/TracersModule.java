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

/** Port of Grinch Tracers: lines from the crosshair to players (and optionally mobs). */
public class TracersModule extends Module {
    public TracersModule() {
        super("tracers", "Tracers", "Draws lines from the crosshair to players and mobs", Category.BASE_FINDING);
        add(
            Setting.enumSetting("mode", "Mode", new String[]{"Line", "Indicator"}, 0, "Style of tracers"),
            Setting.enumSetting("targets", "Targets", new String[]{"Players", "Players + Mobs"}, 0, "Which entities to draw"),
            Setting.floatSlider("range", "Range", 0f, 0f, 64f, 1f, 0, "Maximum range in chunks. 0 = all"),
            Setting.bool("invisibles", "Invisibles", true, "Render tracers for invisible players"),
            Setting.floatSlider("thickness", "Thickness", 1.5f, 0.5f, 4.0f, 0.25f, 2, "Line thickness"),
            Setting.bool("theme", "Theme color", true, "Use the GUI theme color for players"),
            Setting.color("color", "Color", 0xFF9B6BFF, "Player color when theme color is off")
        );
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        if (mc.level == null || mc.player == null) return;
        float maxDist = f("range") <= 0f ? 1.0e9f : f("range") * 16f;
        boolean invisibles = b("invisibles");
        boolean mobs = mode("targets").equals("Players + Mobs");
        boolean line = mode("mode").equals("Line");
        float thickness = f("thickness");
        int playerColor = b("theme") ? Palette.hueColor(HudModule.hue()) : Palette.opaque(color("color"));
        float cx = Render.width() / 2f, cy = Render.height() / 2f;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || !(entity instanceof LivingEntity living) || !living.isAlive() || living.isDeadOrDying()) continue;
            int col;
            if (entity instanceof Player player) {
                if (player.isSpectator()) continue;
                if (player.isInvisible() && !invisibles) continue;
                col = playerColor;
            } else if (mobs && (entity instanceof Enemy || entity instanceof Animal)) {
                if (entity.isInvisible()) continue;
                col = entity instanceof Enemy ? Palette.RED : Palette.GREEN;
            } else {
                continue;
            }
            double dist = mc.player.distanceTo(entity);
            if (dist > maxDist || dist < 1.0) continue;
            Render.ScreenPos sp = Render.project(entity.getX(), entity.getY() + entity.getBoundingBox().getYsize() * 0.5, entity.getZ());
            if (!sp.visible) continue;
            if (Math.abs(sp.x - cx) < 6 && Math.abs(sp.y - cy) < 6) continue;
            if (line) {
                Render.line(g, cx, cy, sp.x, sp.y, col, thickness);
            } else {
                Render.fill(g, sp.x - 3, sp.y - 3, sp.x + 3, sp.y + 3, col);
                Render.outline(g, sp.x - 4, sp.y - 4, 8, 8, 0xAA000000, 1f);
            }
        }
    }
}
