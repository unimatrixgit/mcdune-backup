package com.example.dunerealms;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/** Shared marks and tools without any dependency on the spice ledger. */
final class HarvesterLandmarks implements AutoCloseable {
    private static final NamespacedKey ID=new NamespacedKey("dunerealms","machine_supply");
    private final List<NamespacedKey> recipes=new ArrayList<>();

    boolean isWrench(ItemStack item){return tagged(item,Material.SHEARS,"wrench");}
    boolean isLandmark(ItemStack item){return tagged(item,Material.REDSTONE_TORCH,"landmark");}

    void registerRecipes() {
        recipe("machine_wrench",stock(Material.SHEARS,"wrench","Machine Wrench","Link Landmark Torches to a machine."),
            new String[]{"C C"," C "," C "},Map.of('C',Material.COPPER_INGOT));
        recipe("landmark_torch",stock(Material.REDSTONE_TORCH,"landmark","Landmark Torch","Marks one corner of a work area.").asQuantity(2),
            new String[]{"T","C","Q"},Map.of('T',Material.REDSTONE_TORCH,'C',Material.COPPER_INGOT,'Q',Material.QUARTZ));
    }

    private void recipe(String id,ItemStack item,String[] shape,Map<Character,Material> ingredients) {
        var key=new NamespacedKey("dunerealms",id);
        if(Bukkit.getRecipe(key)!=null) return;
        var recipe=new ShapedRecipe(key,item).shape(shape);
        ingredients.forEach(recipe::setIngredient);
        if(!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Could not register "+key);
        recipes.add(key);
    }

    static NamespacedKey key(Block at) {
        return new NamespacedKey("dunerealms","landmark_"+(at.getX()&15)+"_"+at.getY()+"_"+(at.getZ()&15));
    }

    static boolean ownedBy(Block at,UUID owner) {
        return at.getType()==Material.REDSTONE_TORCH && owner.toString().equals(
            at.getChunk().getPersistentDataContainer().get(key(at),PersistentDataType.STRING));
    }

    private static boolean tagged(ItemStack item,Material type,String value) {
        return item!=null&&item.getType()==type&&item.hasItemMeta()
            && value.equals(item.getItemMeta().getPersistentDataContainer().get(ID,PersistentDataType.STRING));
    }

    private static ItemStack stock(Material material,String id,String name,String lore) {
        var item=new ItemStack(material);
        item.editMeta(meta->{
            meta.displayName(Component.text(name));
            if (id.equals("wrench")) meta.setItemModel(new NamespacedKey("dunerealms","tekkit/machine_wrench"));
            meta.lore(List.of(Component.text(lore)));
            meta.getPersistentDataContainer().set(ID,PersistentDataType.STRING,id);
        });
        return item;
    }

    @Override public void close() {
        recipes.forEach(Bukkit::removeRecipe);
        recipes.clear();
    }
}
