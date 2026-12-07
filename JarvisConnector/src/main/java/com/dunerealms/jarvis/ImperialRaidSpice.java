package com.dunerealms.jarvis;
import java.util.function.Consumer;
import org.bukkit.*;import org.bukkit.inventory.ItemStack;import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;import net.kyori.adventure.text.format.NamedTextColor;
/** Same raw-spice identity consumed by the existing Exchange; no player mining proof is fabricated. */
final class ImperialRaidSpice {
 static ItemStack create(int amount,Consumer<ItemStack> stamp){
  if(amount<1||amount>64)throw new IllegalArgumentException("Spice stack bound");
  var item=new ItemStack(Material.ORANGE_DYE,amount);var meta=item.getItemMeta();meta.displayName(Component.text("Melange Spice",NamedTextColor.GOLD));
  meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"spice");meta.getPersistentDataContainer().set(ItemOrigin.WORLD,PersistentDataType.STRING,"arrakis");item.setItemMeta(meta);stamp.accept(item);
  if(!ExchangeInventory.rawSpice(item)||item.getAmount()!=amount)throw new IllegalStateException("Raid spice did not retain commodity identity");return item;
 }
}
