package com.dunerealms.jarvis;

import java.util.List;
import org.bukkit.Material;

/**
 * Pure rules for the regional crops. Every crop stands as its own vanilla plant block that the resource pack re-skins:
 * Corrupted wheat shares the wheat block only on Giedi Prime, with a persistent crop identity and vanilla block artwork.
 */
final class CropCatalog {
    static final int RIPE = 3;
    static final int COMPACT_RIPE = 4;
    private static final List<String> IDS = List.of("tomato", "lettuce", "cabbage", "white_grapes", "red_grapes", "witloof", "brussels_sprouts", "corrupted_wheat", "scottish_turnip", "sootroot", "slag_pepper", "ashcap_mushroom", "strawberries", "truffle");

    private CropCatalog() {}

    static List<String> ids() { return IDS; }
    static boolean known(String id) { return IDS.contains(id); }
    static boolean grape(String id) { return "white_grapes".equals(id) || "red_grapes".equals(id); }
    static boolean compact(String id) {
        return "tomato".equals(id) || "brussels_sprouts".equals(id) || giediCrop(id);
    }

    static boolean managedAge(String id) { return compact(id) || "truffle".equals(id); }

    static String plantingStock(String id) { return "truffle".equals(id) ? id : id + "_seeds"; }

    static boolean dropsSeeds(String id) { return !"truffle".equals(id) && !"strawberries".equals(id); }

    static boolean giediCrop(String id) {
        return "sootroot".equals(id) || "slag_pepper".equals(id) || "ashcap_mushroom".equals(id);
    }

    static Material legacyStem(String id) {
        if ("tomato".equals(id)) return Material.PUMPKIN_STEM;
        if ("brussels_sprouts".equals(id)) return Material.MELON_STEM;
        return null;
    }

    static Material legacyAttachedStem(String id) {
        if ("tomato".equals(id)) return Material.ATTACHED_PUMPKIN_STEM;
        if ("brussels_sprouts".equals(id)) return Material.ATTACHED_MELON_STEM;
        return null;
    }

    static int compactCode(String id, int age) {
        int base = switch (id) {
            case "tomato" -> 8;
            case "slag_pepper" -> 5;
            case "ashcap_mushroom" -> 10;
            default -> 0;
        };
        return base + Math.max(0, Math.min(COMPACT_RIPE, age));
    }

    static int compactMigrationAge(int oldAge) {
        if (oldAge >= 6) return COMPACT_RIPE;
        return Math.max(0, oldAge) * COMPACT_RIPE / 6;
    }

    static Material carrier(String id) {
        return switch (id) {
            case "white_grapes", "witloof" -> Material.MANGROVE_PROPAGULE;
            case "red_grapes" -> Material.PITCHER_CROP;
            case "tomato", "brussels_sprouts", "sootroot", "slag_pepper", "ashcap_mushroom" -> Material.TRIPWIRE;
            case "lettuce" -> Material.TORCHFLOWER_CROP;
            case "cabbage" -> Material.ACACIA_SAPLING;
            case "truffle" -> Material.DEAD_BUSH;
            case "strawberries" -> Material.SWEET_BERRY_BUSH;
            case "corrupted_wheat" -> Material.WHEAT;
            case "scottish_turnip" -> Material.BEETROOTS;
            default -> null;
        };
    }

    /** Highest growth value of a carrier: its age, or for a sapling its stage. */
    static int maxAge(Material carrier) {
        return switch (carrier) {
            case SWEET_BERRY_BUSH, BEETROOTS -> 3;
            case PITCHER_CROP, MANGROVE_PROPAGULE -> 4;
            case PUMPKIN_STEM, MELON_STEM, WHEAT -> 7;
            case TORCHFLOWER_CROP, ACACIA_SAPLING -> 1;
            case TRIPWIRE, DEAD_BUSH -> COMPACT_RIPE;
            default -> throw new IllegalArgumentException(carrier.name());
        };
    }

    static int ripeAge(Material carrier) {
        return switch (carrier) {
            case PUMPKIN_STEM, MELON_STEM -> 6;
            default -> maxAge(carrier);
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

}
