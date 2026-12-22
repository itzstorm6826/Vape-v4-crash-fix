package grinch.mobile.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import grinch.mobile.GrinchMod;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Saves and loads module state, settings and binds to config/grinchmobile/config.json. */
public final class ConfigManager {
    private final Path file;
    private long saveAt = 0L;
    private boolean dirty = false;

    public ConfigManager() {
        this.file = FabricLoader.getInstance().getConfigDir().resolve("grinchmobile").resolve("config.json");
    }

    public void load() {
        try {
            if (!Files.exists(file)) return;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            JsonObject modules = root.has("modules") ? root.getAsJsonObject("modules") : null;
            if (modules == null) return;
            for (Module m : GrinchMod.get().modules().all()) {
                if (!modules.has(m.id)) continue;
                JsonObject obj = modules.getAsJsonObject(m.id);
                if (obj.has("enabled")) {
                    // Set the field without firing enable hooks during load; hooks run after init.
                    m.restoreEnabled(obj.get("enabled").getAsBoolean());
                }
                if (obj.has("bind")) m.setBindKey(obj.get("bind").getAsInt());
                if (obj.has("favorite")) m.favorite = obj.get("favorite").getAsBoolean();
                JsonObject settings = obj.has("settings") ? obj.getAsJsonObject("settings") : null;
                if (settings == null) continue;
                for (Setting s : m.settings) {
                    if (!settings.has(s.id)) continue;
                    JsonElement v = settings.get(s.id);
                    switch (s.type) {
                        case BOOL -> s.boolValue = v.getAsBoolean();
                        case FLOAT -> s.floatValue = Setting.clamp(v.getAsFloat(), s.min, s.max);
                        case INT -> s.intValue = Math.max((int) s.min, Math.min((int) s.max, v.getAsInt()));
                        case ENUM -> s.intValue = Math.max(0, Math.min(s.options.length - 1, v.getAsInt()));
                        case COLOR -> s.colorValue = v.getAsInt();
                        case STRING -> s.stringValue = v.getAsString();
                    }
                }
            }
        } catch (Exception e) {
            GrinchMod.LOGGER.error("Could not load Grinch Mobile config", e);
        }
    }

    public void scheduleSave() {
        dirty = true;
        saveAt = System.currentTimeMillis() + 1500L;
    }

    public void tick() {
        if (dirty && System.currentTimeMillis() >= saveAt) save();
    }

    public void save() {
        dirty = false;
        try {
            JsonObject root = new JsonObject();
            root.addProperty("version", 1);
            JsonObject modules = new JsonObject();
            for (Module m : GrinchMod.get().modules().all()) {
                JsonObject obj = new JsonObject();
                obj.addProperty("enabled", m.isEnabled());
                obj.addProperty("bind", m.getBindKey());
                obj.addProperty("favorite", m.favorite);
                JsonObject settings = new JsonObject();
                for (Setting s : m.settings) {
                    switch (s.type) {
                        case BOOL -> settings.addProperty(s.id, s.boolValue);
                        case FLOAT -> settings.addProperty(s.id, s.floatValue);
                        case INT -> settings.addProperty(s.id, s.intValue);
                        case ENUM -> settings.addProperty(s.id, s.intValue);
                        case COLOR -> settings.addProperty(s.id, s.colorValue);
                        case STRING -> settings.addProperty(s.id, s.stringValue);
                    }
                }
                obj.add("settings", settings);
                modules.add(m.id, obj);
            }
            root.add("modules", modules);
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            GrinchMod.LOGGER.error("Could not save Grinch Mobile config", e);
        }
    }
}
