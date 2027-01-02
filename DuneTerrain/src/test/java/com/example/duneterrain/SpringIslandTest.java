package com.example.duneterrain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpringIslandTest {
 @Test void springsLimitedToTwoPlanets(){
  assertTrue(HotSprings.enabled("giedi_prime"));
  assertTrue(HotSprings.enabled("sigma_draconis_iv"));
  assertFalse(HotSprings.enabled("kaitain"));
  assertFalse(HotSprings.enabled("caladan"));
  assertFalse(PlanetMobs.allowed("giedi_prime","SULFUR_CUBE",true));
  assertTrue(PlanetMobs.allowed("sigma_draconis_iv","SULFUR_CUBE",true));
  int candidates=0;
  for(int x=-100;x<100;x++) for(int z=-100;z<100;z++)
   if(HotSprings.candidate(43,x,z)) candidates++;
  assertTrue(candidates>70 && candidates<180);
 }
 @Test void levelLakeRaggedRimAndMineralPatches(){
  int sulfur=0,rock=0;
  java.util.Set<Integer> elevations=new java.util.HashSet<>();
  for(int x=-70;x<=70;x++)for(int z=-70;z<=70;z++){
   double d=Math.hypot(x,z),r=TemperateLandscape.contour(42,x,z,d);
   double h=TemperateLandscape.volcanicHeight(42,x,z,d);
   if(r<=6)assertEquals(TemperateLandscape.SEA+27,h);
   if(d>=12&&d<13)elevations.add((int)Math.round(h));
   if(r>8&&r<50){
    if(TemperateLandscape.sulfurVein(42,x,z,r))sulfur++;else rock++;
   }
  }
  assertTrue(elevations.size()>=3);
  assertTrue(sulfur>500&&rock>500);
 }
 @Test void priceCap(){
  assertEquals(74,SpiceFields.limit(15));
  assertEquals(0,SpiceFields.limit(0));
  for(int price=1;price<=2000;price++)assertTrue(9L*price*SpiceFields.limit(price)<=10000);
 }
 @Test void findOffshoreMushroomFields(){
  for(int x=-30000;x<30000;x+=64) for(int z=-30000;z<30000;z+=64){
   if(TemperateLandscape.atollDistance(42,x,z)>40)continue;
   int h=TemperateLandscape.height(42,x,z,"kaitain");
   assertTrue(h>TemperateLandscape.SEA);
   assertTrue(TemperateLandscape.kaitainMushrooms(42,x,z,h));
   return;
  }
  fail("No offshore island found");
 }
}