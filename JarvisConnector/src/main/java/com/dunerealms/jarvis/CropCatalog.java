package com.dunerealms.jarvis;

import java.util.List;
import java.util.Set;
import org.bukkit.Material;

/**
 * Pure rules for the regional crops. Every crop stands as one reserved tripwire state that the resource pack re-skins
 * with that crop's growth model. The crop and its age are recorded in the chunk's persistent data; the block only
 * shows them. No other vanilla plant (stems, saplings, propagules, wheat, berry bushes) is ever re-skinned.
 *
 * <p>A tripwire has seven properties. The crops use codes {@code 1..61} spread over the four faces (bits 0-3 = north,
 * east, south, west), powered (bit 4) and disarmed (bit 5), always with attached=false: an unattached wire has the
 * tall hitbox a player can target, an attached one is only a thin strip. Code 0 is the plain vanilla tripwire and is
 * never used.
 */
final class CropCatalog {
    /** Crops in state-table order. The order is part of the resource-pack contract (crop-states.json). */
    private static final List<String> IDS = List.of(
        "tomato", "brussels_sprouts", "sootroot", "slag_pepper", "ashcap_mushroom",
        "lettuce", "cabbage", "white_grapes", "red_grapes", "witloof",
        "corrupted_wheat", "scottish_turnip", "strawberries", "truffle");
    private static final Set<String> FIVE_STAGES = Set.of("tomato", "brussels_sprouts", "sootroot", "slag_pepper", "ashcap_mushroom");
    static final int LAST_CODE;

    static {
        int total = 0;
        for (String id : IDS) total += stages(id);
        LAST_CODE = total;
        if (LAST_CODE > 63) throw new IllegalStateException("Too many crop states: " + LAST_CODE);
    }

    private CropCatalog() {}

    static List<String> ids() { return IDS; }
    static boolean known(String id) { return id != null && IDS.contains(id); }
    static boolean grape(String id) { return "white_grapes".equals(id) || "red_grapes".equals(id); }

    static boolean giediCrop(String id) {
        return "sootroot".equals(id) || "slag_pepper".equals(id) || "ashcap_mushroom".equals(id);
    }

    static String plantingStock(String id) { return "truffle".equals(id) ? id : id + "_seeds"; }

    // A partial identity can veto wheat placement, but never authorizes a custom planting.
    static boolean regionalSeedMarker(String marker) {
        if (marker == null || !marker.endsWith("_seeds")) return false;
        String id = marker.substring(0, marker.length() - 6);
        return known(id) && plantingStock(id).equals(marker);
    }

    static int seedCount(String id, boolean ripe) {
        if ("truffle".equals(id) || ("strawberries".equals(id) && !ripe)) return 0;
        return 2;
    }

    /** Growth stages shown for a crop: the five original compact crops keep five, all others four. */
    static int stages(String id) { return FIVE_STAGES.contains(id) ? 5 : 4; }

    static int ripe(String id) { return stages(id) - 1; }

    static int clamp(String id, int age) { return Math.max(0, Math.min(ripe(id), age)); }

    // ---- the reserved tripwire states ----

    /** State code 1..{@link #LAST_CODE} for a crop at an age. */
    static int code(String id, int age) {
        int offset = 0;
        for (String other : IDS) {
            if (other.equals(id)) return 1 + offset + clamp(id, age);
            offset += stages(other);
        }
        throw new IllegalArgumentException(String.valueOf(id));
    }

    /** Crop id of a state code, or null if the code is not reserved for a crop. */
    static String idOf(int code) {
        if (code < 1 || code > LAST_CODE) return null;
        int offset = 1;
        for (String id : IDS) {
            if (code < offset + stages(id)) return id;
            offset += stages(id);
        }
        return null;
    }

    /** Age shown by a state code, or -1 if the code is not reserved for a crop. */
    static int ageOf(int code) {
        String id = idOf(code);
        return id == null ? -1 : code - code(id, 0);
    }

    static boolean north(int code) { return (code & 1) != 0; }
    static boolean east(int code) { return (code & 2) != 0; }
    static boolean south(int code) { return (code & 4) != 0; }
    static boolean west(int code) { return (code & 8) != 0; }
    static boolean powered(int code) { return (code & 16) != 0; }
    static boolean disarmed(int code) { return (code & 32) != 0; }

    static int code(boolean north, boolean east, boolean south, boolean west, boolean powered, boolean disarmed) {
        return (north ? 1 : 0) | (east ? 2 : 0) | (south ? 4 : 0) | (west ? 8 : 0) | (powered ? 16 : 0) | (disarmed ? 32 : 0);
    }

    // ---- crops planted by earlier versions ----

    /** Vanilla blocks earlier versions planted a crop as; they are replaced by the tripwire state on load. */
    static boolean legacyCarrier(String id, Material block) {
        if (block == null || !known(id)) return false;
        return switch (id) {
            case "white_grapes" -> block == Material.MANGROVE_PROPAGULE || block == Material.SWEET_BERRY_BUSH;
            case "witloof" -> block == Material.MANGROVE_PROPAGULE;
            case "red_grapes" -> block == Material.PITCHER_CROP;
            case "lettuce" -> block == Material.TORCHFLOWER_CROP || block == Material.BEETROOTS;
            case "cabbage" -> block == Material.ACACIA_SAPLING;
            case "truffle" -> block == Material.DEAD_BUSH;
            case "strawberries" -> block == Material.SWEET_BERRY_BUSH;
            case "corrupted_wheat" -> block == Material.WHEAT;
            case "scottish_turnip" -> block == Material.BEETROOTS;
            case "tomato", "brussels_sprouts" -> block == Material.PUMPKIN_STEM || block == Material.MELON_STEM
                || block == Material.ATTACHED_PUMPKIN_STEM || block == Material.ATTACHED_MELON_STEM;
            default -> false;
        };
    }

    /** Highest growth value of a legacy carrier, or -1 when the carrier is always ripe (attached stems). */
    static int legacyRipe(Material block) {
        return switch (block) {
            case SWEET_BERRY_BUSH, BEETROOTS -> 3;
            case PITCHER_CROP, MANGROVE_PROPAGULE -> 4;
            case PUMPKIN_STEM, MELON_STEM -> 6;
            case WHEAT -> 7;
            case TORCHFLOWER_CROP, ACACIA_SAPLING -> 1;
            case ATTACHED_PUMPKIN_STEM, ATTACHED_MELON_STEM -> -1;
            default -> throw new IllegalArgumentException(block.name());
        };
    }

    /** Age in the crop's own scale that matches a stage of another scale; the ripe stage always maps to ripe. */
    static int scaleAge(String id, int oldAge, int oldRipe) {
        if (oldRipe < 0 || oldAge >= oldRipe) return ripe(id);
        if (oldRipe == 0) return 0;
        return clamp(id, (Math.max(0, oldAge) * ripe(id)) / oldRipe);
    }
}
