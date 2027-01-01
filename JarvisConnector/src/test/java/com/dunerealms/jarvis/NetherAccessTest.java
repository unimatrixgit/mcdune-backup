package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class NetherAccessTest {
 @Test void onlyHarkonnenCanUseNativeNetherPortals(){assertTrue(NetherAccess.allowed("giedi-prime"));assertTrue(NetherAccess.allowed("giedi_prime"));for(String server:new String[]{"lobby","arrakis","caladan","kaitain","sigma-draconis-iv"})assertFalse(NetherAccess.allowed(server));}
 @Test void kaitainRouteIsLimitedToItsTwoNormalWorlds(){
  var a=world("kaitain",org.bukkit.World.Environment.NORMAL);var b=world("salusa_secundus",org.bukkit.World.Environment.NORMAL);
  assertTrue(NetherAccess.nativeRoute("kaitain",a,b));assertTrue(NetherAccess.nativeRoute("kaitain",b,a));
  assertTrue(NetherAccess.nativeRoute("kaitain",a,null));assertFalse(NetherAccess.nativeRoute("kaitain",a,a));
  assertFalse(NetherAccess.nativeRoute("kaitain",a,world("kaitain_nether",org.bukkit.World.Environment.NETHER)));
  assertFalse(NetherAccess.nativeRoute("caladan",a,b));assertFalse(NetherAccess.nativeRoute("kaitain",world("world",org.bukkit.World.Environment.NORMAL),b));
 }
 private org.bukkit.World world(String name,org.bukkit.World.Environment env){var w=org.mockito.Mockito.mock(org.bukkit.World.class);org.mockito.Mockito.when(w.getName()).thenReturn(name);org.mockito.Mockito.when(w.getEnvironment()).thenReturn(env);org.mockito.Mockito.when(w.getUID()).thenReturn(java.util.UUID.randomUUID());return w;}
 @Test void onlyOrdosCanUseNativeEndPortals(){assertTrue(NetherAccess.endAllowed("sigma-draconis-iv"));assertTrue(NetherAccess.endAllowed("sigma_draconis_iv"));for(String server:new String[]{"lobby","arrakis","caladan","kaitain","giedi-prime"})assertFalse(NetherAccess.endAllowed(server));}
}
