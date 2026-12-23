package com.example.duneterrain;

import java.util.*;

/** Pure weighted loot rolling for structure caches; the Bukkit side turns picks into ItemStacks. */
final class CacheLoot {
    private CacheLoot() {}

    /** source: "vanilla" (id is a Material name), "ei" (ExecutableItems id) or "tooth" (Maker's Tooth from DuneCore). */
    record Entry(String source, String id, int weight, int min, int max) {
        int amount(Random rnd) { return min >= max ? Math.max(1, min) : min + rnd.nextInt(max - min + 1); }
    }
    record Pick(Entry entry, int amount) {}

    static Entry parse(Map<?, ?> m) {
        String source = String.valueOf(m.containsKey("source") ? m.get("source") : "vanilla").toLowerCase(Locale.ROOT);
        String id = String.valueOf(m.get("id"));
        int weight = num(m.get("weight"), 1), min = num(m.get("min"), 1), max = num(m.get("max"), min);
        return new Entry(source, id, Math.max(0, weight), Math.max(1, min), Math.max(Math.max(1, min), max));
    }
    private static int num(Object o, int fallback) { return o instanceof Number n ? n.intValue() : fallback; }

    /** {@code rolls} distinct entries by weight, without replacement. */
    static List<Pick> roll(Random rnd, List<Entry> entries, int rolls) {
        List<Entry> pool = new ArrayList<>();
        for (Entry e : entries) if (e.weight() > 0) pool.add(e);
        List<Pick> out = new ArrayList<>();
        for (int i = 0; i < rolls && !pool.isEmpty(); i++) {
            int total = 0; for (Entry e : pool) total += e.weight();
            int roll = rnd.nextInt(total), at = 0;
            for (int k = 0; k < pool.size(); k++) {
                at += pool.get(k).weight();
                if (roll < at) { var e = pool.remove(k); out.add(new Pick(e, e.amount(rnd))); break; }
            }
        }
        return out;
    }
}
