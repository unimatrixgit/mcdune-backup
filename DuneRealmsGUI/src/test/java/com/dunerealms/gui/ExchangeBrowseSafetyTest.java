package com.dunerealms.gui;
import com.google.gson.JsonObject;import java.util.*;import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class ExchangeBrowseSafetyTest {
 @Test void unresolvedAttemptKeepsOriginalReferenceQuantityAndListing(){var old=new JsonObject();old.addProperty("id","9");var pending=new ExchangeMenus.Purchase(old,1,UUID.randomUUID());var candidate=new ExchangeMenus.Purchase(new JsonObject(),64,UUID.randomUUID());var result=ExchangeMenus.resume(candidate,pending);assertSame(pending,result);assertEquals(pending.request(),result.request());assertEquals(1,result.amount());assertEquals("9",result.row().get("id").getAsString());assertSame(candidate,ExchangeMenus.resume(candidate,null));}
 @Test void quantityPresetsCannotAdvertiseUnavailableAmounts(){assertEquals(List.of(),ExchangeQuantity.presets(1));assertEquals(List.of(16),ExchangeQuantity.presets(24));assertEquals(List.of(16,32),ExchangeQuantity.presets(32));assertEquals(List.of(16,32,64),ExchangeQuantity.presets(64));}
}
