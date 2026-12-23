package com.dunerealms.jarvis;

import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;

/** Nine raw spice per block. Placed contraband remains contraband across restarts. */
final class SpiceBlocks implements Listener {
 private static final NamespacedKey RECIPE=new NamespacedKey("dunerealms","spice_block");
 private final Consumer<ItemStack> stamp;
 SpiceBlocks(Plugin plugin,Consumer<ItemStack> stamp){this.stamp=stamp;Bukkit.getPluginManager().registerEvents(this,plugin);}
 static String id(ItemStack item){if(item==null||item.isEmpty()||!item.hasItemMeta())return null;return item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING);}
 static boolean block(ItemStack item,String channel){return item!=null&&item.getType()==Material.DRIED_KELP_BLOCK&&!(item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey("dunerealms","preview_only")))&&(channel.equals("guild")?"spice_block":"smuggled_spice_block").equals(id(item));}
 ItemStack build(boolean smuggled){var item=new ItemStack(Material.DRIED_KELP_BLOCK);var m=item.getItemMeta();String id=smuggled?"smuggled_spice_block":"spice_block";m.displayName(Component.text(smuggled?"Smuggled Spice Block":"Spice Block",NamedTextColor.GREEN).decoration(TextDecoration.ITALIC,false));m.lore(List.of(Component.text("Nine raw "+(smuggled?"smuggled ":"")+"spice, pressed together.",NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false)));m.setItemModel(new NamespacedKey("dunerealms","ecology/"+id));var d=m.getPersistentDataContainer();d.set(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING,id);d.set(ItemOrigin.WORLD,PersistentDataType.STRING,"arrakis");item.setItemMeta(m);stamp.accept(item);return item;}
 ItemStack compress(ItemStack item){if(ExchangeInventory.saleSpice(item,"guild"))return build(false);if(ExchangeInventory.saleSpice(item,"smuggler"))return build(true);return null;}
 @EventHandler public void loaded(ServerLoadEvent e){Bukkit.removeRecipe(NamespacedKey.minecraft("dried_kelp_block"));Bukkit.removeRecipe(RECIPE);var recipe=new ShapedRecipe(RECIPE,build(false));recipe.shape("sss","sss","sss");recipe.setIngredient('s',Material.ORANGE_DYE);Bukkit.addRecipe(recipe);}
 private static boolean ours(Recipe recipe){return recipe instanceof Keyed k&&RECIPE.equals(k.getKey());}
 private ItemStack crafted(ItemStack[] matrix){if(matrix.length!=9)return null;Boolean smuggled=null;for(var input:matrix){boolean ordinary=ExchangeInventory.saleSpice(input,"guild"),contraband=ExchangeInventory.saleSpice(input,"smuggler");if(!ordinary&&!contraband||smuggled!=null&&smuggled!=contraband)return null;smuggled=contraband;}return build(Boolean.TRUE.equals(smuggled));}
 @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareItemCraftEvent e){if(ours(e.getRecipe()))e.getInventory().setResult(crafted(e.getInventory().getMatrix()));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){if(ours(e.getRecipe())&&crafted(e.getInventory().getMatrix())==null)e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void crafter(CrafterCraftEvent e){if(!ours(e.getRecipe()))return;var result=e.getBlock().getState() instanceof org.bukkit.block.Crafter c?crafted(c.getInventory().getContents()):null;if(result==null)e.setCancelled(true);else e.setResult(result);}
 private static NamespacedKey position(Block b){return new NamespacedKey("dunerealms","spice_at_"+(b.getX()&15)+"_"+b.getY()+"_"+(b.getZ()&15));}
 private static Byte marker(Block b){return b.getChunk().getPersistentDataContainer().get(position(b),PersistentDataType.BYTE);}
 private static void forget(Block b){b.getChunk().getPersistentDataContainer().remove(position(b));}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent e){forget(e.getBlock());if(block(e.getItemInHand(),"guild")||block(e.getItemInHand(),"smuggler"))e.getBlock().getChunk().getPersistentDataContainer().set(position(e.getBlock()),PersistentDataType.BYTE,(byte)(block(e.getItemInHand(),"smuggler")?1:0));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void drops(BlockDropItemEvent e){if(e.getBlockState().getType()!=Material.DRIED_KELP_BLOCK)return;var block=e.getBlock();Byte mark=marker(block);if(mark==null&&!block.getWorld().getName().equals("arrakis"))return;for(var entity:e.getItems())if(entity.getItemStack().getType()==Material.DRIED_KELP_BLOCK)entity.setItemStack(build(mark!=null&&mark==1));forget(block);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void creative(BlockBreakEvent e){if(e.getPlayer().getGameMode()==GameMode.CREATIVE||!e.isDropItems())forget(e.getBlock());}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void burn(BlockBurnEvent e){forget(e.getBlock());}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void explosion(BlockExplodeEvent e){for(var b:e.blockList())forget(b);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void entityExplosion(org.bukkit.event.entity.EntityExplodeEvent e){for(var b:e.blockList())forget(b);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void extend(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(b->marker(b)!=null))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void retract(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(b->marker(b)!=null))e.setCancelled(true);}
}
