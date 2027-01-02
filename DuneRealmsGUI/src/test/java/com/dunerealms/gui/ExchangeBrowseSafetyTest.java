package com.dunerealms.gui;
import com.google.gson.JsonObject;import java.util.*;import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class ExchangeBrowseSafetyTest {
 @Test void unresolvedAttemptKeepsOriginalReferenceQuantityAndListing(){var old=new JsonObject();old.addProperty("id","9");var pending=new ExchangeMenus.Purchase(old,1,UUID.randomUUID());var candidate=new ExchangeMenus.Purchase(new JsonObject(),64,UUID.randomUUID());var result=ExchangeMenus.resume(candidate,pending);assertSame(pending,result);assertEquals(pending.request(),result.request());assertEquals(1,result.amount());assertEquals("9",result.row().get("id").getAsString());assertSame(candidate,ExchangeMenus.resume(candidate,null));}
 @Test void quantityPresetsCannotAdvertiseUnavailableAmounts(){assertEquals(List.of(),ExchangeQuantity.presets(1));assertEquals(List.of(16),ExchangeQuantity.presets(24));assertEquals(List.of(16,32),ExchangeQuantity.presets(32));assertEquals(List.of(16,32,64),ExchangeQuantity.presets(64));}
 @Test void listingNamesKeepVanillaGoodsVisibleAndIdentifyOwnGoods(){
  var serializer=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
  var custom=net.kyori.adventure.text.Component.text("Dune blade",net.kyori.adventure.text.format.NamedTextColor.RED);
  assertEquals("Carrot",serializer.serialize(ExchangeMenus.listingName(null,"Carrot",false)));
  assertEquals("Yours · Spruce Log",serializer.serialize(ExchangeMenus.listingName(net.kyori.adventure.text.Component.empty(),"Spruce Log",true)));
  assertSame(custom,ExchangeMenus.listingName(custom,"A different title",false));
  assertSame(custom,ExchangeMenus.listingName(custom,"A different title",true));
 }
 @Test void onlyExactRelistReceiptConfirmsAndRetryKeepsOriginalTerms(){
  var row=new JsonObject();
  row.addProperty("priceMinor",120);
  var purchase=new ExchangeMenus.Purchase(row,3,UUID.randomUUID()).resale(150);
  assertSame(purchase,ExchangeMenus.resume(purchase.resale(180),purchase));
  var receipt=new JsonObject();
  receipt.addProperty("action","buy_resell");
  receipt.addProperty("state","relisted");
  receipt.addProperty("id",purchase.request().toString());
  receipt.addProperty("resaleListingId","720");
  receipt.addProperty("resalePriceMinor",150);
  receipt.addProperty("quantity",3);
  receipt.addProperty("totalMinor",360);
  assertTrue(ExchangeMenus.resaleConfirmed(receipt,purchase));
  receipt.addProperty("resalePriceMinor",180);
  assertFalse(ExchangeMenus.resaleConfirmed(receipt,purchase));
  receipt.addProperty("resalePriceMinor",150);
  receipt.addProperty("state","delivery_pending");
  assertFalse(ExchangeMenus.resaleConfirmed(receipt,purchase));
  receipt.remove("resaleListingId");
  assertFalse(ExchangeMenus.resaleConfirmed(receipt,purchase));
 }

 @Test void buyAndSellTotalsAndButtons(){
  for(int stock=1;stock<=64;stock++)for(int n=1;n<=stock;n++){
   var selection=new ExchangeQuantity.Selection(stock,n,100000000L);
   assertEquals(100000000L*n,selection.total());
   assertEquals(n>1,selection.canRemove());
   assertEquals(n<stock,selection.canAdd());
  }
  assertThrows(IllegalArgumentException.class,()->new ExchangeQuantity.Selection(10,11,100));
 }
}
