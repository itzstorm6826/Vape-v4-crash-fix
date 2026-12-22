package grinch.mobile.module.impl;

import grinch.mobile.setting.Setting;

import java.util.LinkedHashMap;

/** Storage finder: chests, shulker boxes, barrels, hoppers, furnaces, dispensers and more. */
public class StorageEspModule extends AbstractBlockEspModule {
    private static final String[] COLORS = {
        "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
        "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
    };

    public StorageEspModule() {
        super("storage-esp", "Storage ESP", "Finds storage blocks: chests, shulker boxes, barrels, hoppers and more");
        add(
            Setting.bool("chests", "Chests", true, "Chests and trapped chests"),
            Setting.bool("ender-chests", "Ender chests", true, "Ender chests"),
            Setting.bool("shulkers", "Shulker boxes", true, "All shulker box colors"),
            Setting.bool("barrels", "Barrels", false, "Barrels"),
            Setting.bool("hoppers", "Hoppers", false, "Hoppers"),
            Setting.bool("dispensers", "Dispensers and droppers", false, "Dispensers and droppers"),
            Setting.bool("furnaces", "Furnaces", false, "Furnaces, blast furnaces and smokers"),
            Setting.bool("brewing", "Brewing stands", false, "Brewing stands")
        );
        addStandardSettings(64, 320);
    }

    @Override
    protected LinkedHashMap<String, Integer> buildTargets() {
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        if (b("chests")) {
            out.put("chest", 0xFFFFB347);
            out.put("trapped_chest", 0xFFFF7A30);
        }
        if (b("ender-chests")) out.put("ender_chest", 0xFF4DE0C0);
        if (b("shulkers")) {
            out.put("shulker_box", 0xFFB57BFF);
            for (String c : COLORS) out.putIfAbsent(c + "_shulker_box", 0xFFB57BFF);
        }
        if (b("barrels")) out.put("barrel", 0xFFC99B5B);
        if (b("hoppers")) out.put("hopper", 0xFF9AA0A6);
        if (b("dispensers")) {
            out.put("dispenser", 0xFF9A9A9A);
            out.put("dropper", 0xFF9A9A9A);
        }
        if (b("furnaces")) {
            out.put("furnace", 0xFFB0B0B0);
            out.put("blast_furnace", 0xFFB0B0B0);
            out.put("smoker", 0xFFB0B0B0);
        }
        if (b("brewing")) out.put("brewing_stand", 0xFFE8D44D);
        return out;
    }
}
