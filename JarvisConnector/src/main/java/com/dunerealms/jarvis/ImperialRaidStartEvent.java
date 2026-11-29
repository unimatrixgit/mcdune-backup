package com.dunerealms.jarvis;

import org.bukkit.Location;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when an Imperial raid party spawns. A war or reputation hook can listen without touching the raid code. */
public final class ImperialRaidStartEvent extends Event {
 private static final HandlerList HANDLERS=new HandlerList();
 private final String ordererClanId,targetClanId;private final Location home;
 ImperialRaidStartEvent(String ordererClanId,String targetClanId,Location home){this.ordererClanId=ordererClanId;this.targetClanId=targetClanId;this.home=home.clone();}
 public String ordererClanId(){return ordererClanId;}
 public String targetClanId(){return targetClanId;}
 public Location home(){return home.clone();}
 @Override public HandlerList getHandlers(){return HANDLERS;}
 public static HandlerList getHandlerList(){return HANDLERS;}
}
