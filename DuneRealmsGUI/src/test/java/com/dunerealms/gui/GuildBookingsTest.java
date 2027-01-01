package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
class GuildBookingsTest {
 @Test void immediateStillChecksAccessHouseAndPrice(){
  var b=new GuildBookings();var p=UUID.randomUUID();
  var permit=new GuildBookings.Permit("atreides",UUID.randomUUID(),1);
  var t=b.immediate(p,permit,"kaitain",15000,java.util.Set.of("kaitain"));
  assertTrue(t.matches(permit,15000,650));assertFalse(t.matches(permit,0,650));
  assertFalse(t.matches(new GuildBookings.Permit("atreides",UUID.randomUUID(),2),15000,650));
  assertThrows(IllegalArgumentException.class,()->b.immediate(p,permit,"arrakis",0,java.util.Set.of("caladan")));
  assertNull(b.get(p));
 }
 @Test void openTravelBooksAnyQuotedWorldButNeverAnUnquotedOne(){
  var permit=new GuildBookings.Permit("atreides",UUID.randomUUID(),1);var bookings=new GuildBookings();
  var booking=bookings.book(UUID.randomUUID(),permit,"arrakis",100,0,java.util.Set.of("caladan","arrakis"));assertTrue(booking.matches(permit,100,1));assertFalse(GuildRoutes.allowed("atreides","arrakis"));
  assertTrue(bookings.book(UUID.randomUUID(),permit,"kaitain",100,0,java.util.Set.of("kaitain")).matches(permit,100,1));
  assertThrows(IllegalArgumentException.class,()->bookings.book(UUID.randomUUID(),permit,"kaitain",100,0,java.util.Set.of("caladan")));
  assertThrows(IllegalArgumentException.class,()->bookings.book(UUID.randomUUID(),permit,"nowhere",100,0,java.util.Set.of("nowhere")));
 }
 private final GuildBookings.Permit atreides=new GuildBookings.Permit("atreides",UUID.randomUUID(),1);
 @Test void fiveCanonicalHouseRoutesNeverGrantAnotherHouseDestination(){
  assertEquals(5,GuildRoutes.ALL.size());assertEquals("caladan",GuildRoutes.home("atreides").world());assertEquals("arrakis",GuildRoutes.home("fremen").world());assertNull(GuildRoutes.home(null));
  for(var route:GuildRoutes.ALL)for(var other:GuildRoutes.ALL)assertEquals(route==other,GuildRoutes.allowed(route.house(),other.world()));
  assertThrows(IllegalArgumentException.class,()->new GuildBookings().book(UUID.randomUUID(),atreides,"arrakis",100,1));
 }
 @Test void closedWindowBookingsWaitAndOpenWindowBookingsTravelImmediately(){
  var queue=new GuildBookings();UUID player=UUID.randomUUID();var one=queue.book(player,atreides,"caladan",100,899);
  assertEquals(1200,one.departureAt());assertTrue(queue.due(899).isEmpty());assertSame(one,queue.book(player,atreides,"caladan",100,899));assertEquals(1,queue.due(1200).size());assertTrue(queue.due(1200).isEmpty());assertEquals(1275,queue.book(player,atreides,"caladan",100,1275).departureAt());
 }
 @Test void changedKeysFaresLateRunsAndCancelledSessionsCannotDepart(){
  var queue=new GuildBookings();UUID player=UUID.randomUUID();var booking=queue.book(player,atreides,"caladan",100,0);
  assertTrue(booking.matches(atreides,100,0));assertTrue(booking.matches(atreides,100,299));assertFalse(booking.matches(new GuildBookings.Permit("atreides",UUID.randomUUID(),2),100,1));assertFalse(booking.matches(atreides,101,1));assertFalse(booking.matches(atreides,100,300));assertFalse(booking.matches(atreides,100,1200));
  assertTrue(queue.cancel(player));assertTrue(queue.due(900).isEmpty());assertThrows(IllegalArgumentException.class,()->new GuildBookings.Permit("bene",UUID.randomUUID(),1));
 }
}
