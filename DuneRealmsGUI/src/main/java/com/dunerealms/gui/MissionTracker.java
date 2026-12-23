package com.dunerealms.gui;

import com.google.gson.JsonObject;
import java.io.File;
import java.io.IOException;
import java.util.*;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Tracks one mission per journal, shows it as a boss bar, and announces completions. Reads only; the server pays. */
final class MissionTracker implements Listener {
 private static final List<String> KINDS=List.of("personal","pol");
 private final JavaPlugin plugin;private final HouseBridge bridge;private final File file;private final YamlConfiguration data;
 private final Map<String,BossBar> bars=new HashMap<>();private final Map<String,Map<String,String>> last=new HashMap<>();

 MissionTracker(JavaPlugin plugin,HouseBridge bridge){
  this.plugin=plugin;this.bridge=bridge;file=new File(plugin.getDataFolder(),"tracked-missions.yml");data=YamlConfiguration.loadConfiguration(file);
  Bukkit.getPluginManager().registerEvents(this,plugin);
  Bukkit.getScheduler().runTaskTimer(plugin,this::poll,1200L,1200L);
 }
 String tracked(UUID player,String kind){return data.getString(player+"."+kind,null);}
 void track(UUID player,String kind,String missionId){data.set(player+"."+kind,missionId);save();}
 private void save(){try{file.getParentFile().mkdirs();data.save(file);}catch(IOException failure){plugin.getLogger().warning("Cannot save tracked missions: "+failure.getMessage());}}

 /** Main thread. Announces missions that just became ready or done, advances a finished tracked mission, refreshes the bar. */
 void observe(Player p,String kind,List<JournalModel.Arc> arcs){
  UUID id=p.getUniqueId();String key=id+":"+kind;
  for(var mission:JournalModel.completions(last.get(key),arcs))announce(p,mission);
  last.put(key,JournalModel.statuses(arcs));
  String tracked=tracked(id,kind);
  if(tracked!=null){
   var mission=JournalModel.find(arcs,tracked);
   if(mission==null)track(id,kind,null);
   else if(mission.finished()){String next=JournalModel.nextInArc(arcs,tracked);track(id,kind,next);}
  }
  refreshBar(p,kind,arcs);
 }
 private void announce(Player p,JournalModel.Mission mission){
  boolean paid=mission.finished();
  p.showTitle(Title.title(Component.text(paid?"MISSION COMPLETE":"OBJECTIVE COMPLETE",NamedTextColor.GOLD),Component.text(mission.title(),NamedTextColor.YELLOW)));
  p.sendMessage(Component.text((paid?"Mission complete: ":"Objective complete: ")+mission.title()+(paid?"":" — open your journal to claim."),NamedTextColor.GOLD));
  p.playSound(p.getLocation(),Sound.UI_TOAST_CHALLENGE_COMPLETE,1f,1f);
 }
 private void refreshBar(Player p,String kind,List<JournalModel.Arc> arcs){
  String key=p.getUniqueId()+":"+kind;var current=JournalModel.current(arcs,tracked(p.getUniqueId(),kind));
  var bar=bars.get(key);
  if(tracked(p.getUniqueId(),kind)==null||current==null){if(bar!=null){p.hideBossBar(bar);bars.remove(key);}return;}
  Component name=Component.text((kind.equals("pol")?"Reputation: ":"Mission: ")+current.title()+" — "+JournalModel.progressText(current)+(current.status().equals(JournalModel.READY)?" · ready to claim":""));
  float progress=Math.max(0f,Math.min(1f,current.percent()/100f));
  if(bar==null){bar=BossBar.bossBar(name,progress,kind.equals("pol")?BossBar.Color.PURPLE:BossBar.Color.YELLOW,BossBar.Overlay.PROGRESS);bars.put(key,bar);p.showBossBar(bar);}
  else{bar.name(name);bar.progress(progress);}
 }
 private void poll(){for(Player p:Bukkit.getOnlinePlayers())for(String kind:KINDS)if(tracked(p.getUniqueId(),kind)!=null)fetch(p.getUniqueId(),kind);}
 private void fetch(UUID id,String kind){
  var input=new JsonObject();input.addProperty("action","read");input.addProperty("kind",kind);
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
   JsonObject result=null;try{result=bridge.quests(id,input);}catch(Exception ignored){}
   var data=result;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{
    Player now=Bukkit.getPlayer(id);
    if(now==null||data==null||!data.has("state")||data.get("state").isJsonNull()||!"active".equals(data.get("state").getAsString()))return;
    observe(now,kind,JournalModel.arcs(data));
   });
  });
 }
 @EventHandler public void join(PlayerJoinEvent e){
  UUID id=e.getPlayer().getUniqueId();
  Bukkit.getScheduler().runTaskLater(plugin,()->{for(String kind:KINDS)if(tracked(id,kind)!=null)fetch(id,kind);},200L);
 }
 @EventHandler public void quit(PlayerQuitEvent e){
  UUID id=e.getPlayer().getUniqueId();
  for(String kind:KINDS){String key=id+":"+kind;bars.remove(key);last.remove(key);}
 }
 void close(){
  for(Player p:Bukkit.getOnlinePlayers())for(String kind:KINDS){var bar=bars.get(p.getUniqueId()+":"+kind);if(bar!=null)p.hideBossBar(bar);}
  bars.clear();last.clear();
 }
}
