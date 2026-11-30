package com.dunerealms.jarvis;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.plugin.java.JavaPlugin;
/** Native Nether portals exist only on the Harkonnen server. */
final class NetherAccess implements Listener {
 private final String server;
 NetherAccess(JavaPlugin plugin){String folder=plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName();server=plugin.getConfig().getString("native.server-key",folder).replace('_','-');org.bukkit.Bukkit.getPluginManager().registerEvents(this,plugin);}
 static boolean allowed(String server){return "giedi-prime".equals(server.replace('_','-'));}
 static boolean endAllowed(String server){return "sigma-draconis-iv".equals(server.replace('_','-'));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void player(PlayerPortalEvent event){if(event.getCause()==TeleportCause.NETHER_PORTAL&&!allowed(server)){event.setCancelled(true);event.getPlayer().sendMessage("Nether portals only function on the Harkonnen homeworld.");}else if((event.getCause()==TeleportCause.END_PORTAL||event.getCause()==TeleportCause.END_GATEWAY)&&!endAllowed(server)){event.setCancelled(true);event.getPlayer().sendMessage("End portals only function on the Ordos homeworld.");}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void entity(EntityPortalEvent event){var at=event.getFrom().getBlock().getType();boolean end=at==org.bukkit.Material.END_PORTAL||at==org.bukkit.Material.END_GATEWAY||event.getFrom().getWorld().getEnvironment()==org.bukkit.World.Environment.THE_END||(event.getTo()!=null&&event.getTo().getWorld()!=null&&event.getTo().getWorld().getEnvironment()==org.bukkit.World.Environment.THE_END);if(end?!endAllowed(server):!allowed(server))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void create(PortalCreateEvent event){if(!allowed(server)&&event.getReason()!=PortalCreateEvent.CreateReason.END_PLATFORM)event.setCancelled(true);else if(event.getReason()==PortalCreateEvent.CreateReason.END_PLATFORM&&!endAllowed(server))event.setCancelled(true);}
}
