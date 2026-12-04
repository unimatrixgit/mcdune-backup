package com.dunerealms.gui;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;

/** Main-thread readiness for configuration-phase server packs and later play-phase updates. */
final class MenuPackReadiness {
 private final UUID packId;
 private final boolean serverOwned;
 private final Set<UUID> ready=new HashSet<>(),observed=new HashSet<>();
 MenuPackReadiness(UUID packId,boolean serverOwned){this.packId=packId;this.serverOwned=serverOwned;}
 // Paper records configuration responses on the connection, without a Bukkit player event.
 // Read once at join, only for the exact server-owned pack already validated against server.properties.
 boolean configurationJoined(UUID player,Status status){
  if(!serverOwned||!observed.add(player))return false;
  return status==Status.SUCCESSFULLY_LOADED&&ready.add(player);
 }
 boolean status(UUID player,UUID incoming,Status status){
  if(!packId.equals(incoming))return false;
  observed.add(player);
  if(status==Status.SUCCESSFULLY_LOADED)return ready.add(player);
  ready.remove(player);return false;
 }
 void proxyVerified(UUID player){ready.add(player);}
 boolean loaded(UUID player){return ready.contains(player);}
 void forget(UUID player){ready.remove(player);observed.remove(player);}
}
