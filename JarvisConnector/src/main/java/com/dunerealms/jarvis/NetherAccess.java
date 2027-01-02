package com.dunerealms.jarvis;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.plugin.java.JavaPlugin;
/** Harkonnen Nether travel and the explicit Kaitain / Salusa route. */
final class NetherAccess implements Listener {
 private final String server;
 NetherAccess(JavaPlugin plugin){String folder=plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName();server=plugin.getConfig().getString("native.server-key",folder).replace('_','-');org.bukkit.Bukkit.getPluginManager().registerEvents(this,plugin);}
 static boolean allowed(String server){return "giedi-prime".equals(server.replace('_','-'));}
 static boolean nativeRoute(String server,org.bukkit.World from,org.bukkit.World to){
  if(allowed(server))return true;
  if(!"kaitain".equals(server)||!salusaWorld(from))return false;
  return to==null||salusaWorld(to)&&!from.getUID().equals(to.getUID());
 }
 static boolean salusaWorld(org.bukkit.World world){return world!=null&&world.getEnvironment()==org.bukkit.World.Environment.NORMAL&&("kaitain".equals(world.getName())||"salusa_secundus".equals(world.getName()));}
 static boolean endAllowed(String server){return "sigma-draconis-iv".equals(server.replace('_','-'));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void player(PlayerPortalEvent event){if(event.getCause()==TeleportCause.NETHER_PORTAL&&!nativeRoute(server,event.getFrom().getWorld(),event.getTo()==null?null:event.getTo().getWorld())){event.setCancelled(true);event.getPlayer().sendMessage("Nether portals connect Kaitain with Salusa Secundus, or travel within the Harkonnen system.");}else if((event.getCause()==TeleportCause.END_PORTAL||event.getCause()==TeleportCause.END_GATEWAY)&&!endAllowed(server)){event.setCancelled(true);event.getPlayer().sendMessage("End portals only function on the Ordos homeworld.");}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void entity(EntityPortalEvent event){var at=event.getFrom().getBlock().getType();boolean end=at==org.bukkit.Material.END_PORTAL||at==org.bukkit.Material.END_GATEWAY||event.getFrom().getWorld().getEnvironment()==org.bukkit.World.Environment.THE_END||(event.getTo()!=null&&event.getTo().getWorld()!=null&&event.getTo().getWorld().getEnvironment()==org.bukkit.World.Environment.THE_END);if(end?!endAllowed(server):!nativeRoute(server,event.getFrom().getWorld(),event.getTo()==null?null:event.getTo().getWorld()))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void create(PortalCreateEvent event){if(event.getReason()==PortalCreateEvent.CreateReason.END_PLATFORM){if(!endAllowed(server))event.setCancelled(true);}else if(!allowed(server)&&!("kaitain".equals(server)&&salusaWorld(event.getWorld())))event.setCancelled(true);}
}
