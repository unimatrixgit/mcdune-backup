package com.example.dunegroups;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class HomeRegistryTest {
    private static final String W = "11111111-1111-1111-1111-111111111111";
    private static final String A = "aaaaaaaa-0000-0000-0000-000000000001", B = "bbbbbbbb-0000-0000-0000-000000000002", C = "cccccccc-0000-0000-0000-000000000003";

    private static JsonArray rows(String... json) { return JsonParser.parseString("[" + String.join(",", json) + "]").getAsJsonArray(); }

    private static String row(String id, String life, boolean hidden, int x, int z, String claims, String revision) {
        return "{\"id\":\"" + id + "\",\"name\":\"N" + id.charAt(0) + "\",\"tag\":\"T\",\"lifecycle\":\"" + life + "\",\"hidden\":" + hidden
            + ",\"homeBlock\":{\"source\":\"minecraft\",\"worldUuid\":\"" + W + "\",\"position\":{\"x\":" + x + ",\"y\":64,\"z\":" + z + "}" + revision + "},\"claimedChunks\":" + claims + "}";
    }

    private static Map<String, HomeRegistry.Entry> parse(JsonArray clans, JsonArray companies, JsonArray offices, List<HomeRegistry.Ref> unresolved, Map<String, HomeRegistry.Entry> previous) {
        Map<String, JsonArray> by = new HashMap<>();
        by.put("clan", clans); by.put("company", companies); by.put("protected", offices);
        return HomeRegistry.parse(by, unresolved, previous);
    }

    private static Map<String, HomeRegistry.Entry> parse(JsonArray clans, JsonArray companies) { return parse(clans, companies, null, List.of(), Map.of()); }

    @Test void negativeCoordinatesUseFloorDivisionAndExpandedChunksAreIncluded() {
        var m = parse(null, rows(row(A, "active", false, -1, -17, "[{\"x\":3,\"z\":4}]", "")));
        assertEquals("company", m.get(HomeRegistry.key(W, -1, -2)).kind());
        assertNotNull(m.get(HomeRegistry.key(W, 3, 4)));
        assertEquals(2, m.size());
    }

    @Test void archivedHiddenAndNonMinecraftAreDropped() {
        var m = parse(rows(row(A, "archived", false, 0, 0, "[]", ""), row(B, "active", true, 100, 100, "[]", "")), rows(
            "{\"id\":\"" + C + "\",\"lifecycle\":\"active\",\"hidden\":false,\"homeBlock\":{\"source\":\"discord\"}}"));
        assertTrue(m.isEmpty());
    }

    @Test void overlappingOwnershipRejectsTheWholePayload() {
        var ex = assertThrows(HomeRegistry.Rejected.class, () -> parse(rows(row(A, "active", false, 0, 0, "[]", "")), rows(row(B, "active", false, 5, 5, "[]", ""))));
        assertTrue(ex.getMessage().contains("claimed by both"));
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(A, "active", false, 0, 0, "[]", ""), row(B, "active", false, 0, 0, "[{\"x\":0,\"z\":0}]", ""))));
    }

    @Test void malformedRowsAreRejected() {
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row("not-a-uuid", "active", false, 0, 0, "[]", ""))));
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(A, "active", false, 0, 0, "[]", "").replace(W, "bad-world"))));
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(A, "active", false, 99_999_999, 0, "[]", ""))));
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(A, "active", false, 0, 0, "[{\"x\":\"a\",\"z\":1}]", ""))));
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(A, "active", false, 0, 0, "[]", ",\"claimRevision\":-3"))));
        assertThrows(HomeRegistry.Rejected.class, () -> parse(rows(row(A, "active", false, 0, 0, "[]", ""), row(A, "active", false, 50, 50, "[]", "")), null));
    }

    @Test void aStaleClaimRevisionIsRejectedAndKeepsTheOldProjection() {
        var first = parse(null, rows(row(A, "active", false, 0, 0, "[]", ",\"claimRevision\":5")));
        assertEquals(5, first.values().iterator().next().revision());
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(A, "active", false, 200, 200, "[]", ",\"claimRevision\":4")), null, List.of(), first));
        var newer = parse(null, rows(row(A, "active", false, 200, 200, "[]", ",\"claimRevision\":6")), null, List.of(), first);
        assertNull(newer.get(HomeRegistry.key(W, 0, 0)), "old home chunk is released");
        assertNotNull(newer.get(HomeRegistry.key(W, 12, 12)));
    }

    @Test void unresolvedRecordsKeepWhatTheyOwnedAndMissingOnesDoNot() {
        var before = parse(rows(row(A, "active", false, 0, 0, "[]", ""), row(B, "active", false, 100, 100, "[]", "")), null);
        assertEquals(2, before.size());
        // A is under review (listed unresolved and absent from rows); B vanished and is not in review.
        var after = parse(rows(), null, null, List.of(new HomeRegistry.Ref("clan", A)), before);
        assertEquals(1, after.size());
        assertEquals(A, after.values().iterator().next().id());
        // A row with an unknown lifecycle counts as unresolved too.
        var odd = parse(rows(row(A, "pending-review", false, 0, 0, "[]", "")), null, null, List.of(), before);
        assertNotNull(odd.get(HomeRegistry.key(W, 0, 0)));
    }

    @Test void anUnresolvedRecordCannotHoldAChunkAnActiveRecordNowClaims() {
        var before = parse(rows(row(A, "active", false, 0, 0, "[]", "")), null);
        assertThrows(HomeRegistry.Rejected.class, () -> parse(null, rows(row(B, "active", false, 0, 0, "[]", "")), null, List.of(new HomeRegistry.Ref("clan", A)), before));
    }

    @Test void officesProjectAsProtectedAndStorageRoundTrips() {
        var m = parse(null, null, rows(row(A, "active", false, 0, 0, "[]", ",\"claimRevision\":7")), List.of(), Map.of());
        assertEquals("protected", m.values().iterator().next().kind());
        assertEquals(m, HomeRegistry.fromMap(HomeRegistry.toMap(m)));
        var r = new HomeRegistry();
        r.install(m, "s1");
        assertEquals(1, r.claimCount("protected", A));
        assertEquals(0, r.claimCount("clan", A));
        assertEquals("s1", r.stateId());
        r.install(Map.of(), "");
        assertEquals(0, r.claimCount("protected", A));
    }

    @Test void aCorruptCacheEntryIsRejected() {
        assertThrows(HomeRegistry.Rejected.class, () -> HomeRegistry.fromMap(Map.of("k", Map.of("kind", "wizard", "id", A))));
        assertThrows(HomeRegistry.Rejected.class, () -> HomeRegistry.fromMap(Map.of("k", "oops")));
    }
}
