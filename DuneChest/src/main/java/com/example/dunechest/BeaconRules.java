package com.example.dunechest;

import java.util.List;
import java.util.Set;

/** Pure vanilla-beacon rules (no Bukkit types): effect availability per pyramid level, range and duration. */
public final class BeaconRules {
    private static final Set<String> COMMODITY_METADATA = Set.of(
            "dunerealms:quality", "dunerealms:equipment_mark", "dunerealms:item_class",
            "dunerealms:metadata_policy", "dunerealms:metadata_lore_header", "dunerealms:origin_world");

    static boolean ordinaryPaymentMetadata(Set<String> keys) {
        return COMMODITY_METADATA.containsAll(keys);
    }

    private BeaconRules() {}

    public static final List<String> LEVEL1 = List.of("SPEED", "HASTE"), LEVEL2 = List.of("RESISTANCE", "JUMP_BOOST"), LEVEL3 = List.of("STRENGTH");
    public static final String SECONDARY_REGEN = "REGENERATION";

    /** Primary effects available at a pyramid level (0 = none). */
    public static List<String> primaries(int level) {
        var out = new java.util.ArrayList<String>();
        if (level >= 1) out.addAll(LEVEL1); if (level >= 2) out.addAll(LEVEL2); if (level >= 3) out.addAll(LEVEL3);
        return out;
    }
    /** Secondary effects: only at level 4 - Regeneration, or the chosen primary at power II (represented by the primary's own name). */
    public static List<String> secondaries(int level, String primary) {
        if (level < 4 || primary == null) return List.of();
        return List.of(SECONDARY_REGEN, primary);
    }
    public static boolean validChoice(int level, String primary, String secondary) {
        if (primary == null || !primaries(level).contains(primary)) return false;
        return secondary == null || secondaries(level, primary).contains(secondary);
    }
    public static int range(int level) { return level * 10 + 10; }
    public static int durationTicks(int level) { return (level * 2 + 9) * 20; }
    /** Amplifier of the primary effect: II when the secondary repeats it. */
    public static int primaryAmplifier(int level, String primary, String secondary) { return level >= 4 && primary != null && primary.equals(secondary) ? 1 : 0; }
    public static boolean regeneration(int level, String primary, String secondary) { return level >= 4 && SECONDARY_REGEN.equals(secondary) && !SECONDARY_REGEN.equals(primary); }
}
