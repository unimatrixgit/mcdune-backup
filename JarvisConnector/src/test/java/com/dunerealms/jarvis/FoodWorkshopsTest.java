package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.World;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import com.google.gson.JsonParser;
import java.util.List;
class FoodWorkshopsTest {
 private World world(String name,World.Environment env){var w=mock(World.class);when(w.getName()).thenReturn(name);when(w.getEnvironment()).thenReturn(env);return w;}
 @Test void machinesRespectRegionalAndDimensionPolicy(){
  assertTrue(FoodWorkshops.permitted("flour_mill",world("caladan",World.Environment.NORMAL)));
  assertFalse(FoodWorkshops.permitted("flour_mill",world("kaitain",World.Environment.NORMAL)));
  for(String name:List.of("caladan","kaitain"))assertTrue(FoodWorkshops.permitted("fermenter",world(name,World.Environment.NORMAL)));
  for(String name:List.of("arrakis","salusa_secundus","lobby"))assertFalse(FoodWorkshops.permitted("fermenter",world(name,World.Environment.NORMAL)));
  assertFalse(FoodWorkshops.permitted("fermenter",world("kaitain",World.Environment.NETHER)));
 }
 @Test void dairyPrototypeUsesLocalProducerButOtherProductsKeepTheirNativeOrigin(){
  var plugin=mock(Plugin.class);var config=new YamlConfiguration();config.set("native.server-key","caladan");when(plugin.getConfig()).thenReturn(config);
  var row=new RegionalCooking.Product("cream","kaitain",Material.HONEY_BOTTLE,"cooking/cream","craft",3,1,"existing lore",null,List.of());
  var json=JsonParser.parseString("{\"productionWorlds\":[\"kaitain\",\"caladan\"]}").getAsJsonObject();
  assertEquals("caladan",FoodWorkshops.localProduct(plugin,row,json).world());
  assertEquals("kaitain",FoodWorkshops.localProduct(plugin,row,JsonParser.parseString("{}").getAsJsonObject()).world());
  assertThrows(IllegalArgumentException.class,()->FoodWorkshops.worlds(JsonParser.parseString("{\"worlds\":[\"caladan\",\"caladan\"]}").getAsJsonObject(),"worlds",List.of()));
 }
}
