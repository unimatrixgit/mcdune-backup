package com.dunerealms.gui;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class MenuPackPolicyTest {
 @Test void unifiedPackMustBeServerOwnedWithExactPublishedIdentity(){String source="a".repeat(40),sha="b".repeat(40),full="c".repeat(64),url="https://www.dunerealms.com/downloads/DuneRealms-Resources-"+source+".zip";var pin=MenuPackPolicy.select(url,sha,full,source,"server",MenuPackPolicy.UNIFIED_ID);assertNotNull(pin);assertTrue(pin.serverOwned());assertNull(MenuPackPolicy.select(url,sha,full,source,"server","bad-id"));var properties=new java.util.Properties();properties.setProperty("resource-pack",url);properties.setProperty("resource-pack-sha1",sha);properties.setProperty("resource-pack-id",MenuPackPolicy.UNIFIED_ID);properties.setProperty("require-resource-pack","true");assertTrue(MenuPackPolicy.serverMatches(properties,pin));properties.setProperty("resource-pack-sha1","d".repeat(40));assertFalse(MenuPackPolicy.serverMatches(properties,pin));}
 @Test void onlyExactImmutableBuiltOverlayIsAccepted(){String source="a".repeat(40),sha="b".repeat(40),sha256="c".repeat(64);String url="https://www.dunerealms.com/downloads/DuneRealms-Menu-"+source+".zip";assertNotNull(MenuPackPolicy.select(url,sha,sha256,source));assertNull(MenuPackPolicy.select(url,sha,sha256,"d".repeat(40)));assertNull(MenuPackPolicy.select("https://www.dunerealms.com/downloads/DuneRealms-Network-Artwork-v6.zip",sha,sha256,source));assertNull(MenuPackPolicy.select(url,"bad",sha256,source));assertNull(MenuPackPolicy.select(null,sha,sha256,source));}
 @Test void wildServerPacksRequireExactVariantAndPinnedIdentity(){
  String source="a".repeat(40),sha="b".repeat(40),full="c".repeat(64);
  String prefix="https://www.dunerealms.com/downloads/DuneRealms-Wild-";
  for(String variant:java.util.List.of("arrakis","fleet")){
   String url=prefix+source+"-"+variant+".zip";
   assertNotNull(MenuPackPolicy.select(url,sha,full,source,"server",MenuPackPolicy.UNIFIED_ID));
   assertNull(MenuPackPolicy.select(url,sha,full,"d".repeat(40),"server",MenuPackPolicy.UNIFIED_ID));
   assertNull(MenuPackPolicy.select(url,sha,full,source,"server","bad-id"));
   assertNull(MenuPackPolicy.select(url,sha,full,source,"overlay",MenuPackPolicy.UNIFIED_ID));
   assertNull(MenuPackPolicy.select(url+"?v=1",sha,full,source,"server",MenuPackPolicy.UNIFIED_ID));
  }
  assertNull(MenuPackPolicy.select(prefix+source+"-lobby.zip",sha,full,source,"server",MenuPackPolicy.UNIFIED_ID));
 }
}
