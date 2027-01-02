package com.example.dunechest;

enum QuarryTier {
    BASIC(1, "quarry", "Quarry", 1),
    GOLD(2, "gold_quarry", "Gold Quarry II", 4),
    DIAMOND(3, "diamond_quarry", "Diamond Quarry III", 8);

    final int tier, chunks;
    final String key, name;

    QuarryTier(int tier, String key, String name, int chunks) {
        this.tier = tier;
        this.key = key;
        this.name = name;
        this.chunks = chunks;
    }

    static QuarryTier from(int tier) {
        return tier == 3 ? DIAMOND : tier == 2 ? GOLD : BASIC;
    }

    int layer(int cursor) { return cursor / (256 * chunks); }
    int forward(int cursor) { return ((cursor / 256) % chunks) / 2; }
    int right(int cursor) { return ((cursor / 256) % chunks) % 2; }
}
