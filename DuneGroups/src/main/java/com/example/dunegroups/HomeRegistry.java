package com.example.dunegroups;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Which JARVIS clan or company owns which home chunk. Pure logic, no Bukkit types. */
final class HomeRegistry {
    record Entry(String kind, String id, String name, String tag) {}

    private volatile Map<String, Entry> chunks = Map.of();

    static String key(String world, int chunkX, int chunkZ) { return world + ":" + chunkX + ":" + chunkZ; }

    Entry at(String world, int chunkX, int chunkZ) { return chunks.get(key(world, chunkX, chunkZ)); }
    int size() { return chunks.size(); }
    Map<String, Entry> snapshot() { return chunks; }

    /** Returns true when the registry changed. */
    boolean replace(Map<String, Entry> next) {
        if (next.equals(chunks)) return false;
        chunks = Map.copyOf(next);
        return true;
    }

    private static String str(JsonObject o, String field, String fallback) {
        JsonElement e = o.get(field);
        return e == null || e.isJsonNull() ? fallback : e.getAsString();
    }

    private static void add(Map<String, Entry> out, Map<String, Entry> seen, JsonArray rows, String kind) {
        if (rows == null) return;
        // Deterministic order: a chunk claimed twice goes to the lowest id.
        TreeMap<String, JsonObject> sorted = new TreeMap<>();
        for (JsonElement v : rows) { JsonObject r = v.getAsJsonObject(); sorted.put(str(r, "id", ""), r); }
        for (JsonObject r : sorted.values()) {
            if (!"active".equals(str(r, "lifecycle", ""))) continue;
            if (r.has("hidden") && !r.get("hidden").isJsonNull() && r.get("hidden").getAsBoolean()) continue;
            JsonObject home = r.has("homeBlock") && r.get("homeBlock").isJsonObject() ? r.getAsJsonObject("homeBlock") : null;
            if (home == null || !"minecraft".equals(str(home, "source", ""))) continue;
            String world = str(home, "worldUuid", "");
            JsonObject pos = home.has("position") && home.get("position").isJsonObject() ? home.getAsJsonObject("position") : null;
            if (world.isBlank() || pos == null) continue;
            Entry entry = new Entry(kind, str(r, "id", ""), str(r, "name", ""), str(r, "tag", ""));
            put(out, world, Math.floorDiv(pos.get("x").getAsInt(), 16), Math.floorDiv(pos.get("z").getAsInt(), 16), entry);
            if (r.has("claimedChunks") && r.get("claimedChunks").isJsonArray())
                for (JsonElement c : r.getAsJsonArray("claimedChunks")) {
                    JsonObject o = c.getAsJsonObject();
                    put(out, world, o.get("x").getAsInt(), o.get("z").getAsInt(), entry);
                }
        }
    }

    private static void put(Map<String, Entry> out, String world, int cx, int cz, Entry e) { out.putIfAbsent(key(world, cx, cz), e); }

    /** Builds the chunk map from the central state rows (same shape the JARVIS native worker reads). */
    static Map<String, Entry> parse(JsonArray clans, JsonArray companies) {
        Map<String, Entry> out = new HashMap<>();
        add(out, out, companies, "company");   // companies first, so they win a shared chunk
        add(out, out, clans, "clan");
        return out;
    }

    static Map<String, Object> toMap(Map<String, Entry> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        new TreeMap<>(m).forEach((k, e) -> out.put(k, Map.of("kind", e.kind(), "id", e.id(), "name", e.name(), "tag", e.tag())));
        return out;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Entry> fromMap(Map<String, Object> raw) {
        Map<String, Entry> out = new HashMap<>();
        if (raw == null) return out;
        raw.forEach((k, v) -> {
            if (!(v instanceof Map<?, ?> m)) return;
            Map<String, Object> o = (Map<String, Object>) m;
            out.put(k, new Entry(String.valueOf(o.get("kind")), String.valueOf(o.get("id")), String.valueOf(o.get("name")), String.valueOf(o.get("tag"))));
        });
        return out;
    }
}
