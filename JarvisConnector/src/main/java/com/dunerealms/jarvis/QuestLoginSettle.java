package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** On login, asks JARVIS to pay every quest whose verified objective is already met, including ones finished offline. */
final class QuestLoginSettle implements Listener {
 private static final long COOLDOWN_MILLIS=5*60*1000L;
 private final JavaPlugin plugin;private final SharedGameApi api;private final Map<UUID,Long> last=new HashMap<>();
 QuestLoginSettle(JavaPlugin plugin,SharedGameApi api){this.plugin=plugin;this.api=api;Bukkit.getPluginManager().registerEvents(this,plugin);}
 @EventHandler public void join(PlayerJoinEvent e){Player p=e.getPlayer();Bukkit.getScheduler().runTaskLater(plugin,()->settle(p),100L);}
 @EventHandler public void quit(PlayerQuitEvent e){last.remove(e.getPlayer().getUniqueId());}
 private void settle(Player p){
  if(!p.isOnline())return;UUID id=p.getUniqueId();long now=System.currentTimeMillis();Long previous=last.get(id);
  if(previous!=null&&now-previous<COOLDOWN_MILLIS)return;last.put(id,now);
  var request=new JsonObject();request.addProperty("action","login_settle");request.addProperty("uuid",id.toString());
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
   JsonObject result=null;try{result=api.quests(request);}catch(Exception ignored){}
   var response=result;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{
    if(!p.isOnline())return;var lines=QuestSettleText.lines(response);if(lines.isEmpty())return;
    for(String line:lines)p.sendMessage(line);
    if(response!=null&&response.has("settled")&&response.get("settled").isJsonArray()&&!response.getAsJsonArray("settled").isEmpty())p.playSound(p.getLocation(),Sound.UI_TOAST_CHALLENGE_COMPLETE,1f,1f);
   });
  });
 }
}
