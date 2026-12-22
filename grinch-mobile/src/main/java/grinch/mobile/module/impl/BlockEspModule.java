package grinch.mobile.module.impl;

import grinch.mobile.module.Category;
import grinch.mobile.setting.Setting;

import java.util.LinkedHashMap;

/** Port of Grinch Block ESP: ores, storage blocks, spawners, portals and custom blocks. */
public class BlockEspModule extends AbstractBlockEspModule {
    public BlockEspModule() {
        super("block-esp", "Block ESP", "Highlights selected blocks in loaded chunks");
        add(
            Setting.bool("diamond", "Diamond", true, "Draw ESP for diamond ore"),
            Setting.bool("emerald", "Emerald", true, "Draw ESP for emerald ore"),
            Setting.bool("ancient-debris", "Ancient debris", true, "Draw ESP for ancient debris"),
            Setting.bool("gold", "Gold ore", false, "Draw ESP for gold ore"),
            Setting.bool("iron", "Iron ore", false, "Draw ESP for iron ore"),
            Setting.bool("coal", "Coal ore", false, "Draw ESP for coal ore"),
            Setting.bool("copper", "Copper ore", false, "Draw ESP for copper ore"),
            Setting.bool("redstone", "Redstone ore", false, "Draw ESP for redstone ore"),
            Setting.bool("lapis", "Lapis ore", false, "Draw ESP for lapis lazuli ore"),
            Setting.bool("quartz", "Nether quartz", false, "Draw ESP for nether quartz ore"),
            Setting.bool("nether-gold", "Nether gold", false, "Draw ESP for nether gold ore"),
            Setting.bool("gilded", "Gilded blackstone", false, "Draw ESP for gilded blackstone"),
            Setting.bool("raw-blocks", "Raw ore blocks", false, "Draw ESP for raw iron, copper and gold blocks"),
            Setting.bool("spawners", "Spawners", true, "Draw ESP for spawners"),
            Setting.bool("chests", "Chests", false, "Draw ESP for chests and ender chests"),
            Setting.bool("shulkers", "Shulker boxes", false, "Draw ESP for shulker boxes"),
            Setting.bool("barrels", "Barrels", false, "Draw ESP for barrels"),
            Setting.bool("hoppers", "Hoppers", false, "Draw ESP for hoppers"),
            Setting.bool("furnaces", "Furnaces", false, "Draw ESP for furnaces"),
            Setting.bool("tnt", "TNT", false, "Draw ESP for TNT"),
            Setting.bool("obsidian", "Obsidian", false, "Draw ESP for obsidian"),
            Setting.bool("anchor", "Respawn anchors", false, "Draw ESP for respawn anchors"),
            Setting.bool("portal", "Portals", false, "Draw ESP for nether and end portals"),
            Setting.bool("beds", "Beds", false, "Draw ESP for beds"),
            Setting.string("custom", "Custom blocks", "", "Comma-separated registry IDs, for example: chest,spawner")
        );
        addStandardSettings(48, 320);
    }

    private static final String[] COLORS = {
        "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
        "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
    };

    @Override
    protected LinkedHashMap<String, Integer> buildTargets() {
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        ore(out, "diamond", 0xFF55E0FF, "diamond_ore");
        ore(out, "emerald", 0xFF55E07F, "emerald_ore");
        ore(out, "coal", 0xFF8A8A8A, "coal_ore");
        ore(out, "iron", 0xFFE8E6E3, "iron_ore");
        ore(out, "copper", 0xFFCF9065, "copper_ore");
        ore(out, "gold", 0xFFFFE066, "gold_ore");
        ore(out, "redstone", 0xFFFF5C5C, "redstone_ore");
        ore(out, "lapis", 0xFF5588FF, "lapis_ore");
        add(out, "ancient-debris", 0xFFB87133, "ancient_debris", "netherite_block");
        add(out, "obsidian", 0xFF9510AC, "obsidian");
        add(out, "quartz", 0xFFE8E6E3, "nether_quartz_ore");
        add(out, "nether-gold", 0xFFFFE066, "nether_gold_ore");
        add(out, "gilded", 0xFFD6A937, "gilded_blackstone");
        add(out, "raw-blocks", 0xFFD4A1B1, "raw_iron_block", "raw_copper_block", "raw_gold_block");
        add(out, "spawners", 0xFFB0ACB8, "spawner");
        add(out, "tnt", 0xFFFF7251, "tnt");
        add(out, "anchor", 0xFFE87CC9, "respawn_anchor");
        add(out, "portal", 0xFFC083FC, "nether_portal", "end_portal", "end_portal_frame");
        add(out, "chests", 0xFFFFB347, "chest", "trapped_chest", "ender_chest");
        if (b("shulkers")) {
            out.put("shulker_box", 0xFFB57BFF);
            for (String c : COLORS) out.putIfAbsent(c + "_shulker_box", 0xFFB57BFF);
        }
        add(out, "barrels", 0xFFC99B5B, "barrel");
        add(out, "hoppers", 0xFF9AA0A6, "hopper");
        add(out, "furnaces", 0xFFA9A9A9, "furnace", "blast_furnace", "smoker");
        add(out, "beds", 0xFFFF5C5C, "white_bed", "orange_bed", "magenta_bed", "light_blue_bed", "yellow_bed",
            "lime_bed", "pink_bed", "gray_bed", "light_gray_bed", "cyan_bed", "purple_bed", "blue_bed",
            "brown_bed", "green_bed", "red_bed", "black_bed");
        String custom = str("custom");
        if (!custom.isBlank()) {
            for (String raw : custom.split(",")) {
                String name = raw.trim().toLowerCase(java.util.Locale.ROOT);
                if (name.startsWith("minecraft:")) name = name.substring(10);
                if (!name.isEmpty()) out.putIfAbsent(name, 0xFFE2E8B0);
            }
        }
        return out;
    }

    private void ore(LinkedHashMap<String, Integer> out, String key, int color, String name) {
        if (!b(key)) return;
        out.put(name, color);
        out.put("deepslate_" + name, color);
    }

    private void add(LinkedHashMap<String, Integer> out, String key, int color, String... names) {
        if (!b(key)) return;
        for (String n : names) out.putIfAbsent(n, color);
    }
}
