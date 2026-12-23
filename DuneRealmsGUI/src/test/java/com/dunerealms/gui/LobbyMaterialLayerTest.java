package com.dunerealms.gui;
import java.util.*;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LobbyMaterialLayerTest {
 private static final String SOURCE="a".repeat(40),HASH="b".repeat(40),URL="https://www.dunerealms.com/downloads/DuneRealms-Building-Materials-"+SOURCE+".zip";
 @Test void pinsAndPackIdentityCannotReplaceTheProxyFoundation(){
  assertTrue(LobbyMaterialLayer.valid(URL,HASH,"c".repeat(64),SOURCE));
  assertFalse(LobbyMaterialLayer.valid(URL,"bad","c".repeat(64),SOURCE));
  assertFalse(LobbyMaterialLayer.valid(URL.replace("Building-Materials","Network"),HASH,"c".repeat(64),SOURCE));
  assertNotEquals(UUID.fromString(MenuPackPolicy.UNIFIED_ID),LobbyMaterialLayer.ID);
  assertNotEquals(PlanetMaterialPolicy.PACK_ID,LobbyMaterialLayer.ID);
 }
 @Test void waitsForVerifiedBasePackOffersOnceAndStopsAfterFailure()throws Exception{
  try(var b=mockStatic(Bukkit.class);var bedrock=mockStatic(BedrockForms.class);var menus=mockStatic(MCGUIMenus.class)){
   b.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));b.when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));
   var plugin=mock(JavaPlugin.class);when(plugin.getLogger()).thenReturn(Logger.getLogger("material-test"));
   var c=LobbyMaterialLayer.class.getDeclaredConstructor(JavaPlugin.class,String.class,String.class);c.setAccessible(true);var layer=c.newInstance(plugin,URL,HASH);
   var offer=LobbyMaterialLayer.class.getDeclaredMethod("offer",Player.class);offer.setAccessible(true);
   Player p=mock(Player.class);when(p.getUniqueId()).thenReturn(UUID.randomUUID());when(p.isOnline()).thenReturn(true);when(p.getName()).thenReturn("MaterialProbe");
   offer.invoke(layer,p);verify(p,never()).addResourcePack(any(),anyString(),any(),anyString(),anyBoolean());
   menus.when(()->MCGUIMenus.assetsLoaded(p)).thenReturn(true);offer.invoke(layer,p);offer.invoke(layer,p);
   verify(p,times(1)).addResourcePack(eq(LobbyMaterialLayer.ID),eq(URL),eq(HexFormat.of().parseHex(HASH)),anyString(),eq(false));
   verify(p,never()).removeResourcePack(any(UUID.class));
   layer.quit(new org.bukkit.event.player.PlayerQuitEvent(p,net.kyori.adventure.text.Component.empty()));
   layer.status(new PlayerResourcePackStatusEvent(p,LobbyMaterialLayer.ID,PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD));
   offer.invoke(layer,p);verify(p,times(1)).addResourcePack(any(),anyString(),any(),anyString(),anyBoolean());
   layer.quit(new org.bukkit.event.player.PlayerQuitEvent(p,net.kyori.adventure.text.Component.empty()));
   bedrock.when(()->BedrockForms.isBedrock(p)).thenReturn(true);offer.invoke(layer,p);verify(p,times(1)).addResourcePack(any(),anyString(),any(),anyString(),anyBoolean());
  }
 }
}
