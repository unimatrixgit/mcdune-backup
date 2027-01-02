package com.dunerealms.jarvis;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerRecipeDiscoverEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import java.util.List;
/** Native crafting consumes ingredients; custom spice identity and planet are revalidated. */
final class CraftedFlight implements Listener {
 static final NamespacedKey KEY=new NamespacedKey("dunerealms","elytra"),ENGINE=new NamespacedKey("executableitems","ei-id");
 CraftedFlight(Plugin plugin){Bukkit.getPluginManager().registerEvents(this,plugin);}
 static boolean world(String name){return "arrakis".equals(name);}
 static ItemStack result(){var item=new ItemStack(Material.ELYTRA);var m=item.getItemMeta();m.displayName(Component.text("Elytra",NamedTextColor.DARK_PURPLE).decoration(TextDecoration.ITALIC,false));m.lore(List.of(Component.text("VERY RARE | MK XI",NamedTextColor.DARK_PURPLE).decoration(TextDecoration.ITALIC,false),Component.text("S1 · FLIGHT EQUIPMENT",NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false),Component.text("Forged above the sands. Made for distant skies.",NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,true)));
  var p=m.getPersistentDataContainer();p.set(ENGINE,PersistentDataType.STRING,"dr_s1_elytra_crafted_v2");p.set(ItemMetadataOverlay.QUALITY,PersistentDataType.STRING,"very_rare");p.set(ItemMetadataOverlay.MARK,PersistentDataType.STRING,"11");p.set(ItemMetadataOverlay.CLASS,PersistentDataType.STRING,"flight-equipment");p.set(ItemMetadataOverlay.POLICY,PersistentDataType.STRING,ItemMetadataPolicy.VERSION);m.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING,3,true);m.addEnchant(org.bukkit.enchantments.Enchantment.MENDING,1,true);item.setItemMeta(m);return item;
 }
 @EventHandler public void loaded(ServerLoadEvent e){Bukkit.removeRecipe(KEY);var r=new ShapedRecipe(KEY,result());r.shape("NMN","IDI","CMC");r.setIngredient('N',Material.NETHERITE_INGOT);r.setIngredient('M',Material.PHANTOM_MEMBRANE);r.setIngredient('I',Material.IRON_INGOT);r.setIngredient('D',Material.DIAMOND);r.setIngredient('C',Material.ORANGE_DYE);if(!Bukkit.addRecipe(r))throw new IllegalStateException("Elytra recipe registration failed");}
 private static boolean ours(Recipe r){return r instanceof Keyed k&&KEY.equals(k.getKey());}
 private static boolean contaminated(ItemStack item){return item!=null&&item.getType()==Material.ORANGE_DYE&&item.hasItemMeta()&&"polluted_refined_spice".equals(item.getItemMeta().getPersistentDataContainer().get(ENGINE,PersistentDataType.STRING));}
 private static boolean inputs(ItemStack[] a){return a.length==9&&contaminated(a[6])&&contaminated(a[8]);}
 @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareItemCraftEvent e){if(ours(e.getRecipe()))e.getInventory().setResult(world(e.getView().getPlayer().getWorld().getName())&&inputs(e.getInventory().getMatrix())?result():null);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){if(ours(e.getRecipe())&&(!world(e.getWhoClicked().getWorld().getName())||!inputs(e.getInventory().getMatrix()))){e.setCancelled(true);e.getInventory().setResult(null);}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void automated(org.bukkit.event.block.CrafterCraftEvent e){if(ours(e.getRecipe())&&(!world(e.getBlock().getWorld().getName())||!(e.getBlock().getState() instanceof org.bukkit.block.Crafter c)||!inputs(c.getInventory().getContents())))e.setCancelled(true);}
 // The dossier reveals this recipe on the final quest. Do not leak it through
 // automatic recipe-book discovery while earlier steps are still locked.
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void discovery(PlayerRecipeDiscoverEvent e){if(KEY.equals(e.getRecipe()))e.setCancelled(true);}
}
