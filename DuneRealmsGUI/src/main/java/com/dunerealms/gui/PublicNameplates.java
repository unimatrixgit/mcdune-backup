package com.dunerealms.gui;
import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.*;

/** Public identity from central keys; existing holograms render it without assigning gameplay permissions. */
final class PublicNameplates implements Listener,AutoCloseable {
 private record Identity(String faction,String race,NameplateStyle.Identity labels){}
 private static final class Label {
  final String name;final Object hologram;Location at;List<String> lines;final Map<UUID,Boolean> hidden=new HashMap<>();
  Label(String name,Object hologram,Location at,List<String> lines){this.name=name;this.hologram=hologram;this.at=at;this.lines=lines;}
 }
 private final JavaPlugin plugin;private HologramBridge renderer;private BukkitTask ticker;private int scan;
 private final Map<UUID,Identity> identities=new HashMap<>();private final Map<UUID,Label> labels=new HashMap<>();private final Set<UUID> nearbyMobs=new HashSet<>();
 private record TeamState(Team.OptionStatus before,String createdEntry){}
 // Bukkit can return a new Team wrapper for the same native team on each read.
 private final Map<Scoreboard,Map<String,TeamState>> visibility=new IdentityHashMap<>();
 PublicNameplates(JavaPlugin plugin){this.plugin=plugin;var dependency=Bukkit.getPluginManager().getPlugin("DecentHolograms");if(dependency==null||!dependency.isEnabled()){plugin.getLogger().warning("Public nameplates need the installed DecentHolograms renderer.");return;}
  try{renderer=new HologramBridge(dependency);Bukkit.getPluginManager().registerEvents(this,plugin);ticker=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1,4);plugin.getLogger().info("JARVIS public nameplates connected to DecentHolograms; native team membership and PvP rules retained.");}catch(ReflectiveOperationException failure){plugin.getLogger().warning("Public nameplate renderer is unavailable: "+failure.getClass().getSimpleName());}
 }
 private static List<String> names(JsonObject row,String key){if(row==null||!row.has(key)||!row.get(key).isJsonArray())return List.of();var result=new ArrayList<String>();for(var entry:row.getAsJsonArray(key)){if(result.size()>=5)break;if(entry.isJsonPrimitive()&&entry.getAsJsonPrimitive().isString())result.add(entry.getAsString());else if(entry.isJsonObject()){var value=entry.getAsJsonObject();String field=key.equals("clans")&&value.has("tag")&&!value.get("tag").getAsString().isBlank()?"tag":"name";if(value.has(field)&&value.get(field).isJsonPrimitive())result.add(value.get(field).getAsString());}}return List.copyOf(result);}
 private static boolean yes(JsonObject row,String key){return row!=null&&row.has(key)&&row.get(key).isJsonPrimitive()&&row.get(key).getAsJsonPrimitive().isBoolean()&&row.get(key).getAsBoolean();}
 void update(Player p,JsonObject data,String faction,String race){
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Identity update requires the game thread");JsonObject identity=null;if(data!=null&&data.has("briefing")&&data.get("briefing").isJsonObject()){var briefing=data.getAsJsonObject("briefing");if(briefing.has("identity")&&briefing.get("identity").isJsonObject())identity=briefing.getAsJsonObject("identity");}
  identities.put(p.getUniqueId(),new Identity(faction,race,identity==null?null:new NameplateStyle.Identity(yes(identity,"staff"),yes(identity,"vip"),names(identity,"positions"),names(identity,"clans"),names(identity,"companies"),names(identity,"pols"))));
 }
 private static boolean concealed(LivingEntity entity){return entity.isInvisible()||entity.getMetadata("vanished").stream().anyMatch(v->v.asBoolean())||entity instanceof Player p&&p.isSneaking();}
 private static double maximum(LivingEntity e){var attribute=e.getAttribute(Attribute.MAX_HEALTH);return attribute==null?20:attribute.getValue();}
 private void tick(){if(renderer==null)return;try{
  var desired=new HashSet<UUID>();var players=List.copyOf(Bukkit.getOnlinePlayers());
  if(scan++%5==0){nearbyMobs.clear();for(var p:players)for(var entity:p.getNearbyEntities(24,16,24))if(entity instanceof Mob mob&&!mob.isInvulnerable())nearbyMobs.add(mob.getUniqueId());}
  for(var p:players){if(p.isDead()||concealed(p))continue;var identity=identities.get(p.getUniqueId());var text=NameplateStyle.lines(p.getName(),identity==null?null:identity.faction(),identity==null?null:identity.race(),identity==null?null:identity.labels(),p.getHealth(),maximum(p));render(p,text,players);desired.add(p.getUniqueId());hideVanilla(p,players);}
  for(var id:nearbyMobs){var entity=Bukkit.getEntity(id);if(entity instanceof Mob mob&&mob.isValid()&&!mob.isDead()&&!mob.isInvulnerable()&&!concealed(mob)){render(mob,List.of(NameplateStyle.hearts(mob.getHealth(),maximum(mob))),players);desired.add(id);}}
  for(var id:new HashSet<>(labels.keySet()))if(!desired.contains(id))remove(id);
  pruneTeams(players);
 }catch(ReflectiveOperationException|RuntimeException failure){plugin.getLogger().warning("Public nameplates stopped after a renderer error: "+failure.getClass().getSimpleName());close();}}
 private void render(LivingEntity entity,List<String> text,List<? extends Player> viewers)throws ReflectiveOperationException{
  var at=entity.getLocation().add(0,entity.getHeight()+0.25+0.3*(text.size()-1),0);UUID id=entity.getUniqueId();var label=labels.get(id);
  if(label==null){String name="dr_public_"+id.toString().replace("-","");label=new Label(name,renderer.create(name,at,text),at.clone(),text);labels.put(id,label);}else{
   if(!text.equals(label.lines)){renderer.lines(label.hologram,text);label.lines=text;}
   if(label.at.getWorld()!=at.getWorld()||label.at.distanceSquared(at)>0.0025){renderer.move(label.hologram,at);label.at=at.clone();}
  }
  if(entity instanceof Player target){for(var viewer:viewers){boolean hidden=viewer.getUniqueId().equals(id)||!viewer.canSee(target);if(!Objects.equals(label.hidden.get(viewer.getUniqueId()),hidden)){renderer.hidden(label.hologram,viewer,hidden);label.hidden.put(viewer.getUniqueId(),hidden);}}}
 }
 // Only change visibility on existing teams. Never split a native faction team,
 // which would change friendly-fire, collision or alliance behaviour.
 private void hideVanilla(Player target,List<? extends Player> viewers){var boards=Collections.newSetFromMap(new IdentityHashMap<Scoreboard,Boolean>());for(var viewer:viewers)boards.add(viewer.getScoreboard());for(var board:boards){var team=board.getEntryTeam(target.getName());String createdEntry=null;if(team==null){String name="drnp_"+target.getUniqueId().toString().replace("-","").substring(0,10);if(board.getTeam(name)!=null)continue;team=board.registerNewTeam(name);team.addEntry(target.getName());createdEntry=target.getName();}var states=visibility.computeIfAbsent(board,k->new HashMap<>());states.putIfAbsent(team.getName(),new TeamState(team.getOption(Team.Option.NAME_TAG_VISIBILITY),createdEntry));team.setOption(Team.Option.NAME_TAG_VISIBILITY,Team.OptionStatus.NEVER);}}
 private void pruneTeams(List<? extends Player> players){var boards=Collections.newSetFromMap(new IdentityHashMap<Scoreboard,Boolean>());for(var p:players)boards.add(p.getScoreboard());for(var board:new ArrayList<>(visibility.keySet())){if(!boards.contains(board)){restore(board);continue;}var states=visibility.get(board);for(var name:new HashSet<>(states.keySet())){var team=board.getTeam(name);if(team==null)states.remove(name);else if(states.get(name).createdEntry()!=null&&team.getEntries().isEmpty()){team.unregister();states.remove(name);}}}}
 private void restore(Scoreboard board){var states=visibility.remove(board);if(states==null)return;for(var entry:states.entrySet())try{var team=board.getTeam(entry.getKey());if(team==null)continue;var state=entry.getValue();if(state.createdEntry()!=null&&team.getEntries().size()<=1){team.removeEntry(state.createdEntry());if(team.getEntries().isEmpty()){team.unregister();continue;}}if(team.getOption(Team.Option.NAME_TAG_VISIBILITY)==Team.OptionStatus.NEVER)team.setOption(Team.Option.NAME_TAG_VISIBILITY,state.before());}catch(IllegalStateException ignored){}}
 private void remove(UUID id)throws ReflectiveOperationException{var label=labels.remove(id);if(label!=null)renderer.remove(label.name);}
 @EventHandler public void quit(PlayerQuitEvent e){UUID id=e.getPlayer().getUniqueId();identities.remove(id);try{remove(id);}catch(ReflectiveOperationException ignored){}for(var label:labels.values())label.hidden.remove(id);}
 public void close(){if(ticker!=null)ticker.cancel();for(var id:new HashSet<>(labels.keySet()))try{remove(id);}catch(ReflectiveOperationException ignored){}for(var board:new ArrayList<>(visibility.keySet()))restore(board);identities.clear();nearbyMobs.clear();renderer=null;}
}
