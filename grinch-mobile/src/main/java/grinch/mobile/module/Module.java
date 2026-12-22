package grinch.mobile.module;

import grinch.mobile.GrinchMod;
import grinch.mobile.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Base class for every Grinch Mobile module. */
public class Module {
    public final String id;
    public final String name;
    public final String description;
    public final Category category;
    public final List<Setting> settings = new ArrayList<>();
    public boolean favorite = false;

    private boolean enabled = false;
    private int bindKey = 0; // GLFW key code, 0 = none
    private boolean keyWasDown = false;

    public Module(String id, String name, String description, Category category) {
        this.id = id;
        this.name = name;
        this.description = description == null ? "" : description;
        this.category = category;
    }

    public Module add(Setting... list) {
        for (Setting s : list) settings.add(s);
        return this;
    }

    public Setting find(String settingId) {
        for (Setting s : settings) {
            if (s.id.equals(settingId)) return s;
        }
        return null;
    }

    public boolean b(String settingId) {
        Setting s = find(settingId);
        return s != null && s.boolValue;
    }

    public float f(String settingId) {
        Setting s = find(settingId);
        return s == null ? 0f : s.floatValue;
    }

    public int i(String settingId) {
        Setting s = find(settingId);
        return s == null ? 0 : s.intValue;
    }

    public int color(String settingId) {
        Setting s = find(settingId);
        return s == null ? 0xFFFFFFFF : s.colorValue;
    }

    public String str(String settingId) {
        Setting s = find(settingId);
        return s == null || s.stringValue == null ? "" : s.stringValue;
    }

    public String mode(String settingId) {
        Setting s = find(settingId);
        if (s == null || s.type != Setting.Type.ENUM) return "";
        return s.intValue >= 0 && s.intValue < s.options.length ? s.options[s.intValue] : "";
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        if (enabled == on) return;
        enabled = on;
        if (on) onEnable();
        else onDisable();
        GrinchMod.get().onModuleToggled(this);
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    /** Restores saved state without firing hooks (used by the config loader). */
    public void restoreEnabled(boolean on) {
        this.enabled = on;
    }

    public int getBindKey() {
        return bindKey;
    }

    public void setBindKey(int key) {
        this.bindKey = key;
        GrinchMod.get().config().scheduleSave();
    }

    public static String keyName(int key) {
        if (key <= 0) return "None";
        try {
            String name = org.lwjgl.glfw.GLFW.glfwGetKeyName(key, 0);
            if (name != null && !name.isBlank()) return name.toUpperCase(java.util.Locale.ROOT);
        } catch (Throwable ignored) {
        }
        return switch (key) {
            case org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE -> "SPACE";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_TAB -> "TAB";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER -> "ENTER";
            case org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE -> "ESC";
            default -> "KEY " + key;
        };
    }

    // ---- lifecycle hooks ----
    public void onEnable() {
    }

    public void onDisable() {
    }

    /** Called every client tick (20 per second) while the module is enabled. */
    public void onTick(Minecraft mc) {
    }

    /** Called every frame. draw with the 2D GUI graphics (already in screen coordinates). */
    public void onHud(GuiGraphics graphics, Minecraft mc, float tickDelta) {
    }
}
