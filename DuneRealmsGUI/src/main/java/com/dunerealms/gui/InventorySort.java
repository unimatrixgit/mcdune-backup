package com.dunerealms.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Sorts a player's own storage slots (9-35) by DuneRealms Mark then quality.
 * Reads only the existing dunerealms:equipment_mark / dunerealms:quality tags (CentralItemTags); it never infers grade
 * from material or lore, never merges, creates, splits or deletes stacks, and leaves hotbar, armour and offhand alone.
 * Untagged items sort after tagged ones, by material then amount.
 */
final class InventorySort {
 /** Lowest to highest. Matches ItemMetadataPolicy.QUALITIES. */
 static final List<String> QUALITIES=List.of("common","uncommon","rare","very_rare","legendary","mythic","relic");
 static final int FIRST_SLOT=9,LAST_SLOT=35;

 /** Plain-data sort key so the ordering is testable without a server. mark -1 = untagged. */
 record Key(int mark,int quality,String material,int amount,int original){}

 static int markValue(String mark){
  if(mark==null)return -1;
  if(mark.equals("infinite"))return 15;
  try{int value=Integer.parseInt(mark);return value>=0&&value<=14?value:-1;}catch(NumberFormatException e){return -1;}
 }
 static int qualityValue(String quality){return quality==null?-1:QUALITIES.indexOf(quality.toLowerCase(Locale.ROOT));}

 static Comparator<Key> order(boolean descending){
  Comparator<Key> tagged=Comparator.comparingInt((Key key)->key.mark>=0?0:1);
  Comparator<Key> marks=Comparator.comparingInt(Key::mark);
  Comparator<Key> qualities=Comparator.comparingInt(Key::quality);
  if(descending){marks=marks.reversed();qualities=qualities.reversed();}
  return tagged.thenComparing(marks).thenComparing(qualities).thenComparing(Key::material).thenComparing(Comparator.comparingInt(Key::amount).reversed()).thenComparingInt(Key::original);
 }

 static Key key(ItemStack item,int original){
  CentralItemTags.Values tags=item.hasItemMeta()?CentralItemTags.read(item.getItemMeta().getPersistentDataContainer()):new CentralItemTags.Values(null,null,null);
  return new Key(markValue(tags.mark()),qualityValue(tags.quality()),item.getType().name(),item.getAmount(),original);
 }

 /** Returns the number of moved stacks, or -1 if the safety check failed and nothing was changed. */
 static int sort(Player player,boolean descending){
  PlayerInventory inventory=player.getInventory();
  List<ItemStack> stacks=new ArrayList<>();List<Key> keys=new ArrayList<>();
  for(int slot=FIRST_SLOT;slot<=LAST_SLOT;slot++){
   ItemStack item=inventory.getItem(slot);
   if(item==null||item.getType().isAir())continue;
   keys.add(key(item,stacks.size()));stacks.add(item);
  }
  keys.sort(order(descending));
  List<ItemStack> sorted=new ArrayList<>();
  for(Key key:keys)sorted.add(stacks.get(key.original()));
  if(sorted.size()!=stacks.size()||!sameMultiset(stacks,sorted))return -1;
  int moved=0,slot=FIRST_SLOT;
  for(ItemStack item:sorted){if(!item.equals(inventory.getItem(slot)))moved++;inventory.setItem(slot++,item);}
  while(slot<=LAST_SLOT)inventory.setItem(slot++,null);
  return moved;
 }
 private static boolean sameMultiset(List<ItemStack> a,List<ItemStack> b){
  List<ItemStack> rest=new ArrayList<>(b);
  for(ItemStack item:a)if(!rest.remove(item))return false;
  return rest.isEmpty();
 }
}
