package com.example.dunerealms;

import io.netty.channel.embedded.EmbeddedChannel;
import net.kyori.adventure.text.TextComponent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HydrationHudTest {
 @Test void boatsKeepTheNormalHudWhileOtherMountsKeepTheirFallback(){
  assertTrue(HydrationHud.supportsVehicle(null));
  assertTrue(HydrationHud.supportsVehicle(org.mockito.Mockito.mock(org.bukkit.entity.Boat.class)));
  assertTrue(HydrationHud.supportsVehicle(org.mockito.Mockito.mock(org.bukkit.entity.ChestBoat.class)));
  assertFalse(HydrationHud.supportsVehicle(org.mockito.Mockito.mock(org.bukkit.entity.Horse.class)));
 }
 @Test void boundedHalfDropletsNeverRoundAnEmptyProfileUp(){
  assertEquals(0,HydrationHud.step(0));assertEquals(1,HydrationHud.step(.01));
  assertEquals(10,HydrationHud.step(50));assertEquals(20,HydrationHud.step(100));
  for(double invalid:new double[]{Double.NaN,Double.POSITIVE_INFINITY,-1,101})assertThrows(IllegalArgumentException.class,()->HydrationHud.step(invalid));
 }
 @Test void bothLayoutsEncodeTheSameAuthoritativeValueWithoutPlainTextFallbackGlyphs(){
  for(int step=0;step<=20;step++)for(boolean air:new boolean[]{false,true}){
   double value=step*5;String java=((TextComponent)HydrationHud.javaBar(value,air)).content();
   assertEquals(3,java.length());assertEquals((air?0xE820:0xE800)+step,java.charAt(1));assertTrue(HydrationHud.own(java));
   String bedrock=HydrationHud.bedrockBar(value,air);assertTrue(HydrationHud.own(bedrock));assertEquals("DRHYD:"+step+(air?":air":""),bedrock);
  }
  assertFalse(HydrationHud.own("Sardaukar raid in 10 seconds"));assertFalse(HydrationHud.own("DRHYD:999"));
 }
 @Test void otherActionbarsPassThroughAndHaveAnUninterruptedThreeSecondWindow(){
  EmbeddedChannel channel=new EmbeddedChannel();HydrationHud.Output output=new HydrationHud.Output(channel);channel.pipeline().addLast(output);
  try{
   Object message=new Object();assertTrue(channel.writeOutbound(message));assertSame(message,channel.readOutbound());
   output.lastOwned=true;output.observe("Raid warning",100);assertFalse(output.lastOwned);assertTrue(output.suppressed(100));assertTrue(output.suppressed(3_000_000_099L));assertFalse(output.suppressed(3_000_000_100L));
   output.observe("DRHYD:20",4_000_000_000L);assertFalse(output.suppressed(4_000_000_000L));
  }finally{channel.finishAndReleaseAll();}
 }
}
