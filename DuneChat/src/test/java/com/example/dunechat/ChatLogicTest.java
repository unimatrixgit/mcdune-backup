package com.example.dunechat;

import com.example.dunechat.ChatLogic.Channel;
import com.example.dunechat.ChatLogic.Identity;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatLogicTest {
    private static Identity parse(String briefing, String house, String race) {
        return ChatLogic.parse(JsonParser.parseString(briefing).getAsJsonObject(), house, race, 16);
    }
    private static final String CLAN = "aaaaaaaa-0000-0000-0000-000000000001";
    private static final String COMPANY = "bbbbbbbb-0000-0000-0000-000000000001";
    private static final String OTHER = "aaaaaaaa-0000-0000-0000-000000000002";
    private static final java.util.UUID ACTOR = java.util.UUID.fromString("cccccccc-0000-0000-0000-000000000001");

    private static Identity proof(Identity display, String clan, String company) {
        return ChatLogic.withMembership(display, new ChatLogic.Membership(clan, company, 100000L), 100001L);
    }

    private static final String DATA = "{\"briefing\":{\"identity\":{\"staff\":false,\"vip\":true,\"clans\":[{\"id\":\"c1\",\"name\":\"Sand Hawks\",\"tag\":\"HAWK\"},{\"name\":\"Second\"}],\"companies\":[{\"id\":\"k1\",\"name\":\"Spice Co\"}]}}}";

    @Test void parsesClanCompanyAndUsesOnlyTheFirstOfEach() {
        Identity i = proof(parse(DATA, "fremen", "Fremen"), CLAN, COMPANY);
        assertEquals(CLAN, i.clanKey()); assertEquals("HAWK", i.clanTag());
        assertEquals(COMPANY, i.companyKey()); assertEquals("Spice Co", i.companyName());
        assertTrue(i.vip()); assertFalse(i.staff());
    }

    @Test void prefixFollowsConfiguredOrderAndSkipsMissingParts() {
        Identity i = proof(parse(DATA, "fremen", "Fremen"), CLAN, COMPANY);
        assertEquals("&6&l[VIP]&r &b[Fremen]&r &6[HAWK]&r &3[Spice Co]&r", ChatLogic.prefix(i, List.of("staff", "race", "clan", "company")));
        assertEquals("&3[Spice Co]&r &b[Fremen]&r", ChatLogic.prefix(i, List.of("company", "race")));
        assertEquals("", ChatLogic.prefix(Identity.NONE, List.of("staff", "race", "clan", "company")));
    }

    @Test void colourAndMarkupCannotBeInjectedThroughNames() {
        Identity i = parse("{\"briefing\":{\"identity\":{\"clans\":[{\"tag\":\"&4EVIL<red>§k\"}]}}}", "atreides", "&cRace%");
        assertFalse(ChatLogic.prefix(i, List.of("race", "clan")).contains("§"));
        assertEquals("4EVILredk", i.clanTag(), "markup characters are removed, nothing is interpreted");
        assertEquals("cRace", i.race());
    }

    @Test void privateChannelsReachOnlyTheSameGroup() {
        Identity me = proof(parse(DATA, "fremen", "Fremen"), CLAN, COMPANY);
        Identity mate = proof(parse(DATA, "fremen", "Fremen"), CLAN, COMPANY);
        Identity otherClan = proof(Identity.NONE, OTHER, COMPANY);
        assertTrue(ChatLogic.receives(Channel.CLAN, me, mate, false, false));
        assertFalse(ChatLogic.receives(Channel.CLAN, me, otherClan, false, false));
        assertTrue(ChatLogic.receives(Channel.COMPANY, me, otherClan, false, false), "same company, different clan");
        assertFalse(ChatLogic.receives(Channel.CLAN, me, Identity.NONE, false, false));
        assertTrue(ChatLogic.receives(Channel.CLAN, me, Identity.NONE, true, true), "spy sees it");
    }

    @Test void aClanAndACompanyAreIndependent() {
        Identity onlyCompany = proof(Identity.NONE, "", COMPANY);
        assertFalse(ChatLogic.canSend(Channel.CLAN, onlyCompany, false));
        assertTrue(ChatLogic.canSend(Channel.COMPANY, onlyCompany, false));
    }

    @Test void staffChatNeedsThePermissionToSendAndToRead() {
        assertFalse(ChatLogic.canSend(Channel.STAFF, Identity.NONE, false));
        assertTrue(ChatLogic.canSend(Channel.STAFF, Identity.NONE, true));
        assertTrue(ChatLogic.receives(Channel.STAFF, Identity.NONE, Identity.NONE, true, false));
        assertFalse(ChatLogic.receives(Channel.STAFF, Identity.NONE, Identity.NONE, false, true), "spy alone is not staff chat");
    }

    @Test void missingBriefingGivesNoPrefixAndNoGroups() {
        Identity i = ChatLogic.parse(null, null, null, 16);
        assertEquals("", ChatLogic.prefix(i, List.of("race", "clan", "company")));
        assertFalse(ChatLogic.inGroup(Channel.CLAN, i));
    }

    @Test void onlyFreshExplicitMembershipAuthorizesPrivateChat() {
        var display = parse(DATA, "fremen", "Fremen");
        assertFalse(ChatLogic.canSend(Channel.CLAN, display, false), "public label alone grants nothing");
        var response = JsonParser.parseString("""
            {"ok":true,"schema":1,"observedAt":100000,"clans":[
              {"id":"%s","lifecycle":"active","canManage":true,"members":[]},
              {"id":"%s","lifecycle":"active","members":[{"uuid":"%s"}]}
            ],"companies":[]}
            """.formatted(OTHER, CLAN, ACTOR)).getAsJsonObject();
        var membership = ChatLogic.memberships(response, ACTOR, 100001L);
        assertEquals(CLAN, membership.clan());
        assertTrue(ChatLogic.canSend(Channel.CLAN, ChatLogic.withMembership(display, membership, 100001L), false));
        assertFalse(ChatLogic.canSend(Channel.CLAN, ChatLogic.withMembership(display, membership, 145001L), false));
    }
}
