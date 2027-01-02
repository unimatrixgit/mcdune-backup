package com.example.dunechat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pure chat rules: identity parsing, prefixes and who may read a channel. No Bukkit types. */
final class ChatLogic {
    enum Channel { GLOBAL, LOCAL, CLAN, COMPANY, STAFF }

    /** Group keys are exact central membership UUIDs. Blank means no authorized membership. */
    record Identity(String faction, String race, boolean staff, boolean vip,
                    String clanKey, String clanTag, String companyKey, String companyName) {
        static final Identity NONE = new Identity("", "", false, false, "", "", "", "");
    }

    static String clean(String value, int max) {
        String safe = value == null ? "" : value.replaceAll("[&§%<>\\p{Cntrl}]", "").strip();
        return safe.substring(0, Math.min(Math.max(0, max), safe.length()));
    }

    static String color(String faction) {
        return switch (faction == null ? "" : faction) {
            case "atreides" -> "&a"; case "harkonnen" -> "&c"; case "corrino" -> "&6";
            case "ordos" -> "&e"; case "fremen" -> "&b"; default -> "&f";
        };
    }

    private static boolean flag(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isBoolean() && o.get(k).getAsBoolean();
    }

    private static String text(JsonObject o, String k) {
        JsonElement e = o == null ? null : o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    /** First object in an array field, or null. Only the first group counts: one clan and one company per player. */
    private static JsonObject first(JsonObject o, String k) {
        JsonElement e = o == null ? null : o.get(k);
        if (e == null || !e.isJsonArray()) return null;
        JsonArray a = e.getAsJsonArray();
        return a.isEmpty() || !a.get(0).isJsonObject() ? null : a.get(0).getAsJsonObject();
    }

    /** Reads the same central briefing the nameplates use: briefing.identity.{staff,vip,clans[],companies[]}. */
    static Identity parse(JsonObject data, String faction, String race, int max) {
        JsonObject id = null;
        if (data != null && data.has("briefing") && data.get("briefing").isJsonObject()) {
            JsonObject b = data.getAsJsonObject("briefing");
            if (b.has("identity") && b.get("identity").isJsonObject()) id = b.getAsJsonObject("identity");
        }
        JsonObject clan = first(id, "clans"), company = first(id, "companies");
        String clanName = text(clan, "name"), clanTag = text(clan, "tag");
        String companyName = text(company, "name");
        return new Identity(faction == null ? "" : faction, clean(race, max), flag(id, "staff"), flag(id, "vip"),
            "", clean(clanTag.isBlank() ? clanName : clanTag, max), "", clean(companyName, max));
    }

    static Identity house(JsonObject data, int max) {
        if (data == null) return Identity.NONE;
        String faction = text(data, "selection");
        JsonArray choices = data.getAsJsonArray("choices");
        if (!faction.isBlank() && choices != null) {
            for (JsonElement element : choices) {
                JsonObject choice = element.getAsJsonObject();
                if (faction.equals(text(choice, "id"))) return parse(data, faction, text(choice, "name"), max);
            }
        }
        return parse(data, "", "", max);
    }

    record Membership(String clan, String company, long observedAt) {
        static final Membership NONE = new Membership("", "", 0);
    }

    static Membership memberships(JsonObject data, UUID actor, long now) {
        if (data == null || !flag(data, "ok") || !"1".equals(text(data, "schema"))) return Membership.NONE;
        long observedAt = data.get("observedAt").getAsLong();
        if (observedAt < now - 45_000 || observedAt > now + 5_000) return Membership.NONE;
        return new Membership(memberId(data.getAsJsonArray("clans"), actor),
            memberId(data.getAsJsonArray("companies"), actor), observedAt);
    }

    private static String memberId(JsonArray rows, UUID actor) {
        if (rows == null || rows.size() > 512) return "";
        String found = "";
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            if (!"active".equals(text(row, "lifecycle"))) continue;
            JsonArray members = row.getAsJsonArray("members");
            if (members == null || members.size() > 5_000) continue;
            for (JsonElement member : members) {
                if (!actor.toString().equals(text(member.getAsJsonObject(), "uuid"))) continue;
                String id = canonicalId(text(row, "id"));
                if (id.isEmpty() || !found.isEmpty() && !found.equals(id)) return "";
                found = id;
            }
        }
        return found;
    }

    private static String canonicalId(String id) {
        try {
            String canonical = UUID.fromString(id).toString();
            return canonical.equalsIgnoreCase(id) ? canonical : "";
        } catch (IllegalArgumentException invalid) {
            return "";
        }
    }

    static Identity withMembership(Identity identity, Membership membership, long now) {
        if (membership.observedAt() < now - 45_000) return identity;
        return new Identity(identity.faction(), identity.race(), identity.staff(), identity.vip(),
            membership.clan(), identity.clanTag(), membership.company(), identity.companyName());
    }

    static boolean inGroup(Channel c, Identity i) {
        return switch (c) {
            case CLAN -> !i.clanKey().isBlank();
            case COMPANY -> !i.companyKey().isBlank();
            default -> true;
        };
    }

    static boolean canSend(Channel c, Identity sender, boolean staffPerm) {
        return switch (c) { case STAFF -> staffPerm; case CLAN, COMPANY -> inGroup(c, sender); case GLOBAL, LOCAL -> true; };
    }

    /** Whether {@code viewer} sees a message sent in {@code c} by {@code sender}. */
    static boolean receives(Channel c, Identity sender, Identity viewer, boolean viewerStaff, boolean viewerSpy) {
        return switch (c) {
            case GLOBAL, LOCAL -> true;
            case STAFF -> viewerStaff;
            case CLAN -> inGroup(c, viewer) && viewer.clanKey().equals(sender.clanKey()) || viewerSpy;
            case COMPANY -> inGroup(c, viewer) && viewer.companyKey().equals(sender.companyKey()) || viewerSpy;
        };
    }

    /** Public prefix as legacy ampersand text, in the configured order. Only cleaned values are inserted. */
    static String prefix(Identity i, List<String> order) {
        List<String> parts = new ArrayList<>();
        String c = color(i.faction());
        for (String key : order) {
            switch (key) {
                case "staff" -> { if (i.staff()) parts.add("&c&l[STAFF]&r"); else if (i.vip()) parts.add("&6&l[VIP]&r"); }
                case "race" -> { if (!i.race().isBlank()) parts.add(c + "[" + i.race() + "]&r"); }
                case "clan" -> { if (!i.clanTag().isBlank()) parts.add("&6[" + i.clanTag() + "]&r"); }
                case "company" -> { if (!i.companyName().isBlank()) parts.add("&3[" + i.companyName() + "]&r"); }
                default -> { }
            }
        }
        return String.join(" ", parts);
    }
}
