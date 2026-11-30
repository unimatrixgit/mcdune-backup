package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class NetherAccessTest {
 @Test void onlyHarkonnenCanUseNativeNetherPortals(){assertTrue(NetherAccess.allowed("giedi-prime"));assertTrue(NetherAccess.allowed("giedi_prime"));for(String server:new String[]{"lobby","arrakis","caladan","kaitain","sigma-draconis-iv"})assertFalse(NetherAccess.allowed(server));}
 @Test void onlyOrdosCanUseNativeEndPortals(){assertTrue(NetherAccess.endAllowed("sigma-draconis-iv"));assertTrue(NetherAccess.endAllowed("sigma_draconis_iv"));for(String server:new String[]{"lobby","arrakis","caladan","kaitain","giedi-prime"})assertFalse(NetherAccess.endAllowed(server));}
}
