package com.dunerealms.jarvis;

import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;

/** Spice-infused furnace, smoker, blast furnace, campfire and soul campfire: same behaviour as vanilla, but every smelt takes half the time. */
final class SpiceFurnaces implements Listener {
 /** Vanilla block -> custom item id. */
 static final Map<Material,String> IDS=Map.of(Material.FURNACE,"spice_furnace",Material.SMOKER,"spice_smoker",Material.BLAST_FURNACE,"spice_blast_furnace",Material.CAMPFIRE,"spice_campfire",Material.SOUL_CAMPFIRE,"spice_soul_campfire");
 static final NamespacedKey MARK=new NamespacedKey("dunerealms","spice_infused_cooker");
 private static final NamespacedKey EI=new NamespacedKey("executableitems","ei-id");
 private final Consumer<ItemStack> stamp;
 SpiceFurnaces(Plugin plugin,Consumer<ItemStack> stamp){this.stamp=stamp;Bukkit.getPluginManager().registerEvents(this,plugin);}

 static String name(Material type){return switch(type){case SMOKER->"Spice-Infused Smoker";case BLAST_FURNACE->"Spice-Infused Blast Furnace";case CAMPFIRE->"Spice-Infused Campfire";case SOUL_CAMPFIRE->"Spice-Infused Soul Campfire";default->"Spice-Infused Furnace";};}
 static NamespacedKey key(Material type){return new NamespacedKey("dunerealms","spice_cooker_"+type.name().toLowerCase(Locale.ROOT));}
 /** True when the item is one of ours (and not an owner preview). */
 static boolean ours(ItemStack item){
  if(item==null||item.isEmpty()||!item.hasItemMeta())return false;
  var d=item.getItemMeta().getPersistentDataContainer();
  return !d.has(new NamespacedKey("dunerealms","preview_only"))&&IDS.get(item.getType())!=null&&IDS.get(item.getType()).equals(d.get(EI,PersistentDataType.STRING));
 }
 ItemStack build(Material type){
  var item=new ItemStack(type);var m=item.getItemMeta();String id=IDS.get(type);
  m.displayName(Component.text(name(type),NamedTextColor.GOLD).decoration(TextDecoration.ITALIC,false));
  m.lore(List.of(Component.text("Smelts at double speed.",NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false),
   Component.text("Infused with raw spice.",NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false)));
  m.setItemModel(new NamespacedKey("dunerealms","crafting/"+id));
  var d=m.getPersistentDataContainer();d.set(EI,PersistentDataType.STRING,id);
  item.setItemMeta(m);stamp.accept(item);return item;
 }
 private static boolean marked(BlockState state){return state instanceof TileState tile&&tile.getPersistentDataContainer().has(MARK,PersistentDataType.BYTE);}

 // Recipe: iron in the corners, raw spice on the four sides, the vanilla cooker in the middle.
 @EventHandler public void loaded(ServerLoadEvent e){
  for(Material type:IDS.keySet()){
   Bukkit.removeRecipe(key(type));
   var recipe=new ShapedRecipe(key(type),build(type));recipe.shape("isi","sXs","isi");
   recipe.setIngredient('i',Material.IRON_INGOT);recipe.setIngredient('s',Material.ORANGE_DYE);recipe.setIngredient('X',type);
   Bukkit.addRecipe(recipe);
  }
 }
 private static Material target(Recipe recipe){
  if(!(recipe instanceof Keyed k)||!"dunerealms".equals(k.getKey().getNamespace()))return null;
  for(Material type:IDS.keySet())if(key(type).equals(k.getKey()))return type;
  return null;
 }
 /** Only genuine raw spice (not any orange dye) may fill the four side slots. */
 static boolean spiceSlots(ItemStack[] matrix){
  if(matrix==null||matrix.length!=9)return false;
  if(ours(matrix[4]))return false;
  for(int slot:new int[]{1,3,5,7})if(!ExchangeInventory.saleSpice(matrix[slot],"guild"))return false;
  return true;
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareItemCraftEvent e){
  Material type=target(e.getRecipe());if(type==null)return;
  if(!spiceSlots(e.getInventory().getMatrix()))e.getInventory().setResult(null);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){
  if(target(e.getRecipe())!=null&&!spiceSlots(e.getInventory().getMatrix()))e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void crafter(CrafterCraftEvent e){
  if(target(e.getRecipe())==null)return;
  var inventory=e.getBlock().getState() instanceof org.bukkit.block.Crafter c?c.getInventory().getContents():null;
  if(!spiceSlots(inventory))e.setCancelled(true);
 }

 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent e){
  if(!ours(e.getItemInHand())||!(e.getBlockPlaced().getState() instanceof TileState tile))return;
  tile.getPersistentDataContainer().set(MARK,PersistentDataType.BYTE,(byte)1);tile.update();
 }
 /** Pick it up as the infused item again, keeping the marker out of vanilla furnaces. */
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void drops(BlockDropItemEvent e){
  if(!marked(e.getBlockState()))return;
  Material type=e.getBlockState().getType();if(!IDS.containsKey(type))return;
  boolean replaced=false;
  for(var drop:e.getItems()){var stack=drop.getItemStack();if(stack.getType()==type&&!ours(stack)&&!replaced){drop.setItemStack(build(type));replaced=true;}}
 }
 /** Every smelt starts with half the vanilla cook time. */
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void start(FurnaceStartSmeltEvent e){
  if(marked(e.getBlock().getState()))e.setTotalCookTime(CookSpeed.doubled(e.getTotalCookTime()));
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void campfire(CampfireStartEvent e){
  if(marked(e.getBlock().getState()))e.setTotalCookTime(CookSpeed.doubled(e.getTotalCookTime()));
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void burn(FurnaceBurnEvent e){
  Block b=e.getBlock();if(!marked(b.getState()))return;
  b.getWorld().spawnParticle(Particle.FLAME,b.getLocation().add(.5,1.05,.5),6,.2,.05,.2,.01);
 }
}
