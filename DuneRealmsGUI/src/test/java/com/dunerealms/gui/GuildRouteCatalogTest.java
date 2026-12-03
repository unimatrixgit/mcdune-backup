package com.dunerealms.gui;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class GuildRouteCatalogTest {
    @Test void centralReasonsAndNamesStayBoundToOneCanonicalWorld() {
        var quote = JsonParser.parseString("""
            {"routes":[
              {"server":"arrakis","name":"Arrakduin","available":true,"fareMinor":12500},
              {"server":"arrakis","name":"Wrong duplicate","available":false,"fareMinor":12500},
              {"server":"sigma_draconis_iv","name":"Sigmadraken IV","available":false,
               "reason":"Current embargo","fareMinor":12500},
              {"server":"unknown","name":"Arrakduin","available":true,"fareMinor":12500}
            ]}
            """).getAsJsonObject();
        var routes = GuildRoutes.catalog(quote);
        assertEquals(2, routes.size());
        assertEquals("Arrakduin", routes.get("arrakis").name());
        assertTrue(routes.get("arrakis").available());
        assertEquals(12500, routes.get("arrakis").fareMinor());
        assertFalse(routes.get("sigma_draconis_iv").available());
        assertEquals("Current embargo", routes.get("sigma_draconis_iv").reason());
    }
    @Test void routeFareAndBountyStayBoundToTheirWorld() {
        var quote = com.google.gson.JsonParser.parseString("""
            {"fareMinor":0,"routes":[
              {"server":"arrakis","name":"Arrakis","available":true,"fareMinor":0},
              {"server":"kaitain","name":"Kaitain","available":true,"fareMinor":7500,"bountyMinor":37500,"reduced":true}]}
            """).getAsJsonObject();
        var offers = GuildRoutes.catalog(quote);
        assertEquals(0, offers.get("arrakis").fareMinor());
        assertEquals(0, offers.get("arrakis").bountyMinor());
        assertEquals(7500, offers.get("kaitain").fareMinor());
        assertEquals(37500, offers.get("kaitain").bountyMinor());
        assertTrue(offers.get("kaitain").reduced());
    }
}
