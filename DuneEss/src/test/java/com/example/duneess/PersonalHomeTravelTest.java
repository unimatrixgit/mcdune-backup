package com.example.duneess;
import org.bukkit.*;import org.bukkit.entity.Player;import org.bukkit.plugin.java.JavaPlugin;import org.bukkit.plugin.PluginManager;import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;import org.mockito.MockedStatic;
import java.nio.file.*;import java.util.*;import java.util.concurrent.CompletableFuture;
import com.google.gson.*;
import static org.mockito.Mockito.*;import static org.mockito.ArgumentMatchers.*;import static org.junit.jupiter.api.Assertions.*;

class PersonalHomeTravelTest {
 @TempDir Path directory;
 public static class Connector extends JavaPlugin{public String requestHome(UUID id,String body)throws Exception{return null;}}
 @Test void waitsFiveSecondsAndKeepsOneDeliveryUntilActualTeleportAndBankReceipt()throws Exception{
  try(var f=new Fixture(directory)){
   var travel=new PersonalHomeTravel(f.plugin);travel.begin(f.player,f.location);
   assertEquals(100L,f.delay);verify(f.connector,never()).requestHome(any(),any());assertFalse(Files.exists(directory.resolve("home-journeys.yml")));
   f.delayed.remove().run();assertTrue(Files.exists(directory.resolve("home-journeys.yml")));f.asynchronous.remove().run();f.main.remove().run();
   verify(f.player).teleportAsync(f.location);f.periodic.getFirst().run();assertEquals(0,f.asynchronous.size());
   f.teleport.complete(true);f.main.remove().run();f.asynchronous.remove().run();f.main.remove().run();
   assertEquals(List.of("reserve","arrive"),f.calls.stream().map(q->q.get("action").getAsString()).toList());
   assertEquals(f.calls.get(0).get("requestId"),f.calls.get(1).get("requestId"));
   assertFalse(org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(directory.resolve("home-journeys.yml").toFile()).contains(f.id.toString()));
  }
 }
 @Test void lostReplyRecoversSameReferenceAndOfflinePlayerCancelsWithoutTeleport()throws Exception{
  try(var f=new Fixture(directory)){
   var travel=new PersonalHomeTravel(f.plugin);doThrow(new java.io.IOException("lost reply")).doAnswer(f::respond).when(f.connector).requestHome(any(),any());
   travel.begin(f.player,f.location);f.delayed.remove().run();f.asynchronous.remove().run();f.main.remove().run();
   var saved=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(directory.resolve("home-journeys.yml").toFile()).getString(f.id+".requestId");
   when(f.player.isOnline()).thenReturn(false);f.periodic.getFirst().run();f.asynchronous.remove().run();f.main.remove().run();
   f.periodic.getFirst().run();f.asynchronous.remove().run();f.main.remove().run();
   verify(f.player,never()).teleportAsync(any(Location.class));assertEquals(List.of("reserve","cancel"),f.calls.stream().map(q->q.get("action").getAsString()).toList());assertEquals(saved,f.calls.getFirst().get("requestId").getAsString());
  }
 }
 @Test void differentWorldAndUnavailableHomesNeverReachBank()throws Exception{
  try(var f=new Fixture(directory)){
   var travel=new PersonalHomeTravel(f.plugin);var other=mock(World.class);var border=f.world.getWorldBorder();when(other.getWorldBorder()).thenReturn(border);when(other.getMinHeight()).thenReturn(-64);when(other.getMaxHeight()).thenReturn(320);
   travel.begin(f.player,null);travel.begin(f.player,new Location(other,0,70,0));assertTrue(f.delayed.isEmpty());verify(f.connector,never()).requestHome(any(),any());
  }
 }
 class Fixture implements AutoCloseable{
  final JavaPlugin plugin=mock(JavaPlugin.class);final Connector connector=mock(Connector.class);final Player player=mock(Player.class);final UUID id=UUID.randomUUID();
  final World world=mock(World.class);final Location location=new Location(world,1,70,2);final CompletableFuture<Boolean> teleport=new CompletableFuture<>();
  final Queue<Runnable> delayed=new ArrayDeque<>(),asynchronous=new ArrayDeque<>(),main=new ArrayDeque<>();final List<Runnable> periodic=new ArrayList<>();final List<JsonObject> calls=new ArrayList<>();long delay;
  final MockedStatic<Bukkit> bukkit=mockStatic(Bukkit.class);
  Fixture(Path directory)throws Exception{
   when(plugin.getDataFolder()).thenReturn(directory.toFile());when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
   when(world.getUID()).thenReturn(UUID.randomUUID());when(world.getName()).thenReturn("test_world");when(world.getMinHeight()).thenReturn(-64);when(world.getMaxHeight()).thenReturn(320);var border=mock(WorldBorder.class);when(world.getWorldBorder()).thenReturn(border);when(border.isInside(any())).thenReturn(true);
   when(player.getUniqueId()).thenReturn(id);when(player.getWorld()).thenReturn(world);when(player.isOnline()).thenReturn(true);when(player.teleportAsync(any(Location.class))).thenReturn(teleport);
   var manager=mock(PluginManager.class);when(manager.getPlugin("JarvisTranslator")).thenReturn(connector);when(connector.isEnabled()).thenReturn(true);doAnswer(this::respond).when(connector).requestHome(any(),any());
   var scheduler=mock(BukkitScheduler.class);when(scheduler.runTaskTimer(eq(plugin),any(Runnable.class),anyLong(),anyLong())).thenAnswer(a->{periodic.add(a.getArgument(1));return null;});
   when(scheduler.runTaskLater(eq(plugin),any(Runnable.class),anyLong())).thenAnswer(a->{delay=a.getArgument(2);delayed.add(a.getArgument(1));return null;});
   when(scheduler.runTaskAsynchronously(eq(plugin),any(Runnable.class))).thenAnswer(a->{asynchronous.add(a.getArgument(1));return null;});when(scheduler.runTask(eq(plugin),any(Runnable.class))).thenAnswer(a->{main.add(a.getArgument(1));return null;});
   bukkit.when(Bukkit::getPluginManager).thenReturn(manager);bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);bukkit.when(()->Bukkit.getPlayer(id)).thenReturn(player);bukkit.when(()->Bukkit.getWorld("test_world")).thenReturn(world);
  }
  Object respond(org.mockito.invocation.InvocationOnMock a){var q=JsonParser.parseString(a.getArgument(1,String.class)).getAsJsonObject();calls.add(q);return "{\"ok\":true,\"state\":\""+(q.get("action").getAsString().equals("reserve")?"pending":q.get("action").getAsString().equals("arrive")?"arrived":"cancelled")+"\"}";}
  public void close(){bukkit.close();}
 }
}
