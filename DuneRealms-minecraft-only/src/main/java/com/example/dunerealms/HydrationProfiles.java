package com.example.dunerealms;

import java.lang.reflect.Field;
import java.sql.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionType;

/** Hydration belongs to the existing lock-owned network profile, never local player data. */
public final class HydrationProfiles implements Listener {
 private static final Map<UUID,Double> values=new HashMap<>();
 private static final Set<String> PLANETS=Set.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv");
 private final JavaPlugin plugin;
 private final SharedDatabase database;
 private final Map<UUID,BossBar> bars=new HashMap<>();
 private final HydrationHud hud=new HydrationHud();
 private static HydrationProfiles active;
 private HydrationProfiles(JavaPlugin plugin,SharedDatabase database){this.plugin=plugin;this.database=database;}

 public static void initialize(SharedDatabase database)throws SQLException{
  try(Connection c=database.connect()){
   boolean exists;
   try(PreparedStatement p=c.prepareStatement("SELECT * FROM dune_players WHERE 1=0");ResultSet r=p.executeQuery()){
    exists=false;ResultSetMetaData m=r.getMetaData();for(int i=1;i<=m.getColumnCount();i++)if(m.getColumnName(i).equalsIgnoreCase("hydration"))exists=true;
   }
   if(!exists)try(Statement s=c.createStatement()){s.executeUpdate("ALTER TABLE dune_players ADD COLUMN hydration DOUBLE PRECISION NOT NULL DEFAULT 100");}
   catch(SQLException e){if(!"42S21".equals(e.getSQLState())&&!"42701".equals(e.getSQLState()))throw e;}
   try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT hydration FROM dune_players WHERE 1=0")){r.getMetaData();}
  }
 }
 public static void load(Player player,ResultSet row)throws SQLException{
  double amount=row.getDouble("hydration");
  if(row.wasNull()||!Double.isFinite(amount)||amount<0||amount>100)throw new SQLException("Invalid shared hydration profile");
  values.put(player.getUniqueId(),amount);
 }
 /** Called within the original single atomic profile UPDATE on its owning connection. */
 public static void bind(PreparedStatement query,Player player)throws SQLException{
  Double value=values.get(player.getUniqueId());
  if(value==null||!Double.isFinite(value)||value<0||value>100)throw new SQLException("Hydration profile was not loaded");
  query.setDouble(9,value);
  if(query.getConnection().getMetaData().getDatabaseProductName().equalsIgnoreCase("PostgreSQL"))query.setObject(10,player.getUniqueId());
  else query.setString(10,player.getUniqueId().toString());
 }
 public static void forget(Player player){values.remove(player.getUniqueId());if(active!=null){active.hud.forget(player);active.hide(player.getUniqueId());}}
 public static void start(JavaPlugin plugin){
  try{
   Object db=plugin.getClass().getMethod("sharedDatabase").invoke(plugin);
   if(!(db instanceof SharedDatabase shared))return;
   if(active!=null)throw new IllegalStateException("Hydration already started");
   active=new HydrationProfiles(plugin,shared);
   Bukkit.getPluginManager().registerEvents(active,plugin);
   Bukkit.getScheduler().runTaskTimer(plugin,active::tick,20L,20L);
   plugin.getLogger().info("Shared thirst active; Arrakis 2/min, other planets 1/min; Lobby and Builder exempt");
  }catch(ReflectiveOperationException e){throw new IllegalStateException("Shared hydration API unavailable",e);}
 }
 public static void close(){if(active!=null){for(Player player:Bukkit.getOnlinePlayers())active.hud.hide(player);active.hud.close();active.bars.values().forEach(BossBar::removeAll);active.bars.clear();active=null;}values.clear();}
 static String realm(String name){if("salusa_secundus".equals(name))return name;for(String p:PLANETS)if(name.equals(p)||name.equals(p+"_nether")||name.equals(p+"_the_end"))return p;return "";}
 static double decay(String realm){return realm.equals("arrakis")?2.0/60:1.0/60;}
 private boolean eligible(Player player){
  if(!player.isOnline()||player.isDead()||!Set.of(GameMode.SURVIVAL,GameMode.ADVENTURE).contains(player.getGameMode())||realm(player.getWorld().getName()).isEmpty()||!database.isLoaded(player.getUniqueId())||!values.containsKey(player.getUniqueId()))return false;
  try{
   Field field=SharedDatabase.class.getDeclaredField("builderLeases");field.setAccessible(true);
   return field.get(database) instanceof Map<?,?> leases&&!leases.containsKey(player.getUniqueId());
  }catch(NoSuchFieldException e){return true;}catch(ReflectiveOperationException e){return false;}
 }
 private void hide(UUID id){BossBar old=bars.remove(id);if(old!=null)old.removeAll();}
 private void tick(){
  for(Player player:Bukkit.getOnlinePlayers()){
   UUID id=player.getUniqueId();if(!eligible(player)){hud.hide(player);hide(id);continue;}
   double value=Math.max(0,values.get(id)-decay(realm(player.getWorld().getName())));values.put(id,value);
   if(hud.show(player,value)){hide(id);continue;}
   BossBar bar=bars.computeIfAbsent(id,key->{BossBar b=Bukkit.createBossBar("Thirst",BarColor.BLUE,BarStyle.SEGMENTED_10);b.addPlayer(player);return b;});
   bar.setProgress(value/100);bar.setTitle("Hydration "+(int)Math.ceil(value)+" / 100");bar.setColor(value<20?BarColor.RED:BarColor.BLUE);
  }
 }
 private int restoration(ItemStack item){
  var jarvis=Bukkit.getPluginManager().getPlugin("JarvisTranslator");
  if(jarvis!=null&&jarvis.isEnabled())try{return Math.max(0,Math.min(100,(Integer)jarvis.getClass().getMethod("hydrationRestoration",ItemStack.class).invoke(jarvis,item)));}
  catch(ReflectiveOperationException e){plugin.getLogger().warning("Drink hydration API unavailable");return 0;}
  return 0;
 }
 static boolean plainWater(ItemStack item){
  if(item==null||item.getType()!=Material.POTION||!(item.getItemMeta() instanceof PotionMeta meta)||meta.getBasePotionType()!=PotionType.WATER||meta.hasCustomEffects())return false;
  return !meta.getPersistentDataContainer().has(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING)
    &&!meta.getPersistentDataContainer().has(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING);
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void consume(PlayerItemConsumeEvent event){
  Player player=event.getPlayer();if(!eligible(player))return;
  ItemStack item=event.getItem();int amount=plainWater(item)?35:restoration(item);
  if(amount<=0)return;
  Bukkit.getScheduler().runTask(plugin,()->{if(!event.isCancelled()&&eligible(player))values.computeIfPresent(player.getUniqueId(),(id,v)->Math.min(100,v+amount));});
 }
 @EventHandler public void quit(PlayerQuitEvent event){hud.forget(event.getPlayer());hide(event.getPlayer().getUniqueId());}
}
