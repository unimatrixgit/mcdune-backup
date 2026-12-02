package com.example.dunegroups;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HomeRegistryTest {
    private static JsonArray rows(String json) { return JsonParser.parseString(json).getAsJsonArray(); }
    private static final String W = "11111111-1111-1111-1111-111111111111";

    private static String row(String id, String name, String life, boolean hidden, int x, int z, String claims) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"tag\":\"T" + id + "\",\"lifecycle\":\"" + life + "\",\"hidden\":" + hidden
            + ",\"homeBlock\":{\"source\":\"minecraft\",\"worldUuid\":\"" + W + "\",\"position\":{\"x\":" + x + ",\"y\":64,\"z\":" + z + "}},\"claimedChunks\":" + claims + "}";
    }

    @Test void homeChunkUsesFloorDivisionForNegativeCoordinates() {
        var m = HomeRegistry.parse(null, rows("[" + row("a", "Alpha Co", "active", false, -1, -17, "[]") + "]"));
        assertEquals(1, m.size());
        assertNotNull(m.get(HomeRegistry.key(W, -1, -2)));
        assertEquals("company", m.get(HomeRegistry.key(W, -1, -2)).kind());
    }

    @Test void extraClaimedChunksAreIncludedOnceAndHiddenOrArchivedAreSkipped() {
        var m = HomeRegistry.parse(rows("[" + row("c1", "Clan One", "active", false, 5, 5, "[{\"x\":0,\"z\":0},{\"x\":1,\"z\":0}]")
            + "," + row("c2", "Hidden", "active", true, 100, 100, "[]") + "," + row("c3", "Gone", "archived", false, 200, 200, "[]") + "]"), null);
        assertEquals(2, m.size());
        assertEquals("clan", m.get(HomeRegistry.key(W, 0, 0)).kind());
        assertNull(m.get(HomeRegistry.key(W, 6, 6)));
    }

    @Test void nonMinecraftHomesAreIgnored() {
        var m = HomeRegistry.parse(null, rows("[{\"id\":\"x\",\"name\":\"X\",\"lifecycle\":\"active\",\"hidden\":false,\"homeBlock\":{\"source\":\"discord\"}}]"));
        assertTrue(m.isEmpty());
    }

    @Test void companyWinsASharedChunkAndLowestIdWinsAmongCompanies() {
        var m = HomeRegistry.parse(rows("[" + row("clan", "Clan", "active", false, 0, 0, "[]") + "]"),
            rows("[" + row("b", "B Co", "active", false, 0, 0, "[]") + "," + row("a", "A Co", "active", false, 0, 0, "[]") + "]"));
        assertEquals("a", m.get(HomeRegistry.key(W, 0, 0)).id());
        assertEquals("company", m.get(HomeRegistry.key(W, 0, 0)).kind());
    }

    @Test void cacheRoundTripAndReplaceReportsChanges() {
        var m = HomeRegistry.parse(null, rows("[" + row("a", "A Co", "active", false, 0, 0, "[{\"x\":2,\"z\":2}]") + "]"));
        var again = HomeRegistry.fromMap(HomeRegistry.toMap(m));
        assertEquals(m, again);
        var r = new HomeRegistry();
        assertTrue(r.replace(m));
        assertFalse(r.replace(again));
        assertEquals("A Co", r.at(W, 2, 2).name());
        assertTrue(r.replace(java.util.Map.of()));
        assertNull(r.at(W, 2, 2));
    }
}
