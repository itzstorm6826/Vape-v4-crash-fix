package grinch.mobile.setting;

/** A single module setting. Saved in the config file by id. */
public final class Setting {
    public enum Type { BOOL, FLOAT, INT, ENUM, COLOR, STRING }

    public final String id;
    public final String name;
    public final String description;
    public final Type type;

    public boolean boolValue;
    public float floatValue;
    public int intValue;
    public int colorValue;
    public String stringValue;

    public float min;
    public float max;
    public float step;
    public int decimals;
    public String[] options;

    private Setting(String id, String name, String description, Type type) {
        this.id = id;
        this.name = name;
        this.description = description == null ? "" : description;
        this.type = type;
        this.min = 0f;
        this.max = 0f;
        this.step = 1f;
        this.decimals = 0;
        this.options = new String[0];
    }

    public static Setting bool(String id, String name, boolean def) {
        return bool(id, name, def, "");
    }

    public static Setting bool(String id, String name, boolean def, String description) {
        Setting s = new Setting(id, name, description, Type.BOOL);
        s.boolValue = def;
        return s;
    }

    public static Setting floatSlider(String id, String name, float def, float min, float max, float step, int decimals, String description) {
        Setting s = new Setting(id, name, description, Type.FLOAT);
        s.floatValue = clamp(def, min, max);
        s.min = min;
        s.max = max;
        s.step = step <= 0f ? 0.01f : step;
        s.decimals = decimals;
        s.intValue = 0;
        return s;
    }

    public static Setting intSlider(String id, String name, int def, int min, int max, String description) {
        Setting s = new Setting(id, name, description, Type.INT);
        s.min = min;
        s.max = max;
        s.step = 1f;
        s.intValue = Math.max(min, Math.min(max, def));
        return s;
    }

    public static Setting enumSetting(String id, String name, String[] options, int def, String description) {
        Setting s = new Setting(id, name, description, Type.ENUM);
        s.options = options.clone();
        s.intValue = Math.max(0, Math.min(options.length - 1, def));
        return s;
    }

    public static Setting color(String id, String name, int argb, String description) {
        Setting s = new Setting(id, name, description, Type.COLOR);
        s.colorValue = argb;
        return s;
    }

    public static Setting string(String id, String name, String def, String description) {
        Setting s = new Setting(id, name, description, Type.STRING);
        s.stringValue = def == null ? "" : def;
        return s;
    }

    public float normalized() {
        if (max <= min) return 0f;
        return clamp((floatValue - min) / (max - min), 0f, 1f);
    }

    public void setFromNormalized(float t) {
        float raw = min + clamp(t, 0f, 1f) * (max - min);
        float stepped = min + Math.round((raw - min) / step) * step;
        floatValue = clamp(stepped, min, max);
    }

    public String displayValue() {
        return switch (type) {
            case BOOL -> boolValue ? "ON" : "OFF";
            case FLOAT -> decimals == 0
                ? String.valueOf(Math.round(floatValue))
                : String.format(java.util.Locale.ROOT, "%." + decimals + "f", floatValue);
            case INT -> String.valueOf(intValue);
            case ENUM -> intValue >= 0 && intValue < options.length ? options[intValue] : "";
            case COLOR -> String.format("#%08X", colorValue);
            case STRING -> stringValue;
        };
    }

    public void cycleEnum(int direction) {
        if (options.length == 0) return;
        intValue = Math.floorMod(intValue + direction, options.length);
    }

    public void reset() {
        // Not used for now; values loaded from config.
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
