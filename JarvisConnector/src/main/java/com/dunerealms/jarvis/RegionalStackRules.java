package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class RegionalStackRules {
    private static final NamespacedKey LEGACY=new NamespacedKey("dunerealms","item");
    private static final NamespacedKey PREVIEW=new NamespacedKey("dunerealms","preview_only");

    static void apply(ItemStack item,org.bukkit.inventory.meta.ItemMeta meta){
        if(meta==null||item==null||item.isEmpty()||item.getType()!=Material.POTION&&item.getType()!=Material.MILK_BUCKET)return;
        if(!RegionalCooking.plainWater(item)&&!authenticMilk(item))return;
        if(meta.hasMaxStackSize()&&meta.getMaxStackSize()==64)return;
        meta.setMaxStackSize(64);
    }
    private static boolean authenticMilk(ItemStack item){
        if(item.getType()!=Material.MILK_BUCKET)return false;
        var tags=item.getItemMeta().getPersistentDataContainer();
        if(tags.has(LEGACY)||tags.has(PREVIEW))return false;
        String engine=tags.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING);
        return engine==null||engine.equals("mooshroom_milk")
            &&engine.equals(tags.get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING));
    }
}
