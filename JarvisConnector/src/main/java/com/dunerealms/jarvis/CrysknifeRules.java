package com.dunerealms.jarvis;

/** Pure crysknife rules, kept free of Bukkit types so they can be unit-tested. */
final class CrysknifeRules {
    private CrysknifeRules() {}

    /** A random roll in [0,1) beats the configured chance. A chance of 0 or less never drops. */
    static boolean toothDrops(double roll, double chance) { return chance > 0 && roll < chance; }

    /** True once a knife has been held by someone other than its owner for the whole grace period. */
    static boolean crumbleDue(Long heldSinceMs, long nowMs, long graceMs) {
        return heldSinceMs != null && nowMs - heldSinceMs >= graceMs;
    }

    /** Worm damage is only ever raised, never reduced, by the configured multiplier. */
    static double wormDamage(double base, double multiplier) { return base * Math.max(1.0, multiplier); }
}
