package com.example.dunegroups;

import java.util.Set;

/** Pure rules for the company protection. Only ever decides to cancel; never to re-allow. */
final class PvpPolicy {
    private PvpPolicy() {}

    /** Potion effect keys (namespaced path names) that harm or hinder the target. */
    static final Set<String> HARMFUL = Set.of("poison", "instant_damage", "weakness", "slowness", "wither", "blindness",
        "hunger", "mining_fatigue", "nausea", "levitation", "darkness", "infested", "oozing", "weaving", "wind_charged", "bad_omen", "raid_omen");

    static boolean harmful(String effectKey) { return HARMFUL.contains(effectKey == null ? "" : effectKey); }

    /** Players in a PvP-free chunk can neither hurt nor be hurt, whoever stands outside. Self damage is untouched. */
    static boolean blocked(boolean sameActor, boolean attackerInFree, boolean victimInFree) {
        return !sameActor && (attackerInFree || victimInFree);
    }
}
