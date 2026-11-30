package com.dunerealms.jarvis;
import org.bukkit.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FlightObservationsTest {
 @Test void stepsRequireTheirPlanetDimensionAndProcessingAction(){
  assertEquals("flight_scrap",FlightObservations.metric("giedi-prime",World.Environment.NETHER,Material.NETHERITE_SCRAP,true));
  assertNull(FlightObservations.metric("giedi-prime",World.Environment.NORMAL,Material.NETHERITE_SCRAP,true));
  assertNull(FlightObservations.metric("giedi-prime",World.Environment.NETHER,Material.NETHERITE_SCRAP,false));
  assertEquals("flight_iron",FlightObservations.metric("kaitain",World.Environment.NORMAL,Material.IRON_INGOT,true));
  assertNull(FlightObservations.metric("kaitain",World.Environment.NORMAL,Material.IRON_INGOT,false));
  assertEquals("flight_membrane",FlightObservations.metric("caladan",World.Environment.NORMAL,Material.PHANTOM_MEMBRANE,false));
  assertEquals("flight_diamond",FlightObservations.metric("sigma-draconis-iv",World.Environment.NORMAL,Material.DIAMOND,false));
  assertNull(FlightObservations.metric("arrakis",World.Environment.NORMAL,Material.DIAMOND,false));
  assertNull(FlightObservations.metric("lobby",World.Environment.THE_END,Material.ELYTRA,false));
 }
}
