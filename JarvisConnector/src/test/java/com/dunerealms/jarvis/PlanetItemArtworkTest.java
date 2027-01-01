package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PlanetItemArtworkTest {
 @Test void usesThePackProfileForEachConfiguredAlias(){
  assertEquals("guild",PlanetItemArtwork.profile("guild_lobby"));
  assertEquals("arrakis",PlanetItemArtwork.profile("arrakduin"));
  assertEquals("giedi_prime_nether",PlanetItemArtwork.profile("giedermark_nether"));
  assertEquals("sigma_draconis_iv_the_end",PlanetItemArtwork.profile("sigmadraken_iv_end"));
  assertEquals("sigma_draconis_iv",PlanetItemArtwork.profile("sigmadraken iv"));
 }
 @Test void exactRecipeVariantsIncludeLegacyAndDimensionOrigins(){
  var origins=PlanetItemArtwork.recipeOrigins();
  assertTrue(origins.containsAll(java.util.List.of("lobby","giedi-prime","sigma-draconis-iv",
      "giedermark_nether","sigmadraken_iv_end")));
  assertEquals(origins.stream().distinct().sorted().toList(),origins);
  assertFalse(origins.contains("jarvis-hq"));
  for(var origin:origins)assertNotNull(ItemOrigin.label(origin));
 }
 @Test void preservesPreviouslyWrittenIdsAndDoesNotInferUnknownOrigins(){
  assertEquals("guild",PlanetItemArtwork.profile("lobby"));
  assertEquals("giedi_prime",PlanetItemArtwork.profile("giedi-prime"));
  assertEquals("sigma_draconis_iv",PlanetItemArtwork.profile("sigma-draconis-iv"));
  assertEquals("sigma_draconis_iv",PlanetItemArtwork.profile("sigmadraken-iv"));
  assertEquals("J.A.R.V.I.S. HQ",ItemOrigin.label("jarvis-hq"));
  assertEquals("Sigma Draconis IV · The End",ItemOrigin.label("sigmadraken_iv_end"));
  assertNull(ItemOrigin.label("unknown-world"));
  assertNull(PlanetItemArtwork.profile(null));
 }
}
