package com.dunerealms.jarvis;

import java.util.List;
import org.bukkit.Material;

/**
 * Pure rules for the regional crops. Every crop stands as its own vanilla plant block that the resource pack re-skins:
 * none of the common field crops are used, so vanilla wheat, carrots, potatoes and beetroots are untouched.
 */
final class CropCatalog {
    static final int RIPE = 3;
    private static final List<String> IDS = List.of("tomato", "lettuce", "cabbage", "white_grapes", "red_grapes", "witloof", "brussels_sprouts");

    private CropCatalog() {}

    static List<String> ids() { return IDS; }
    static boolean known(String id) { return IDS.contains(id); }
    static boolean grape(String id) { return "white_grapes".equals(id) || "red_grapes".equals(id); }

    /** Whether picking by hand leaves the plant standing, like sweet berries. */
    static boolean picked(String id) { return grape(id) || "tomato".equals(id); }

    static Material carrier(String id) {
        return switch (id) {
            case "white_grapes" -> Material.SWEET_BERRY_BUSH;
            case "red_grapes" -> Material.PITCHER_CROP;
            case "tomato" -> Material.PUMPKIN_STEM;
            case "brussels_sprouts" -> Material.MELON_STEM;
            case "witloof" -> Material.MANGROVE_PROPAGULE;
            case "lettuce" -> Material.TORCHFLOWER_CROP;
            case "cabbage" -> Material.ACACIA_SAPLING;
            default -> null;
        };
    }

    /** Highest growth value of a carrier: its age, or for a sapling its stage. */
    static int maxAge(Material carrier) {
        return switch (carrier) {
            case SWEET_BERRY_BUSH -> 3;
            case PITCHER_CROP, MANGROVE_PROPAGULE -> 4;
            case PUMPKIN_STEM, MELON_STEM -> 7;
            case TORCHFLOWER_CROP, ACACIA_SAPLING -> 1;
            default -> throw new IllegalArgumentException(carrier.name());
        };
    }

    /** Growth value that shows a crop saved at a stage 0..3 (ripe = 3) by the entity version. */
    static int migratedAge(String id, int maxAge, int stage, boolean fruiting) {
        if (grape(id)) {
            if (stage >= RIPE && fruiting) return maxAge;
            if (stage >= 2) return 2;
            return Math.max(0, stage);
        }
        if (maxAge == 1) return stage >= RIPE ? 1 : 0;
        if (stage >= RIPE) return maxAge;
        return (Math.max(0, stage) * maxAge + 2) / 3;
    }

    /** Growth value a hand-picked crop returns to, so it regrows without replanting. */
    static int regrowAge(String id, int maxAge) {
        return grape(id) ? 2 : migratedAge(id, maxAge, 2, false);
    }
}
