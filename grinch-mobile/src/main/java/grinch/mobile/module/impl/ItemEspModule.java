package grinch.mobile.module.impl;

import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** Port of Grinch Item ESP: highlights valuables lying on the ground. */
public class ItemEspModule extends Module {
    public ItemEspModule() {
        super("item-esp", "Item ESP", "Highlights valuable items on the ground", Category.BASE_FINDING);
        add(
            Setting.enumSetting("mode", "Mode", new String[]{"Fill", "Outline"}, 0, "Type of ESP to render"),
            Setting.floatSlider("range", "Range", 8f, 0f, 64f, 1f, 0, "Maximum range in chunks. 0 = all items"),
            Setting.bool("show-stack-size", "Show stack size", true, "Draw the stack sizes"),
            Setting.bool("emeralds", "Emeralds", true, "Draw ESP for emeralds"),
            Setting.bool("diamonds", "Diamonds", true, "Draw ESP for diamonds"),
            Setting.bool("gold-ingots", "Gold ingots", true, "Draw ESP for gold ingots"),
            Setting.bool("iron-ingots", "Iron ingots", true, "Draw ESP for iron ingots"),
            Setting.bool("golden-apples", "Golden apples", true, "Draw ESP for golden apples"),
            Setting.bool("weapons", "Weapons", true, "Draw ESP for swords and axes"),
            Setting.bool("theme", "Theme color", true, "Use the GUI theme color"),
            Setting.color("color", "Color", 0xFF9B6BFF, "Color used when theme color is off")
        );
    }

    private boolean wantItem(String name) {
        if (b("emeralds") && name.contains("emerald")) return true;
        if (b("diamonds") && name.contains("diamond")) return true;
        if (b("gold-ingots") && name.contains("gold_ingot")) return true;
        if (b("iron-ingots") && name.contains("iron_ingot")) return true;
        if (b("golden-apples") && name.contains("golden_apple")) return true;
        return b("weapons") && (name.contains("sword") || name.contains("axe"));
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        if (mc.level == null || mc.player == null) return;
        float maxDist = f("range") <= 0f ? 1.0e9f : f("range") * 16f;
        boolean fill = mode("mode").equals("Fill");
        int col = b("theme") ? Palette.hueColor(HudModule.hue()) : Palette.opaque(color("color"));
        boolean stackSize = b("show-stack-size");

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || !item.isAlive()) continue;
            ItemStack stack = item.getItem();
            if (stack.isEmpty()) continue;
            String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            if (!wantItem(path)) continue;
            double dist = mc.player.distanceTo(item);
            if (dist > maxDist) continue;
            Render.ScreenPos[] c = AbstractBlockEspModule.projectBox(item.getX() - 0.2, item.getY() - 0.15, item.getZ() - 0.2,
                item.getX() + 0.2, item.getY() + 0.25, item.getZ() + 0.2);
            if (c == null) continue;
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (Render.ScreenPos p : c) {
                minX = Math.min(minX, p.x);
                maxX = Math.max(maxX, p.x);
                minY = Math.min(minY, p.y);
                maxY = Math.max(maxY, p.y);
            }
            float w = Math.max(3f, maxX - minX), h = Math.max(3f, maxY - minY);
            if (fill) {
                Render.fill(g, minX, minY, maxX, maxY, Palette.alpha(col, 0x30));
                Render.outline(g, minX, minY, w, h, col, 1f);
            } else {
                Render.outline(g, minX, minY, w, h, col, 1.2f);
            }
            String label = stack.getHoverName().getString();
            if (stackSize && stack.getCount() > 1) label += " x" + stack.getCount();
            Render.fill(g, minX - 2, minY - 12, minX + Render.textWidth(label) + 3, minY - 1, 0x99111111);
            Render.text(g, label, minX, minY - 10, Palette.TEXT);
        }
    }
}
