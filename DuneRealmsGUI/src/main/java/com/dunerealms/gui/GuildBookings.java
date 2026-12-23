package com.dunerealms.gui;
import java.util.*;
/** A transient boarding request, never an entitlement or payment receipt. */
final class GuildBookings {
 record Permit(String house,UUID keyId,int version){Permit{if(GuildRoutes.home(house)==null||keyId==null||version<1)throw new IllegalArgumentException("A current House key is required");}}
 record Booking(UUID player,Permit permit,String world,int fare,long departureAt,UUID requestId){
  boolean matches(Permit current,int currentFare,long now){return permit.equals(current)&&fare==currentFare&&GuildRoutes.candidate(current.house(),world)&&(departureAt==-1||DepartureWindow.open(now)&&now>=departureAt&&Math.floorDiv(now,DepartureWindow.CYCLE)==Math.floorDiv(departureAt,DepartureWindow.CYCLE));}
 }
 private final Map<UUID,Booking> bookings=new HashMap<>();
 Booking book(UUID player,Permit permit,String world,int fare,long now){
  return book(player,permit,world,fare,now,Set.of(GuildRoutes.home(permit.house()).world()));
 }
 Booking book(UUID player,Permit permit,String world,int fare,long now,Set<String> quotedDestinations){
  if(!quotedDestinations.contains(world)||!GuildRoutes.candidate(permit.house(),world)||fare<0)throw new IllegalArgumentException("This world is unavailable for your House");
  Booking old=bookings.get(player);if(old!=null){if(old.permit().equals(permit)&&old.world().equals(world)&&old.fare()==fare)return old;throw new IllegalStateException("Cancel your existing booking before changing it");}
  Booking booking=new Booking(player,permit,world,fare,DepartureWindow.nextBoarding(now),UUID.randomUUID());bookings.put(player,booking);return booking;
 }
 Booking immediate(UUID player,Permit permit,String world,int fare,Set<String> eligible){
  if(!eligible.contains(world)||!GuildRoutes.candidate(permit.house(),world)||fare<0)throw new IllegalArgumentException("Invalid route");
  bookings.remove(player);
  return new Booking(player,permit,world,fare,-1,UUID.randomUUID());
 }
 Booking get(UUID player){return bookings.get(player);}
 boolean cancel(UUID player){return bookings.remove(player)!=null;}
 List<Booking> due(long now){List<Booking> due=new ArrayList<>();for(var iterator=bookings.values().iterator();iterator.hasNext();){Booking booking=iterator.next();if(booking.departureAt()<=now){due.add(booking);iterator.remove();}}return List.copyOf(due);}
 void clear(){bookings.clear();}
}
