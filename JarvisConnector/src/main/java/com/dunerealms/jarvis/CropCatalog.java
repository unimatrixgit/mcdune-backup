package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure crop rules shared by the runtime and the pack-agreement test: growth curves, stages and model names. */
final class CropCatalog {
    static final int RIPE = 3;
    static final String MODEL_NAMESPACE = "dunerealms";
    static final String MODEL_FOLDER = "crops/";

    private static final Map<String, Long> STAGE_TICKS = Map.of(
        "lettuce", 3600L, "witloof", 4800L, "tomato", 4800L, "cabbage", 7200L,
        "white_grapes", 7200L, "red_grapes", 7200L, "brussels_sprouts", 6000L);
    private static final List<String> IDS = List.of("tomato", "lettuce", "cabbage", "white_grapes", "red_grapes", "witloof", "brussels_sprouts");

    private CropCatalog() { }

    static List<String> ids() { return IDS; }
    static boolean known(String id) { return STAGE_TICKS.containsKey(id); }
    static boolean grape(String id) { return "white_grapes".equals(id) || "red_grapes".equals(id); }
    static boolean tall(String id) { return "tomato".equals(id) || grape(id); }
    static long stageTicks(String id) { return STAGE_TICKS.get(id); }

    /** A vine or tomato stalk is drawn two blocks tall once it has reached its leafy stage. */
    static boolean tallNow(String id, int stage, boolean fruiting) {
        if (!tall(id)) return false;
        if (grape(id)) return stage >= 2;
        return stage >= RIPE && fruiting;
    }

    /** Model for the lower half. {@code fruiting} is false while a vine or stalk is regrowing its fruit. */
    static String lower(String id, int stage, boolean fruiting) {
        if (grape(id) && stage >= 2 && !(stage == RIPE && fruiting)) return id + "_stem";
        return id + "_" + Math.max(0, Math.min(RIPE, stage));
    }

    /** Model for the upper half, or null when the plant is one block tall. */
    static String upper(String id, int stage, boolean fruiting) {
        if (!tallNow(id, stage, fruiting)) return null;
        if (grape(id)) return stage == RIPE && fruiting ? id + "_top" : id + "_empty";
        return "tomato_top";
    }

    /** Every model name the runtime can request; each needs an item definition in the pack. */
    static Set<String> allModels() {
        var names = new ArrayList<String>();
        for (String id : IDS) {
            for (int stage = 0; stage <= RIPE; stage++) {
                names.add(lower(id, stage, true));
                names.add(lower(id, stage, false));
                String top = upper(id, stage, true);
                if (top != null) names.add(top);
                top = upper(id, stage, false);
                if (top != null) names.add(top);
            }
        }
        return Set.copyOf(names);
    }

    // ---- real crop blocks: every crop grows as a vanilla block, so speed, light, bone meal and sounds are vanilla ----

    /** Vanilla crop block that carries each regional crop. The pack re-skins these blocks, so they are the rarely farmed ones
     *  plus beetroots, potatoes and carrots; wheat stays vanilla. */
    static org.bukkit.Material carrier(String id) {
        return switch (id) {
            case "white_grapes" -> org.bukkit.Material.SWEET_BERRY_BUSH;
            case "red_grapes" -> org.bukkit.Material.PITCHER_CROP;
            case "tomato" -> org.bukkit.Material.PUMPKIN_STEM;
            case "brussels_sprouts" -> org.bukkit.Material.MELON_STEM;
            case "lettuce" -> org.bukkit.Material.POTATOES;
            case "cabbage" -> org.bukkit.Material.CARROTS;
            case "witloof" -> org.bukkit.Material.BEETROOTS;
            default -> null;
        };
    }

    /** Block age that shows a crop at its record stage, for crops saved by the entity version (stage 0..3, ripe = 3). */
    static int migratedAge(String id, int maxAge, int stage, boolean fruiting) {
        if (grape(id)) {
            if (stage >= RIPE && fruiting) return maxAge;
            if (stage >= 2) return 2;
            return Math.max(0, stage);
        }
        if (stage >= RIPE) return maxAge;
        return (Math.max(0, stage) * maxAge + 2) / 3;
    }

    /** Age a harvested berry-style crop (grapes, tomato) returns to, so it regrows without replanting. */
    static int regrowAge(String id, int maxAge) {
        return grape(id) ? 2 : migratedAge(id, maxAge, 2, false);
    }

    /** Whether picking by hand leaves the plant standing, like sweet berries. */
    static boolean picked(String id) { return grape(id) || "tomato".equals(id); }
}
