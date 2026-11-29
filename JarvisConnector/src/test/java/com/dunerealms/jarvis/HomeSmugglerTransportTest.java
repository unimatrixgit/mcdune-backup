package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class HomeSmugglerTransportTest {
    @Test void expiryCanRetireUnpaidPendingButNeverPaidOrReviewEvidence() {
        var receipt = JsonParser.parseString("""
            {"ticket":{"state":"pending","paid":false,"expiresAt":1200}}
            """).getAsJsonObject();
        assertFalse(HomeSmugglerTransport.expiredPending(receipt, 1199));
        assertTrue(HomeSmugglerTransport.expiredPending(receipt, 1200));
        receipt.addProperty("review", true);
        assertFalse(HomeSmugglerTransport.expiredPending(receipt, 1300));
        receipt.remove("review");
        receipt.getAsJsonObject("ticket").addProperty("paid", true);
        assertFalse(HomeSmugglerTransport.expiredPending(receipt, 1300));
    }

    @Test void onlyBoundTerminalResponsesCanRetireOrMarkReceiptsForReview() {
        var ticket=JsonParser.parseString("{\"requestId\":\"original\",\"state\":\"pending\",\"paid\":false}").getAsJsonObject();
        var expired=JsonParser.parseString("""
            {"requestId":"original","state":"expired","paid":false,"cancelled":true}
            """).getAsJsonObject();
        assertTrue(HomeSmugglerTransport.confirmedExpired(ticket,expired));
        ticket.addProperty("paid",true);
        assertFalse(HomeSmugglerTransport.confirmedExpired(ticket,expired));
        var review=JsonParser.parseString("""
            {"requestId":"original","state":"review","paid":true,"needsReview":true}
            """).getAsJsonObject();
        assertTrue(HomeSmugglerTransport.requiresReview(ticket,review));
        review.addProperty("requestId","different");
        assertFalse(HomeSmugglerTransport.requiresReview(ticket,review));
    }
}
