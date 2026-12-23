package com.dunerealms.menus;

import com.google.gson.JsonObject;
import java.util.UUID;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JarvisBackendTest {
    @Test void purchaseUsesTheShownOpaqueIdPriceQuantityAndSameRequestReference() {
        var offer = new Backend.Listing("offer:018a", "Spice", Material.PAPER, "Guild", 12550, 16, null, true);
        UUID id = UUID.randomUUID();
        var request = JarvisBackend.purchaseRequest(offer, 4, id);
        assertEquals("offer:018a", request.get("listingId").getAsString());
        assertEquals(12550, request.get("priceMinor").getAsLong());
        assertEquals(4, request.get("amount").getAsInt());
        assertEquals(request, JarvisBackend.purchaseRequest(offer, 4, id));
    }

    @Test void kitPurchaseUsesThePublishedVersion() {
        var offer = new Backend.Listing("kit:019b", "Kit", Material.PAPER, "Guild", 75500, 1, 7, true);
        var request = JarvisBackend.purchaseRequest(offer, 1, UUID.randomUUID());
        assertEquals("buy_kit", request.get("action").getAsString());
        assertEquals("kit:019b", request.get("kitsetId").getAsString());
        assertEquals(7, request.get("listingVersion").getAsInt());
        assertFalse(request.has("listingId"));
    }

    @Test void journalDoesNotOfferNativeStartForWebsiteOrCompletedMissions() {
        var row = new JsonObject();
        row.addProperty("canStart", true);
        row.addProperty("state", "pending");
        assertTrue(JarvisBackend.canStart(row));
        row.addProperty("state", "completed");
        assertFalse(JarvisBackend.canStart(row));
        row.addProperty("state", "pending");
        var requirements = new JsonObject();
        requirements.addProperty("website", true);
        requirements.addProperty("minecraft", false);
        row.add("executionRequirements",requirements);
        assertFalse(JarvisBackend.canStart(row));
    }
    @Test void organisationActionRequiresTheShownIdentityAndRevision() {
        var shown = new Backend.Org("Guild", "Member", 3, null, "clan:11", "8", "");
        var current = new JsonObject();
        current.addProperty("id", "clan:11");
        current.addProperty("authorityVersion", "8");
        assertTrue(JarvisBackend.matchesOrganisation(shown, current));
        assertFalse(JarvisBackend.matchesOrganisation(null, current));
        current.addProperty("authorityVersion", "9");
        assertFalse(JarvisBackend.matchesOrganisation(shown, current));
        current.addProperty("authorityVersion", "8");
        current.addProperty("id", "clan:12");
        assertFalse(JarvisBackend.matchesOrganisation(shown, current));
    }

    @Test void decisionRequiresOneEligibleAccountOrExplicitlyNoFunding() {
        var decision = new JsonObject();
        decision.addProperty("feeMinor", "1500");
        var accounts = new com.google.gson.JsonArray();
        decision.add("accounts", accounts);
        assertNull(JarvisBackend.decisionAccount(decision));
        var eligible = new JsonObject();
        eligible.addProperty("availableMinor", "1500");
        eligible.addProperty("id", "org:1");
        accounts.add(eligible);
        assertEquals("org:1", JarvisBackend.decisionAccount(decision));
        var second = eligible.deepCopy();
        second.addProperty("id", "org:2");
        accounts.add(second);
        assertNull(JarvisBackend.decisionAccount(decision));
        decision.addProperty("fundingRequired", false);
        assertEquals("", JarvisBackend.decisionAccount(decision));
        decision.add("parameters", new JsonObject());
        assertNull(JarvisBackend.decisionAccount(decision));
        decision.remove("parameters");
        decision.addProperty("kind", "website");
        assertNull(JarvisBackend.decisionAccount(decision));
    }
    @Test void selectedOrganisationResolvesExactMembershipAndNeverFallsBackToAnother() throws Exception {
        var rows = new com.google.gson.JsonArray();
        var other = new JsonObject();
        other.addProperty("id", "clan:88");
        var chosen = new JsonObject();
        chosen.addProperty("id", "clan:11");
        rows.add(other);
        rows.add(chosen);
        assertSame(chosen, JarvisBackend.selectOrganisation(rows, "clan:11"));
        rows.remove(chosen);
        assertThrows(java.io.IOException.class, () -> JarvisBackend.selectOrganisation(rows, "clan:11"));
    }    @Test void nativeTurnInKeepsExactSupplyAndContactAndDisappearsWhenClaimable() {
        var row = new JsonObject();
        row.addProperty("state", "active");
        var supply = new JsonObject();
        supply.addProperty("role", "stilgar");
        supply.addProperty("item", "jerboa_water_vial");
        supply.addProperty("label", "Water Vials");
        supply.addProperty("quantity", 6);
        row.add("supply", supply);
        assertEquals(new Backend.TurnIn("prepare_pol_supply","stilgar","jerboa_water_vial","Water Vials",6),
            JarvisBackend.turnIn(row));
        row.addProperty("canClaim", true);
        assertNull(JarvisBackend.turnIn(row));
    }}
