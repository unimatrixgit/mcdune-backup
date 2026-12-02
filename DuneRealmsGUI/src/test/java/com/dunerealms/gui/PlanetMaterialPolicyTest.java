package com.dunerealms.gui;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlanetMaterialPolicyTest {
 @Test void ordosEndHasAnExplicitIndependentStyle(){
  var aliases=Map.of("sigma_draconis_iv","sigma_draconis_iv","sigma_draconis_iv_the_end","sigma_draconis_iv_the_end");
  assertEquals("sigma_draconis_iv_the_end",PlanetMaterialPolicy.profile("sigma_draconis_iv_the_end",aliases));
  assertEquals("sigma_draconis_iv",PlanetMaterialPolicy.profile("sigma_draconis_iv",aliases));
  assertNull(PlanetMaterialPolicy.profile("giedi_prime_the_end",aliases));
  assertDoesNotThrow(()->PlanetMaterialPolicy.validate("sigma_draconis_iv_the_end","https://www.dunerealms.com/downloads/DuneRealms-Materials-sigma_draconis_iv_the_end-v2.zip","0123456789abcdef0123456789abcdef01234567"));
 }
 @Test void harkonnenNetherUsesItsOwnPinnedStyleWithoutChangingOtherDimensions(){
  var aliases=Map.of("giedi_prime","giedi_prime","giedi_prime_nether","giedi_prime_nether");
  assertEquals("giedi_prime_nether",PlanetMaterialPolicy.profile("Giedi_Prime_Nether",aliases));
  assertEquals("giedi_prime",PlanetMaterialPolicy.profile("giedi_prime",aliases));
  assertNull(PlanetMaterialPolicy.profile("caladan_nether",aliases));
  assertDoesNotThrow(()->PlanetMaterialPolicy.validate("giedi_prime_nether","https://www.dunerealms.com/downloads/DuneRealms-Materials-giedi_prime_nether-v2.zip","0123456789abcdef0123456789abcdef01234567"));
 }
 @Test void exactWorldAliasesDoNotLeakPlanetTexturesIntoNetherOrUnknownWorlds(){
  var aliases=Map.of("arrakduin","arrakis","guild_lobby","guild","world","caladan");
  assertEquals("arrakis",PlanetMaterialPolicy.profile("Arrakduin",aliases));
  assertEquals("guild",PlanetMaterialPolicy.profile("guild_lobby",aliases));
  assertEquals("caladan",PlanetMaterialPolicy.profile("world",aliases));
  assertNull(PlanetMaterialPolicy.profile("Arrakduin_nether",aliases));
  assertNull(PlanetMaterialPolicy.profile("world_the_end",aliases));
  assertNull(PlanetMaterialPolicy.profile("somewhere_else",aliases));
 }
 @Test void onlyMatchingImmutableHostedPacksAndRealSha1PinsAreAccepted(){
  String url="https://www.dunerealms.com/downloads/DuneRealms-Materials-arrakis-v1.zip",hash="0123456789abcdef0123456789abcdef01234567";
  assertDoesNotThrow(()->PlanetMaterialPolicy.validate("arrakis",url,hash));
  assertThrows(IllegalArgumentException.class,()->PlanetMaterialPolicy.validate("caladan",url,hash));
  assertThrows(IllegalArgumentException.class,()->PlanetMaterialPolicy.validate("arrakis",url.replace("https:","http:"),hash));
  assertThrows(IllegalArgumentException.class,()->PlanetMaterialPolicy.validate("arrakis",url.replace("www.dunerealms.com","evil.example"),hash));
  assertThrows(IllegalArgumentException.class,()->PlanetMaterialPolicy.validate("arrakis",url+"?changed=true",hash));
  assertThrows(IllegalArgumentException.class,()->PlanetMaterialPolicy.validate("arrakis",url,"not-a-sha1"));
 }
}
