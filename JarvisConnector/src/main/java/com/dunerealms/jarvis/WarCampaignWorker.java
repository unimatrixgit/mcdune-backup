package com.dunerealms.jarvis;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.*;
import org.bukkit.potion.PotionEffect;

/** The existing bridge supplies expiring rosters; native teams are a projection. */
final class WarCampaignWorker implements Listener,AutoCloseable {
 private record Original(String entry,String team){}
 private final JavaPlugin plugin;private final SharedGameApi api;private final String server;
 private final Map<UUID,WarCombatPolicy.Member> members=new HashMap<>();
 private final Map<UUID,JsonObject> campaigns=new HashMap<>();
 private final Map<UUID,Original> originals=new HashMap<>();private final Set<String> ownedTeams=new HashSet<>();
 private final Path receipt;private final Scoreboard scoreboard;private final AtomicBoolean busy=new AtomicBoolean();
 private final Path captureReceipt;private final Map<UUID,JsonObject> pendingCaptures=new ConcurrentHashMap<>();private final WarObjectives objectives;private final Set<String> participationSeen=new HashSet<>();
 private final BukkitTask poll,expiry,medalPoll;private final Set<UUID> medalBusy=ConcurrentHashMap.newKeySet();private volatile boolean closed;private String lastFailure="";
 WarCampaignWorker(JavaPlugin plugin,SharedGameApi api,String server)throws Exception{
  this.plugin=plugin;this.api=api;this.server=server;
  if(server.equals("lobby"))throw new IllegalArgumentException("Lobby has no war teams");
  scoreboard=Objects.requireNonNull(Bukkit.getScoreboardManager()).getMainScoreboard();
  receipt=plugin.getDataFolder().toPath().resolve("war-teams.yml");loadAndRestore();
  captureReceipt=plugin.getDataFolder().toPath().resolve("war-captures.yml");var journal=YamlConfiguration.loadConfiguration(captureReceipt.toFile());for(String text:journal.getStringList("pending")){var request=JsonParser.parseString(text).getAsJsonObject();if(!server.equals(request.get("server").getAsString())||!Set.of("capture","participate").contains(request.get("action").getAsString()))throw new IllegalStateException("Invalid native capture journal");pendingCaptures.put(UUID.fromString(request.get("eventId").getAsString()),request);}
  objectives=new WarObjectives(plugin,this,server);
  Bukkit.getPluginManager().registerEvents(this,plugin);
  poll=Bukkit.getScheduler().runTaskTimerAsynchronously(plugin,this::refresh,100,100);
  medalPoll=Bukkit.getScheduler().runTaskTimer(plugin,this::pollMedalRewards,200,1200);
  expiry=Bukkit.getScheduler().runTaskTimer(plugin,()->{long now=System.currentTimeMillis();boolean changed=members.values().removeIf(m->m.leaseUntil()<=now);campaigns.values().removeIf(c->c.get("leaseUntil").getAsLong()<=now);try{if(changed)projectTeams();refreshObjectives();}catch(Exception e){warn(e);}},20,20);
 }
 private void pollMedalRewards(){if(closed)return;for(Player player:Bukkit.getOnlinePlayers()){UUID uuid=player.getUniqueId();if(!medalBusy.add(uuid))continue;Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{try{var input=new JsonObject();input.addProperty("action","medal-read");input.addProperty("server",server);input.addProperty("uuid",uuid.toString());var result=api.wars(input);if(!result.has("medals")){medalBusy.remove(uuid);return;}var medals=result.getAsJsonArray("medals");Bukkit.getScheduler().runTask(plugin,()->{try{var online=Bukkit.getPlayer(uuid);var core=Bukkit.getPluginManager().getPlugin("DuneCore");if(closed||online==null||!online.isOnline()||core==null||!core.isEnabled())return;for(var element:medals){var medal=element.getAsJsonObject();UUID key=UUID.fromString(medal.get("keyId").getAsString());int xp=medal.get("xp").getAsInt();core.getClass().getMethod("applyWarMedal",Player.class,UUID.class,int.class).invoke(core,online,key,xp);Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{try{var ack=new JsonObject();ack.addProperty("action","medal-ack");ack.addProperty("server",server);ack.addProperty("uuid",uuid.toString());ack.addProperty("keyId",key.toString());api.wars(ack);}catch(Exception e){warn(e);}});}}catch(Exception ex){warn(ex);}finally{medalBusy.remove(uuid);}});}catch(Exception ex){medalBusy.remove(uuid);warn(ex);}});}}
 private void loadAndRestore()throws Exception{
  var yml=YamlConfiguration.loadConfiguration(receipt.toFile());ownedTeams.addAll(yml.getStringList("teams"));
  var section=yml.getConfigurationSection("players");if(section!=null)for(String key:section.getKeys(false))originals.put(UUID.fromString(key),new Original(section.getString(key+".entry",""),section.getString(key+".team","")));
  for(UUID id:List.copyOf(originals.keySet()))restore(id);removeEmptyTeams();save();
 }
 private void refresh(){
  if(closed||!busy.compareAndSet(false,true))return;
  try{
   flushCaptures();
   var input=new JsonObject();input.addProperty("action","read");input.addProperty("server",server);
   JsonObject response=api.wars(input);
   Bukkit.getScheduler().runTask(plugin,()->{try{if(!closed)apply(response);}catch(Exception e){warn(e);}});
  }catch(Exception e){warn(e);}finally{busy.set(false);}
 }
 private void warn(Exception e){String failure=e.getClass().getSimpleName();if(!failure.equals(lastFailure)){lastFailure=failure;plugin.getLogger().warning("War roster refresh pending; expiring leases retain ordinary protection ("+failure+")");}}
 private void apply(JsonObject response)throws Exception{
  long now=System.currentTimeMillis();if(Math.abs(response.get("observedAt").getAsLong()-now)>60000)throw new IllegalStateException("Stale war view");
  JsonArray rows=response.getAsJsonArray("campaigns");if(rows==null||rows.size()>500)throw new IllegalStateException("War view too large");
  var next=new HashMap<UUID,WarCombatPolicy.Member>();var desired=new HashMap<UUID,JsonObject>();
  for(JsonElement value:rows){
   var campaign=value.getAsJsonObject();UUID id=UUID.fromString(campaign.get("id").getAsString());long lease=campaign.get("leaseUntil").getAsLong();
   if(lease<=now||lease>now+46000||lease>campaign.get("endsAt").getAsLong())throw new IllegalStateException("Invalid war lease");
   var worlds=new HashSet<UUID>();for(JsonElement p:campaign.getAsJsonArray("provinces"))worlds.add(UUID.fromString(p.getAsJsonObject().getAsJsonObject("homeBlock").get("worldUuid").getAsString()));
   var teams=campaign.getAsJsonArray("teams");if(teams.size()<2||teams.size()>3||worlds.isEmpty())throw new IllegalStateException("Invalid war sides");
   for(JsonElement t:teams){var team=t.getAsJsonObject();String side=team.get("id").getAsString();var roster=team.getAsJsonArray("roster");WarRosterBound.validate(campaign,roster);for(JsonElement p:roster){UUID player=UUID.fromString(p.getAsJsonObject().get("uuid").getAsString());if(next.putIfAbsent(player,new WarCombatPolicy.Member(id,side,lease,worlds))!=null)throw new IllegalStateException("Ambiguous war membership");}}
   if(desired.putIfAbsent(id,campaign.deepCopy())!=null)throw new IllegalStateException("Duplicate campaign");
  }
  members.clear();members.putAll(next);campaigns.clear();campaigns.putAll(desired);projectTeams();refreshObjectives();lastFailure="";
 }
 private String teamName(WarCombatPolicy.Member member){
  var teams=campaigns.get(member.campaign()).getAsJsonArray("teams");for(int i=0;i<teams.size();i++)if(teams.get(i).getAsJsonObject().get("id").getAsString().equals(member.side()))return "jw_"+member.campaign().toString().replace("-","").substring(0,12)+i;
  throw new IllegalStateException("Unknown war side");
 }
 private void projectTeams()throws Exception{
  for(UUID id:List.copyOf(originals.keySet()))if(!members.containsKey(id)||Bukkit.getPlayer(id)==null)restore(id);
  for(Player player:Bukkit.getOnlinePlayers()){
   var member=members.get(player.getUniqueId());if(member==null)continue;String name=teamName(member);Team team=scoreboard.getTeam(name);
   if(team!=null&&!ownedTeams.contains(name))throw new IllegalStateException("War team is unmanaged");
   if(team==null){ownedTeams.add(name);save();team=scoreboard.registerNewTeam(name);team.setAllowFriendlyFire(false);team.setCanSeeFriendlyInvisibles(true);int side=Character.digit(name.charAt(name.length()-1),10);team.setColor(new ChatColor[]{ChatColor.BLUE,ChatColor.RED,ChatColor.GREEN}[side]);}
   Team previous=scoreboard.getEntryTeam(player.getName());
   if(!originals.containsKey(player.getUniqueId())){if(previous!=null&&ownedTeams.contains(previous.getName()))throw new IllegalStateException("Missing original team receipt");originals.put(player.getUniqueId(),new Original(player.getName(),previous==null?"":previous.getName()));save();}
   // Preserve a later team change by another plugin. Never steal it back.
   Original original=originals.get(player.getUniqueId());
   if(previous!=null&&!ownedTeams.contains(previous.getName())&&!previous.getName().equals(original.team()))continue;
   team.addEntry(player.getName());
  }
  removeEmptyTeams();save();
 }
 private void restore(UUID id){
  Original original=originals.remove(id);if(original==null)return;Team current=scoreboard.getEntryTeam(original.entry());
  if(current==null||!ownedTeams.contains(current.getName()))return;
  current.removeEntry(original.entry());if(!original.team().isEmpty()){Team previous=scoreboard.getTeam(original.team());if(previous!=null&&!ownedTeams.contains(previous.getName()))previous.addEntry(original.entry());}
 }
 private void removeEmptyTeams(){for(String name:List.copyOf(ownedTeams)){Team team=scoreboard.getTeam(name);if(team==null||team.getEntries().isEmpty()){if(team!=null)team.unregister();ownedTeams.remove(name);}}}
 private void save()throws Exception{
  var yml=new YamlConfiguration();yml.set("teams",ownedTeams.stream().sorted().toList());for(var e:originals.entrySet()){String key="players."+e.getKey();yml.set(key+".entry",e.getValue().entry());yml.set(key+".team",e.getValue().team());}
  String text=yml.saveToString();if(Files.exists(receipt)&&Files.readString(receipt).equals(text))return;Files.createDirectories(receipt.getParent());Path temp=receipt.resolveSibling("war-teams.yml.tmp");Files.writeString(temp,text);Files.move(temp,receipt,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
 }
 private static UUID attacker(Entity entity){
  if(entity instanceof Player p)return p.getUniqueId();
  if(entity instanceof Projectile p&&p.getShooter() instanceof Player player)return player.getUniqueId();
  if(entity instanceof Tameable pet&&pet.getOwner()!=null)return pet.getOwner().getUniqueId();
  if(entity instanceof TNTPrimed t&&t.getSource() instanceof Player p)return p.getUniqueId();
  return null;
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void damage(EntityDamageByEntityEvent event){
  if(!(event.getEntity() instanceof Player victim))return;UUID source=attacker(event.getDamager());if(source==null)source=attacker(event.getDamageSource().getCausingEntity());if(source==null)return;
  var decision=WarCombatPolicy.decide(members,source,victim.getUniqueId(),victim.getWorld().getUID(),System.currentTimeMillis());
  if(decision!=WarCombatPolicy.Decision.DEFAULT)event.setCancelled(decision==WarCombatPolicy.Decision.DENY);
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void participation(EntityDamageByEntityEvent event){
  if(!(event.getEntity() instanceof Player victim)||event.getFinalDamage()<=0)return;UUID source=attacker(event.getDamager());if(source==null)return;long now=System.currentTimeMillis();var world=victim.getWorld().getUID();if(WarCombatPolicy.decide(members,source,victim.getUniqueId(),world,now)!=WarCombatPolicy.Decision.ALLOW)return;var member=members.get(source);if(member==null)return;String a=member.campaign()+":"+source,b=member.campaign()+":"+victim.getUniqueId();if(participationSeen.contains(a)&&participationSeen.contains(b))return;
  var input=new JsonObject();UUID eventId=UUID.randomUUID();input.addProperty("action","participate");input.addProperty("server",server);input.addProperty("campaignId",member.campaign().toString());input.addProperty("eventId",eventId.toString());input.addProperty("uuid",source.toString());input.addProperty("opponentUuid",victim.getUniqueId().toString());input.addProperty("worldUuid",world.toString());pendingCaptures.put(eventId,input);try{saveCaptures();participationSeen.add(a);participationSeen.add(b);}catch(Exception failure){pendingCaptures.remove(eventId);warn(failure);return;}Bukkit.getScheduler().runTaskAsynchronously(plugin,this::refresh);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void fire(EntityCombustByEntityEvent event){
  if(!(event.getEntity() instanceof Player victim))return;UUID source=attacker(event.getCombuster());if(source==null)return;var decision=WarCombatPolicy.decide(members,source,victim.getUniqueId(),victim.getWorld().getUID(),System.currentTimeMillis());if(decision!=WarCombatPolicy.Decision.DEFAULT)event.setCancelled(decision==WarCombatPolicy.Decision.DENY);
 }
 private static boolean harmful(Collection<PotionEffect> effects){return effects.stream().anyMatch(e->Set.of("instant_damage","poison","wither","slowness","weakness","blindness","nausea","levitation","mining_fatigue","darkness").contains(e.getType().getKey().getKey()));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void splash(PotionSplashEvent event){
  UUID source=attacker(event.getPotion());if(source==null||!harmful(event.getPotion().getEffects()))return;
  for(LivingEntity entity:event.getAffectedEntities())if(entity instanceof Player p&&WarCombatPolicy.decide(members,source,p.getUniqueId(),p.getWorld().getUID(),System.currentTimeMillis())==WarCombatPolicy.Decision.DENY)event.setIntensity(p,0);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void cloud(AreaEffectCloudApplyEvent event){
  if(!(event.getEntity().getSource() instanceof Player source))return;var effects=new ArrayList<>(event.getEntity().getCustomEffects());var base=event.getEntity().getBasePotionType();if(base!=null)effects.addAll(base.getPotionEffects());if(!harmful(effects))return;
  event.getAffectedEntities().removeIf(e->e instanceof Player p&&WarCombatPolicy.decide(members,source.getUniqueId(),p.getUniqueId(),p.getWorld().getUID(),System.currentTimeMillis())==WarCombatPolicy.Decision.DENY);
 }
 @EventHandler public void joined(PlayerJoinEvent event){try{projectTeams();}catch(Exception e){warn(e);}}
 @EventHandler public void left(PlayerQuitEvent event){restore(event.getPlayer().getUniqueId());try{save();}catch(Exception e){warn(e);}}
 JsonObject report(UUID player){
  var result=new JsonObject();result.addProperty("ok",true);var rows=new JsonArray();var member=members.get(player);if(member!=null&&member.leaseUntil()>System.currentTimeMillis()){var campaign=campaigns.get(member.campaign());if(campaign!=null)rows.add(campaign.getAsJsonObject("report").deepCopy());}result.add("campaigns",rows);return result;
 }
 void captureTarget(Player player){if(!closed)objectives.captureTarget(player);}
 void refreshObjectives(){if(!closed)objectives.sync(campaigns.values());}
 JsonObject objective(Player player,UUID campaignId,UUID provinceId){
  var campaign=campaigns.get(campaignId);if(campaign==null||campaign.get("leaseUntil").getAsLong()<=System.currentTimeMillis())return null;
  for(var value:campaign.getAsJsonArray("provinces")){var p=value.getAsJsonObject();if(!provinceId.toString().equals(p.get("id").getAsString())||!server.equals(p.get("server").getAsString()))continue;
   var member=members.get(player.getUniqueId());boolean enrolled=member!=null&&member.campaign().equals(campaignId)&&member.leaseUntil()>System.currentTimeMillis();
   if(enrolled&&member.side().equals(p.get("ownerSideId").getAsString())){player.sendMessage("Your side's Home Block deed is secured.");return null;}
   var target=new JsonObject();target.addProperty("name",p.get("name").getAsString());target.addProperty("canCapture",enrolled);target.addProperty("owner","Opposing side");
   for(var team:campaign.getAsJsonObject("report").getAsJsonArray("teams"))if(team.getAsJsonObject().get("id").getAsString().equals(p.get("ownerSideId").getAsString()))target.addProperty("owner",team.getAsJsonObject().get("name").getAsString());return target;
  }return null;
 }
 void capture(Player player,UUID campaignId,UUID provinceId){
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Capture must begin on the server thread");
  if(pendingCaptures.values().stream().anyMatch(r->"capture".equals(r.get("action").getAsString())&&player.getUniqueId().toString().equals(r.get("uuid").getAsString()))){player.sendMessage("Your previous capture receipt is still being verified.");return;}
  var target=objective(player,campaignId,provinceId);if(target==null||!target.get("canCapture").getAsBoolean()){player.sendMessage("An opposing declared war roster is required.");return;}
  var campaign=campaigns.get(campaignId);for(var value:campaign.getAsJsonArray("provinces")){var p=value.getAsJsonObject();if(!provinceId.toString().equals(p.get("id").getAsString()))continue;var home=p.getAsJsonObject("homeBlock");var position=home.getAsJsonObject("position");Location here=player.getLocation();
   if(!here.getWorld().getUID().toString().equals(home.get("worldUuid").getAsString())||here.distance(new Location(here.getWorld(),position.get("x").getAsDouble(),position.get("y").getAsDouble(),position.get("z").getAsDouble()))>6){player.sendMessage("Return to this registered Home Block deed.");return;}
   var input=new JsonObject();UUID event=UUID.randomUUID();input.addProperty("action","capture");input.addProperty("server",server);input.addProperty("campaignId",campaignId.toString());input.addProperty("eventId",event.toString());input.addProperty("uuid",player.getUniqueId().toString());input.addProperty("provinceId",provinceId.toString());input.addProperty("claimRevision",p.get("claimRevision").getAsInt());input.addProperty("expectedRevision",campaign.getAsJsonObject("report").get("revision").getAsInt());input.addProperty("worldUuid",here.getWorld().getUID().toString());var location=new JsonObject();location.addProperty("x",here.getX());location.addProperty("y",here.getY());location.addProperty("z",here.getZ());input.add("position",location);
   pendingCaptures.put(event,input);try{saveCaptures();}catch(Exception failure){pendingCaptures.remove(event);player.sendMessage("The native receipt could not be saved. Nothing was captured.");warn(failure);return;}
   player.closeInventory();player.sendMessage("JARVIS is verifying this Home Block capture.");Bukkit.getScheduler().runTaskAsynchronously(plugin,this::refresh);return;
  }
 }
 private void flushCaptures()throws Exception{
  for(var entry:List.copyOf(pendingCaptures.entrySet()).stream().limit(32).toList()){
   if(closed)return;JsonObject result=api.wars(entry.getValue());boolean rejected=result.has("rejectedStatus");
   Bukkit.getScheduler().runTask(plugin,()->{if(closed)return;pendingCaptures.remove(entry.getKey(),entry.getValue());try{saveCaptures();}catch(Exception failure){warn(failure);}Player player=Bukkit.getPlayer(UUID.fromString(entry.getValue().get("uuid").getAsString()));if(player!=null&&"capture".equals(entry.getValue().get("action").getAsString()))player.sendMessage(rejected?result.get("message").getAsString():"Home Block capture verified. Your campaign map will refresh.");});
  }
 }
 private void saveCaptures()throws Exception{var yml=new YamlConfiguration();yml.set("pending",pendingCaptures.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(e->e.getValue().toString()).toList());String text=yml.saveToString();Files.createDirectories(captureReceipt.getParent());Path temp=captureReceipt.resolveSibling("war-captures.yml.tmp");Files.writeString(temp,text);Files.move(temp,captureReceipt,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
 @Override public void close(){closed=true;poll.cancel();expiry.cancel();medalPoll.cancel();objectives.close();members.clear();campaigns.clear();for(UUID id:List.copyOf(originals.keySet()))restore(id);removeEmptyTeams();try{save();saveCaptures();}catch(Exception e){warn(e);}HandlerList.unregisterAll(this);}
}
