package com.example.dunegroups;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.*;

/**
 * Which central clan, company or protected office owns which home chunk. Pure logic, no Bukkit types.
 * A bad or conflicting payload is rejected as a whole so the last valid projection stays in force.
 */
final class HomeRegistry {
    static final Set<String> KINDS = Set.of("clan", "company", "protected");
    private static final int MAX_CHUNKS_PER_GROUP = 10_000, MAX_ROWS = 2_000;
    private static final int CHUNK_LIMIT = 1_875_000; // world border 30,000,000 blocks / 16

    record Entry(String kind, String id, String name, String tag, long revision) {}
    record Ref(String kind, String id) {}

    /** Thrown for malformed rows, conflicting ownership and stale revisions. Never applied partially. */
    static final class Rejected extends IllegalArgumentException {
        Rejected(String message) { super(message); }
    }

    private volatile Map<String, Entry> chunks = Map.of();
    private volatile String stateId = "";

    static String key(String world, int chunkX, int chunkZ) { return world + ":" + chunkX + ":" + chunkZ; }

    Entry at(String world, int chunkX, int chunkZ) { return chunks.get(key(world, chunkX, chunkZ)); }
    int size() { return chunks.size(); }
    Map<String, Entry> snapshot() { return chunks; }
    String stateId() { return stateId; }

    long claimCount(String kind, String id) {
        return chunks.values().stream().filter(e -> e.kind().equals(kind) && e.id().equals(id)).count();
    }

    void install(Map<String, Entry> next, String state) { chunks = Map.copyOf(next); stateId = state == null ? "" : state; }

    // ---- parsing ----
    private static String str(JsonObject o, String f) {
        JsonElement e = o.get(f);
        return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
    }

    private static int integer(JsonObject o, String f, String what) {
        JsonElement e = o.get(f);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new Rejected(what + " is not a number");
        double d = e.getAsDouble();
        if (d != Math.rint(d) || Math.abs(d) > 30_000_000) throw new Rejected(what + " is out of range");
        return (int) d;
    }

    private static boolean uuid(String s) {
        try { UUID.fromString(s); return true; } catch (IllegalArgumentException bad) { return false; }
    }

    private static boolean bool(JsonObject o, String f) {
        JsonElement e = o.get(f);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static void chunk(int cx, int cz, String what) {
        if (Math.abs(cx) > CHUNK_LIMIT || Math.abs(cz) > CHUNK_LIMIT) throw new Rejected(what + " chunk is out of range");
    }

    /**
     * Builds the next chunk map. Lifecycle {@code active} projects. {@code archived} or {@code retired}, hidden rows and ids
     * that vanished from the payload are dropped. Any other lifecycle, and every id in {@code unresolved}, keeps whatever
     * it owned before: an unresolved record is never treated as an absence.
     */
    static Map<String, Entry> parse(Map<String, JsonArray> rowsByKind, Collection<Ref> unresolved, Map<String, Entry> previous) {
        Map<String, Entry> out = new HashMap<>();
        Set<Ref> keep = new HashSet<>(unresolved);
        int rows = 0;
        for (var group : new TreeMap<>(rowsByKind).entrySet()) {
            String kind = group.getKey();
            if (!KINDS.contains(kind)) throw new Rejected("Unknown group kind " + kind);
            if (group.getValue() == null) continue;
            TreeMap<String, JsonObject> sorted = new TreeMap<>();
            for (JsonElement v : group.getValue()) {
                if (!v.isJsonObject()) throw new Rejected("Row is not an object");
                JsonObject r = v.getAsJsonObject();
                String id = str(r, "id");
                if (!uuid(id)) throw new Rejected("Invalid " + kind + " id");
                if (sorted.put(id, r) != null) throw new Rejected("Duplicate " + kind + " " + id);
                if (++rows > MAX_ROWS) throw new Rejected("Too many rows");
            }
            for (JsonObject r : sorted.values()) {
                String id = str(r, "id"), life = str(r, "lifecycle");
                if (life.equals("archived") || life.equals("retired") || bool(r, "hidden")) continue;
                if (!life.equals("active")) { keep.add(new Ref(kind, id)); continue; }
                project(out, kind, id, r, previous);
            }
        }
        for (var entry : previous.entrySet()) {
            Entry e = entry.getValue();
            if (!keep.contains(new Ref(e.kind(), e.id()))) continue;
            Entry now = out.get(entry.getKey());
            if (now != null && !(now.kind().equals(e.kind()) && now.id().equals(e.id())))
                throw new Rejected("Chunk " + entry.getKey() + " is claimed by an active record while " + e.kind() + " " + e.id() + " is unresolved");
            out.putIfAbsent(entry.getKey(), e);
        }
        return out;
    }

    private static void project(Map<String, Entry> out, String kind, String id, JsonObject r, Map<String, Entry> previous) {
        if (!r.has("homeBlock") || !r.get("homeBlock").isJsonObject()) return;
        JsonObject home = r.getAsJsonObject("homeBlock");
        if (!"minecraft".equals(str(home, "source"))) return;
        String world = str(home, "worldUuid");
        if (!uuid(world)) throw new Rejected(kind + " " + id + " has an invalid world");
        if (!home.has("position") || !home.get("position").isJsonObject()) throw new Rejected(kind + " " + id + " has no position");
        JsonObject pos = home.getAsJsonObject("position");
        int x = integer(pos, "x", "x"), z = integer(pos, "z", "z");
        long revision = 0;
        JsonElement rev = home.has("revision") ? home.get("revision") : r.get("claimRevision");
        if (rev != null && !rev.isJsonNull()) {
            if (!rev.isJsonPrimitive() || !rev.getAsJsonPrimitive().isNumber() || rev.getAsDouble() < 0 || rev.getAsDouble() != Math.rint(rev.getAsDouble()))
                throw new Rejected(kind + " " + id + " has an invalid claim revision");
            revision = rev.getAsLong();
            if (home.has("revision") && r.has("claimRevision") && (!r.get("claimRevision").isJsonPrimitive() || r.get("claimRevision").getAsLong() != revision))
                throw new Rejected(kind + " " + id + " claim revisions disagree");
        }
        for (Entry old : previous.values())
            if (old.kind().equals(kind) && old.id().equals(id) && old.revision() > revision)
                throw new Rejected(kind + " " + id + " claim revision " + revision + " is older than the applied " + old.revision());
        Entry entry = new Entry(kind, id, str(r, "name"), str(r, "tag"), revision);
        Set<String> mine = new LinkedHashSet<>();
        mine.add(key(world, Math.floorDiv(x, 16), Math.floorDiv(z, 16)));
        if (r.has("claimedChunks") && r.get("claimedChunks").isJsonArray()) {
            JsonArray c = r.getAsJsonArray("claimedChunks");
            if (c.size() > MAX_CHUNKS_PER_GROUP) throw new Rejected(kind + " " + id + " exceeds the estate bound");
            for (JsonElement v : c) {
                if (!v.isJsonObject()) throw new Rejected(kind + " " + id + " has a malformed chunk");
                JsonObject o = v.getAsJsonObject();
                int cx = integer(o, "x", "chunk x"), cz = integer(o, "z", "chunk z");
                chunk(cx, cz, kind + " " + id);
                mine.add(key(world, cx, cz));
            }
        }
        for (String k : mine) {
            Entry other = out.get(k);
            if (other != null && !(other.kind().equals(kind) && other.id().equals(id)))
                throw new Rejected("Chunk " + k + " is claimed by both " + other.kind() + " " + other.id() + " and " + kind + " " + id);
            out.put(k, entry);
        }
    }

    // ---- storage ----
    static Map<String, Object> toMap(Map<String, Entry> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        new TreeMap<>(m).forEach((k, e) -> out.put(k, Map.of("kind", e.kind(), "id", e.id(), "name", e.name(), "tag", e.tag(), "revision", e.revision())));
        return out;
    }

    static Map<String, Entry> fromMap(Map<?, ?> raw) {
        Map<String, Entry> out = new HashMap<>();
        if (raw == null) return out;
        raw.forEach((k, v) -> {
            if (!(v instanceof Map<?, ?> o)) throw new Rejected("Cached entry is malformed");
            String kind = String.valueOf(o.get("kind")), id = String.valueOf(o.get("id"));
            if (!KINDS.contains(kind) || !uuid(id)) throw new Rejected("Cached entry is malformed");
            long rev = o.get("revision") instanceof Number n ? n.longValue() : 0;
            out.put(String.valueOf(k), new Entry(kind, id, String.valueOf(o.get("name")), String.valueOf(o.get("tag")), rev));
        });
        return out;
    }
}
