package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GuildTransportTest {
 @Test void logicalNamesStayOnTicketsAndOnlyProxyNamesGoOnWire(){
  for(String world:new String[]{"caladan","arrakis","giedi_prime","kaitain","sigma_draconis_iv"}){
   var request=GuildTransport.returnRequest(java.util.UUID.randomUUID(),world,false);
   assertEquals(world,request.get("sourceWorld").getAsString());
   assertEquals("lobby",request.get("destination").getAsString());
   assertEquals("spacing-guild",GuildTransport.proxyTarget("lobby"));
   assertEquals(world.replace('_','-'),GuildTransport.proxyTarget(world));
  }
 }
}
