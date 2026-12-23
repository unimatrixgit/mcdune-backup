package com.example.dunerealms;
import java.sql.*;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HydrationReserveTest {
 @Test void swimmingAndSubmersionRefillOnlyTheMainMeter(){
  Player p=mock(Player.class);
  when(p.isSwimming()).thenReturn(true);
  assertArrayEquals(new double[]{9.5,0},HydrationProfiles.waterTick(p,10,0,.5));
  when(p.isInWater()).thenReturn(true);
  assertArrayEquals(new double[]{11,2},HydrationProfiles.waterTick(p,10,2,.5));
  when(p.isSwimming()).thenReturn(false);
  assertArrayEquals(new double[]{9.5,0},HydrationProfiles.waterTick(p,10,0,.5));
  when(p.isUnderWater()).thenReturn(true);
  when(p.getRemainingAir()).thenReturn(-10);
  assertArrayEquals(new double[]{1,0},HydrationProfiles.waterTick(p,0,0,.5));
  assertArrayEquals(new double[]{100,2},HydrationProfiles.waterTick(p,99.9,2,.5));
  verify(p,never()).setRemainingAir(anyInt());
 }
 @Test void emptyMeterDamagesOncePerTickUntilRefilled(){
  Player player=mock(Player.class);
  HydrationProfiles.applyThirstDamage(player,0.001,0);
  HydrationProfiles.applyThirstDamage(player,0,1);
  verifyNoInteractions(player);
  var empty=HydrationProfiles.drain(0.001,0,0.01);
  HydrationProfiles.applyThirstDamage(player,empty[0],empty[1]);
  HydrationProfiles.applyThirstDamage(player,0,0);
  var restored=HydrationProfiles.refill(0,0,35,false);
  HydrationProfiles.applyThirstDamage(player,restored[0],restored[1]);
  verify(player,times(2)).damage(1.0);
  verifyNoMoreInteractions(player);
 }
 @AfterEach void clear(){HydrationProfiles.close();}
 @Test void customOverflowBecomesABoundedReserveWhileWaterDoesNot(){
  assertArrayEquals(new double[]{100,30},HydrationProfiles.refill(100,0,30,true));
  assertArrayEquals(new double[]{100,15},HydrationProfiles.refill(90,0,25,true));
  assertArrayEquals(new double[]{100,100},HydrationProfiles.refill(100,95,20,true));
  assertArrayEquals(new double[]{100,0},HydrationProfiles.refill(90,0,35,false));
  assertArrayEquals(new double[]{100,20},HydrationProfiles.refill(100,20,35,false));
  assertArrayEquals(new double[]{35,0},HydrationProfiles.refill(0,0,35,true));
 }
 @Test void freshRawFoodsRestoreWaterWithoutSharingTheirCarrierWithCustomItems(){
  var food=mock(org.bukkit.inventory.ItemStack.class);
  when(food.getType()).thenReturn(org.bukkit.Material.MELON_SLICE);
  assertEquals(12,HydrationProfiles.rawFoodRestoration(food));
  when(food.getType()).thenReturn(org.bukkit.Material.CARROT);
  assertEquals(3,HydrationProfiles.rawFoodRestoration(food));
  when(food.getType()).thenReturn(org.bukkit.Material.POISONOUS_POTATO);
  assertEquals(0,HydrationProfiles.rawFoodRestoration(food));
  when(food.getType()).thenReturn(org.bukkit.Material.SWEET_BERRIES);
  var meta=mock(org.bukkit.inventory.meta.ItemMeta.class);
  var tags=mock(org.bukkit.persistence.PersistentDataContainer.class);
  when(food.hasItemMeta()).thenReturn(true);
  when(food.getItemMeta()).thenReturn(meta);
  when(meta.getPersistentDataContainer()).thenReturn(tags);
  when(tags.has(new org.bukkit.NamespacedKey("dunerealms","regional_food"))).thenReturn(true);
  assertEquals(0,HydrationProfiles.rawFoodRestoration(food));
 }
 @Test void reserveDrainsBeforeVisibleThirstAndRetainsPlanetRates(){
  assertArrayEquals(new double[]{100,29},HydrationProfiles.drain(100,30,1));
  assertArrayEquals(new double[]{99.85,0},HydrationProfiles.drain(100,.1,.25),1e-8);
  assertArrayEquals(new double[]{0,0},HydrationProfiles.drain(.1,0,1));
  assertEquals(1.5,HydrationProfiles.decay("arrakis")*60,1e-8);
  assertEquals(0.75,HydrationProfiles.decay("caladan")*60,1e-8);
 }
 @Test void invalidBalancesCannotBecomeProfiles(){
  assertThrows(IllegalArgumentException.class,()->HydrationProfiles.refill(100,Double.NaN,30,true));
  assertThrows(IllegalArgumentException.class,()->HydrationProfiles.drain(100,101,.1));
 }
 @Test void bothValuesBindInTheSameNativeProfileWrite()throws Exception{
  UUID id=UUID.randomUUID();Player player=mock(Player.class);when(player.getUniqueId()).thenReturn(id);
  ResultSet row=mock(ResultSet.class);when(row.getDouble("hydration")).thenReturn(100d);when(row.getDouble("hydration_reserve")).thenReturn(35d);
  HydrationProfiles.load(player,row);
  var q=mock(PreparedStatement.class);var connection=mock(Connection.class);var metadata=mock(DatabaseMetaData.class);
  when(q.getConnection()).thenReturn(connection);when(connection.getMetaData()).thenReturn(metadata);when(metadata.getDatabaseProductName()).thenReturn("MySQL");
  HydrationProfiles.bind(q,player);verify(q).setDouble(9,100);verify(q).setDouble(10,35);verify(q).setString(12,id.toString());
  HydrationProfiles.forget(player);assertThrows(SQLException.class,()->HydrationProfiles.bind(q,player));
 }
}
