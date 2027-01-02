package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
class CanonicalOriginTest {
 @Test void worldKeys(){
  assertEquals("giedi_prime",ItemOrigin.canonical("giedi-prime"));
  assertEquals("sigma_draconis_iv",ItemOrigin.canonical("sigma-draconis-iv"));
  for(String world:new String[]{"salusa_secundus","lobby_base","jarvis-hq","giedi_prime_nether","sigma_draconis_iv_the_end"})
   assertEquals(world,ItemOrigin.canonical(world));
 }
}
