package grinch.mobile.module.impl;

import grinch.mobile.setting.Setting;

import java.util.LinkedHashMap;

/** Standalone spawner finder: highlights monster spawners (and trial spawners). */
public class SpawnerEspModule extends AbstractBlockEspModule {
    public SpawnerEspModule() {
        super("spawner-esp", "Spawner ESP", "Highlights monster spawners and trial spawners around you");
        add(
            Setting.bool("trial-spawners", "Trial spawners", true, "Also highlight trial spawners"),
            Setting.bool("cage-spawners", "Monster spawners", true, "Highlight normal monster spawners")
        );
        addStandardSettings(64, 320);
    }

    @Override
    protected LinkedHashMap<String, Integer> buildTargets() {
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        if (b("cage-spawners")) out.put("spawner", 0xFFB0ACB8);
        if (b("trial-spawners")) out.put("trial_spawner", 0xFFE0A040);
        return out;
    }
}
