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
}
