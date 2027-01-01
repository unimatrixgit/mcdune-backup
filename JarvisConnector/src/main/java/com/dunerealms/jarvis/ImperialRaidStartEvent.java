package com.dunerealms.jarvis;

import org.bukkit.Location;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired when an Imperial raid party spawns. A war or reputation hook can listen without touching the raid code. */
public final class ImperialRaidStartEvent extends Event {
 private static final HandlerList HANDLERS=new HandlerList();
 private final String ordererClanId,targetClanId;private final Location home;private final int retaliationLevel;private final boolean warThresholdReached;
 ImperialRaidStartEvent(String ordererClanId,String targetClanId,Location home){this(ordererClanId,targetClanId,home,0,false);}
 ImperialRaidStartEvent(String ordererClanId,String targetClanId,Location home,int retaliationLevel,boolean warThresholdReached){this.retaliationLevel=retaliationLevel;this.warThresholdReached=warThresholdReached;this.ordererClanId=ordererClanId;this.targetClanId=targetClanId;this.home=home.clone();}
 public String ordererClanId(){return ordererClanId;}
 public String targetClanId(){return targetClanId;}
 /** 0 for a fresh raid, +1 per unbroken retaliation. */
 public int retaliationLevel(){return retaliationLevel;}
 /** True once the configured number of retaliations in a row is reached (default 3); nothing here starts the war. */
 public boolean warThresholdReached(){return warThresholdReached;}
 public Location home(){return home.clone();}
 @Override public HandlerList getHandlers(){return HANDLERS;}
 public static HandlerList getHandlerList(){return HANDLERS;}
}
