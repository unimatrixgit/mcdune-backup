package com.dunerealms.jarvis;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FoodRecipeGuardTest {
 private FoodRecipeGuard guard(){return new FoodRecipeGuard(Set.of("raw_baguette","raw_croissant","sea_salt","hot_cocoa","spice","bio_paste"),Map.of("raw_baguette",Set.of("caladan"),"raw_croissant",Set.of("caladan"),"sea_salt",Set.of("caladan"),"hot_cocoa",Set.of("caladan"),"baguette",Set.of("caladan")));}
 private ItemStack item(String id,boolean regional){
  var stack=mock(ItemStack.class);var meta=mock(ItemMeta.class);var pdc=mock(PersistentDataContainer.class);when(stack.hasItemMeta()).thenReturn(true);when(stack.getItemMeta()).thenReturn(meta);when(meta.getPersistentDataContainer()).thenReturn(pdc);
  when(pdc.get(any(NamespacedKey.class),eq(PersistentDataType.STRING))).thenAnswer(a->{var key=(NamespacedKey)a.getArgument(0);return key.toString().equals("executableitems:ei-id")?id:regional&&key.toString().equals("dunerealms:regional_food")?id:null;});return stack;
 }
 private World world(String name){var w=mock(World.class);when(w.getName()).thenReturn(name);when(w.getEnvironment()).thenReturn(World.Environment.NORMAL);return w;}
 private FurnaceRecipe vanilla(){var r=mock(FurnaceRecipe.class);when(r.getKey()).thenReturn(NamespacedKey.minecraft("brick"));return r;}
 @Test void allRegionalIdentitiesCannotUseVanillaHeatFallbacks(){
  var ids=new HashSet<String>();var worlds=new HashMap<String,Set<String>>();
  try(var stream=getClass().getClassLoader().getResourceAsStream("regional-cooking.json")){
   for(var e:JsonParser.parseReader(new InputStreamReader(stream)).getAsJsonObject().getAsJsonArray("items")){var row=e.getAsJsonObject();ids.add(row.get("id").getAsString());worlds.put(row.get("id").getAsString(),Set.of(row.get("world").getAsString()));}
  }catch(Exception e){throw new AssertionError(e);}
  assertTrue(ids.size()>=284);assertTrue(ids.containsAll(Set.of("flour_sack","flour_mill","fermenter","coffee_brewer","melange_espresso","light_spice_espresso")));var guard=new FoodRecipeGuard(ids,worlds);var block=mock(Block.class);var caladan=world("caladan");when(block.getWorld()).thenReturn(caladan);
  for(String id:ids){var event=new FurnaceSmeltEvent(block,item(id,true),mock(ItemStack.class),vanilla());guard.cook(event);assertTrue(event.isCancelled(),id);}
 }
 @Test void wrongOvenPreservesFuelButSmokerAndNormalClayRemainAllowed(){
  var g=guard();var raw=item("raw_baguette",true);var block=mock(Block.class);var caladan=world("caladan");when(block.getWorld()).thenReturn(caladan);when(block.getType()).thenReturn(Material.FURNACE);
  var tile=mock(Furnace.class);var inventory=mock(FurnaceInventory.class);when(block.getState()).thenReturn(tile);when(tile.getInventory()).thenReturn(inventory);when(inventory.getSmelting()).thenReturn(raw);
  var smoker=mock(SmokingRecipe.class);when(smoker.getKey()).thenReturn(new NamespacedKey("dunerealms","baguette"));var choice=mock(RecipeChoice.class);when(choice.test(raw)).thenReturn(true);when(smoker.getInputChoice()).thenReturn(choice);
  try(var b=mockStatic(Bukkit.class)){
   b.when(Bukkit::recipeIterator).thenAnswer(a->List.<Recipe>of(vanilla(),smoker).iterator());
   b.when(()->Bukkit.getRecipe(smoker.getKey())).thenReturn(smoker);g.refreshRecipes();
   var burn=new FurnaceBurnEvent(block,mock(ItemStack.class),1600);g.burn(burn);assertTrue(burn.isCancelled());
   when(block.getType()).thenReturn(Material.SMOKER);var valid=new FurnaceBurnEvent(block,mock(ItemStack.class),1600);g.burn(valid);assertFalse(valid.isCancelled());
   var ordinary=item(null,false);when(inventory.getSmelting()).thenReturn(ordinary);var clay=new FurnaceBurnEvent(block,mock(ItemStack.class),1600);g.burn(clay);assertFalse(clay.isCancelled());
  }
  assertTrue(g.cookingAllowed(smoker,world("caladan")));assertFalse(g.cookingAllowed(smoker,world("kaitain")));
  var permitted=new FurnaceSmeltEvent(block,raw,mock(ItemStack.class),smoker);g.cook(permitted);assertFalse(permitted.isCancelled());
  var plain=new FurnaceSmeltEvent(block,item(null,false),mock(ItemStack.class),vanilla());g.cook(plain);assertFalse(plain.isCancelled());
 }
 @Test void strawberryCakeCanBakeInBothProductionWorlds(){
  String cakeId="strawberry_sponge_cake";
  var g=new FoodRecipeGuard(Set.of(cakeId),Map.of(cakeId,Set.of("caladan","kaitain")));
  var recipe=mock(SmokingRecipe.class);
  when(recipe.getKey()).thenReturn(new NamespacedKey("dunerealms",cakeId));
  assertTrue(g.cookingAllowed(recipe,world("caladan")));
  assertTrue(g.cookingAllowed(recipe,world("kaitain")));
  assertFalse(g.cookingAllowed(recipe,world("giedi_prime")));
 }
 @Test void vanillaCraftingRejectsCustomCarriersWithoutBlockingExistingCustomRecipes(){
  var r=mock(ShapelessRecipe.class);when(r.getKey()).thenReturn(NamespacedKey.minecraft("cake"));assertTrue(guard().vanillaCraft(r,new ItemStack[]{item("sea_salt",true)}));assertFalse(guard().vanillaCraft(r,new ItemStack[]{item(null,false)}));
  when(r.getKey()).thenReturn(new NamespacedKey("executablecrafting","spice_dough"));assertFalse(guard().vanillaCraft(r,new ItemStack[]{item("spice",false)}));
 }
 @Test void vanillaAlchemyCannotConsumeRegionalDrinksOrSaltButLegacySpiceBrewingIsUnchanged(){
  var inventory=mock(BrewerInventory.class);var cocoa=item("hot_cocoa",true);when(inventory.getItem(0)).thenReturn(cocoa);var e=mock(BrewEvent.class);when(e.getContents()).thenReturn(inventory);guard().brew(e);verify(e).setCancelled(true);
  var legacy=mock(BrewEvent.class);when(legacy.getContents()).thenReturn(inventory);var spice=item("spice",false);when(inventory.getItem(0)).thenReturn(spice);guard().brew(legacy);verify(legacy,never()).setCancelled(true);
  when(inventory.getItem(0)).thenReturn(null);when(inventory.getIngredient()).thenReturn(spice);
  try(var authority=mockStatic(ArrakisBrewing.class)){authority.when(()->ArrakisBrewing.spice(spice)).thenReturn(true);var approved=mock(BrewEvent.class);when(approved.getContents()).thenReturn(inventory);guard().brew(approved);verify(approved,never()).setCancelled(true);}
  var paste=item("bio_paste",false);when(inventory.getIngredient()).thenReturn(paste);var blocked=mock(BrewEvent.class);when(blocked.getContents()).thenReturn(inventory);guard().brew(blocked);verify(blocked).setCancelled(true);
 }
}
