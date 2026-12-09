package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.World;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import com.google.gson.JsonParser;
import java.util.List;
class FoodWorkshopsTest {
 private World world(String name,World.Environment env){var w=mock(World.class);when(w.getName()).thenReturn(name);when(w.getEnvironment()).thenReturn(env);return w;}
 @Test void machinesRespectRegionalAndDimensionPolicy(){
  for(String machine:List.of("flour_mill","fermenter","dough_maker")){
   for(String name:List.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv","salusa_secundus"))
    assertTrue(FoodWorkshops.permitted(machine,world(name,World.Environment.NORMAL)),machine+" on "+name);
   assertFalse(FoodWorkshops.permitted(machine,world("lobby",World.Environment.NORMAL)));
   assertFalse(FoodWorkshops.permitted(machine,world("kaitain",World.Environment.NETHER)));
  }
  assertFalse(FoodWorkshops.permitted("cheese_ager",world("arrakis",World.Environment.NORMAL)));
  assertTrue(FoodWorkshops.permitted("cheese_ager",world("kaitain",World.Environment.NORMAL)));
 }
 @Test void dairyPrototypeUsesLocalProducerButOtherProductsKeepTheirNativeOrigin(){
  var plugin=mock(Plugin.class);var config=new YamlConfiguration();config.set("native.server-key","caladan");when(plugin.getConfig()).thenReturn(config);
  var row=new RegionalCooking.Product("cream","kaitain",Material.HONEY_BOTTLE,"cooking/cream","craft",3,1,"existing lore",null,List.of());
  var json=JsonParser.parseString("{\"productionWorlds\":[\"kaitain\",\"caladan\"]}").getAsJsonObject();
  assertEquals("caladan",FoodWorkshops.localProduct(plugin,row,json).world());
  assertEquals("kaitain",FoodWorkshops.localProduct(plugin,row,JsonParser.parseString("{}").getAsJsonObject()).world());
  assertThrows(IllegalArgumentException.class,()->FoodWorkshops.worlds(JsonParser.parseString("{\"worlds\":[\"caladan\",\"caladan\"]}").getAsJsonObject(),"worlds",List.of()));
 }
 @Test void allPoweredWorkshopsAcceptTaggedNativeFuel(){
  var fuel=mock(ItemStack.class);
  var burnable=mock(Material.class);
  var meta=mock(ItemMeta.class);
  var tags=mock(PersistentDataContainer.class);
  when(fuel.getType()).thenReturn(burnable);
  when(burnable.isFuel()).thenReturn(true);
  when(fuel.hasItemMeta()).thenReturn(true);
  when(fuel.getItemMeta()).thenReturn(meta);
  when(meta.getPersistentDataContainer()).thenReturn(tags);
  when(tags.has(RegionalFoodItem.ENGINE_ID)).thenReturn(true);
  when(tags.has(RegionalFoodItem.FOOD_ID)).thenReturn(true);
  for(String workshop:List.of("champenoise_barrel","wine_aging_barrel","fermenter","cheese_ager","dough_maker","flour_mill")){
   assertTrue(FoodWorkshops.acceptsFuel(workshop,fuel),workshop);
  }
  when(tags.has(new NamespacedKey("dunerealms","preview_only"))).thenReturn(true);
  assertFalse(FoodWorkshops.acceptsFuel("champenoise_barrel",fuel));
 }
}
