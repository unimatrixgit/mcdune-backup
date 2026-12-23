package com.dunerealms.jarvis;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class GoldmemberShovel {
 static final String ID="goldmembers_shovel_mk8";
 static ItemStack create(Consumer<ItemStack> stamp){
  // The existing spice harvester requires a netherite shovel. Appearance is gold through item_model.
  ItemStack item=new ItemStack(Material.NETHERITE_SHOVEL);var meta=item.getItemMeta();
  meta.displayName(Component.text("Goldmember's Shovel MK VIII",NamedTextColor.GOLD).decoration(TextDecoration.ITALIC,false));
  meta.lore(List.of(Component.text("\"I love gooooold!\"",NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC,true),
      Component.text("A Dutch collector's gilded blade, chasing gold beneath the spice.",NamedTextColor.GRAY)));
  meta.setItemModel(new NamespacedKey("dunerealms","pillager/"+ID));
  var pdc=meta.getPersistentDataContainer();pdc.set(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING,ID);
  pdc.set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"shovel");
  pdc.set(ItemOrigin.WORLD,PersistentDataType.STRING,"arrakis");item.setItemMeta(meta);stamp.accept(item);return item;
 }
}
