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
 private static final Map<UUID,Double> reserves=new HashMap<>();
 private static final Set<String> PLANETS=Set.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv");
 private final JavaPlugin plugin;
 private final SharedDatabase database;
 private final Map<UUID,BossBar> bars=new HashMap<>();
 private final HydrationHud hud=new HydrationHud();
 private static HydrationProfiles active;
 private HydrationProfiles(JavaPlugin plugin,SharedDatabase database){this.plugin=plugin;this.database=database;}

 public static void initialize(SharedDatabase database)throws SQLException{
  try(Connection c=database.connect()){
   Set<String> columns=new HashSet<>();
   try(PreparedStatement p=c.prepareStatement("SELECT * FROM dune_players WHERE 1=0");ResultSet r=p.executeQuery()){
    ResultSetMetaData m=r.getMetaData();for(int i=1;i<=m.getColumnCount();i++)columns.add(m.getColumnName(i).toLowerCase(Locale.ROOT));
   }
   if(!columns.contains("rest_ticks"))
    try(Statement s=c.createStatement()){s.executeUpdate("ALTER TABLE dune_players ADD COLUMN rest_ticks INTEGER NULL");}
    catch(SQLException e){if(!"42S21".equals(e.getSQLState())&&!"42701".equals(e.getSQLState()))throw e;}
   for(var field:Map.of("hydration",100,"hydration_reserve",0).entrySet())if(!columns.contains(field.getKey()))
    try(Statement s=c.createStatement()){s.executeUpdate("ALTER TABLE dune_players ADD COLUMN "+field.getKey()+" DOUBLE PRECISION NOT NULL DEFAULT "+field.getValue());}
    catch(SQLException e){if(!"42S21".equals(e.getSQLState())&&!"42701".equals(e.getSQLState()))throw e;}
   try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT hydration,hydration_reserve,rest_ticks FROM dune_players WHERE 1=0")){r.getMetaData();}
  }
 }
 public static void load(Player player,ResultSet row)throws SQLException{
  double amount=row.getDouble("hydration");boolean missing=row.wasNull();double reserve=row.getDouble("hydration_reserve");
  if(missing||row.wasNull()||!valid(amount)||!valid(reserve))throw new SQLException("Invalid shared hydration profile");
  // A new profile inherits the first backend's vanilla clock. Zero is a real reset.
  Integer ticks=row.getObject("rest_ticks",Integer.class);
  if(ticks!=null && ticks>=0)player.setStatistic(Statistic.TIME_SINCE_REST,ticks);
  values.put(player.getUniqueId(),amount);reserves.put(player.getUniqueId(),reserve);
 }
 /** Called within the original single atomic profile UPDATE on its owning connection. */
 public static void bind(PreparedStatement query,Player player)throws SQLException{
  Double value=values.get(player.getUniqueId()),reserve=reserves.get(player.getUniqueId());
  if(value==null||reserve==null||!valid(value)||!valid(reserve))throw new SQLException("Hydration profile was not loaded");
  query.setDouble(9,value);
  query.setDouble(10,reserve);
  query.setInt(11,Math.max(0,player.getStatistic(Statistic.TIME_SINCE_REST)));
  if(query.getConnection().getMetaData().getDatabaseProductName().equalsIgnoreCase("PostgreSQL"))query.setObject(12,player.getUniqueId());
  else query.setString(12,player.getUniqueId().toString());
 }
 public static void forget(Player player){values.remove(player.getUniqueId());reserves.remove(player.getUniqueId());if(active!=null){active.hud.forget(player);active.hide(player.getUniqueId());}}
 public static void start(JavaPlugin plugin){
  try{
   Object db=plugin.getClass().getMethod("sharedDatabase").invoke(plugin);
   if(!(db instanceof SharedDatabase shared))return;
   if(active!=null)throw new IllegalStateException("Hydration already started");
   active=new HydrationProfiles(plugin,shared);
   Bukkit.getPluginManager().registerEvents(active,plugin);
   Bukkit.getScheduler().runTaskTimer(plugin,active::tick,20L,20L);
   plugin.getLogger().info("Shared thirst active; Arrakis 2/min, other planets 1/min; Lobby and Builder exempt; custom-drink reserve 0..100");
  }catch(ReflectiveOperationException e){throw new IllegalStateException("Shared hydration API unavailable",e);}
 }
 public static void close(){if(active!=null){for(Player player:Bukkit.getOnlinePlayers())active.hud.hide(player);active.hud.close();active.bars.values().forEach(BossBar::removeAll);active.bars.clear();active=null;}values.clear();reserves.clear();}
 private static boolean valid(double value){return Double.isFinite(value)&&value>=0&&value<=100;}
 static double[] refill(double value,double reserve,int amount,boolean custom){
  if(!valid(value)||!valid(reserve)||amount<0||amount>100)throw new IllegalArgumentException("Invalid hydration balance");
  double overflow=Math.max(0,value+amount-100);
  return new double[]{Math.min(100,value+amount),Math.min(100,reserve+(custom?overflow:0))};
 }
 static double[] drain(double value,double reserve,double amount){
  if(!valid(value)||!valid(reserve)||!Double.isFinite(amount)||amount<0||amount>100)throw new IllegalArgumentException("Invalid hydration balance");
  double used=Math.min(reserve,amount);
  return new double[]{Math.max(0,value-(amount-used)),Math.max(0,reserve-used)};
 }
 static String realm(String name){if("salusa_secundus".equals(name))return name;for(String p:PLANETS)if(name.equals(p)||name.equals(p+"_nether")||name.equals(p+"_the_end"))return p;return "";}
 static double decay(String realm){return (realm.equals("arrakis")?1.5:0.75)/60;}
 private boolean eligible(Player player){
  if(!player.isOnline()||player.isDead()||!Set.of(GameMode.SURVIVAL,GameMode.ADVENTURE).contains(player.getGameMode())||realm(player.getWorld().getName()).isEmpty()||!database.isLoaded(player.getUniqueId())||!values.containsKey(player.getUniqueId())||!reserves.containsKey(player.getUniqueId()))return false;
  try{
   Field field=SharedDatabase.class.getDeclaredField("builderLeases");field.setAccessible(true);
   return field.get(database) instanceof Map<?,?> leases&&!leases.containsKey(player.getUniqueId());
  }catch(NoSuchFieldException e){return true;}catch(ReflectiveOperationException e){return false;}
 }
 private void hide(UUID id){BossBar old=bars.remove(id);if(old!=null)old.removeAll();}
 static void applyThirstDamage(Player player,double water,double reserve){
  if(water==0 && reserve==0)player.damage(1.0);
 }
 static double[] waterTick(Player player,double value,double reserve,double loss){
  // Submerged players may be stationary or out of air. Never modify their oxygen.
  if(player.isUnderWater() || (player.isSwimming() && player.isInWater()))
   return refill(value,reserve,1,false);
  return drain(value,reserve,loss);
 }
 private void tick(){
  for(Player player:Bukkit.getOnlinePlayers()){
   UUID id=player.getUniqueId();if(!eligible(player)){hud.hide(player);hide(id);continue;}
   double[] balance=waterTick(player,values.get(id),reserves.get(id),decay(realm(player.getWorld().getName())));double value=balance[0];values.put(id,value);reserves.put(id,balance[1]);
   applyThirstDamage(player,value,balance[1]);
   if(player.isDead()||!player.isOnline()){hide(id);continue;}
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
 static int rawFoodRestoration(ItemStack item){
  if(item==null)return 0;
  if(item.hasItemMeta()){
   var tags=item.getItemMeta().getPersistentDataContainer();
   if(tags.has(new NamespacedKey("executableitems","ei-id"))
      ||tags.has(new NamespacedKey("dunerealms","item"))||tags.has(new NamespacedKey("dunerealms","regional_food"))
      ||tags.has(new NamespacedKey("dunerealms","preview_only")))return 0;
  }
  return switch(item.getType()){
   case POTATO,SWEET_BERRIES,GLOW_BERRIES->2;
   case CARROT,BEETROOT,APPLE->3;
   case MELON_SLICE->12;
   default->0;
  };
 }
 private static boolean customDrink(ItemStack item){
  var consumable=item.getData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE);
  return consumable!=null&&consumable.animation()==io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.DRINK;
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void consume(PlayerItemConsumeEvent event){
  Player player=event.getPlayer();if(!eligible(player))return;
  ItemStack item=event.getItem();boolean water=plainWater(item);int raw=rawFoodRestoration(item);
  int amount=water?35:raw>0?raw:restoration(item);
  boolean custom=!water&&raw==0&&customDrink(item);
  if(amount<=0)return;
  Bukkit.getScheduler().runTask(plugin,()->{if(!event.isCancelled()&&eligible(player)){UUID id=player.getUniqueId();double[] balance=refill(values.get(id),reserves.get(id),amount,custom);values.put(id,balance[0]);reserves.put(id,balance[1]);}});
 }
 @EventHandler public void quit(PlayerQuitEvent event){hud.forget(event.getPlayer());hide(event.getPlayer().getUniqueId());}
}
