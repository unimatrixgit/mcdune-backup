package com.dunerealms.jarvis;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.UseRemainder;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Apply stable regional metadata at production, before exposing the native recipe prototype. */
final class RegionalFoodItem {
    static final NamespacedKey ENGINE_ID = new NamespacedKey("executableitems","ei-id");
    static final NamespacedKey FOOD_ID = new NamespacedKey("dunerealms","regional_food");
    static final NamespacedKey THIRST = new NamespacedKey("dunerealms","regional_hydration");

    record Serving(int nutrition, float saturation, boolean drink, int hydration,
                   int intoxicationChance, int intoxicationSeconds) {
        Serving {
            if (nutrition < 0 || nutrition > 20 || !Float.isFinite(saturation) || saturation < 0 || saturation > 20
                || hydration < 0 || hydration > 100 || intoxicationChance < 0 || intoxicationChance > 100
                || intoxicationSeconds < 0 || intoxicationSeconds > 45
                || intoxicationChance > 0 && (!drink || intoxicationSeconds == 0)) {
                throw new IllegalArgumentException("Invalid regional serving");
            }
        }
    }

    private RegionalFoodItem() {}

    static ItemStack styled(ItemStack original,String flavour,Serving serving){
        var result=original.clone();
        var plain=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        result.editMeta(meta->{
            if(!meta.hasLore())return;
            var lines=new ArrayList<Component>();
            for(var line:meta.lore()){
                String text=plain.serialize(line);
                if(text.trim().equalsIgnoreCase("Made with ExecutableItems"))continue;
                if(!text.equals(flavour)){lines.add(line);continue;}
                var current=new StringBuilder();
                for(String word:text.split("\\s+")){
                    if(!current.isEmpty()&&current.length()+word.length()+1>38){
                        lines.add(flavourLine(current.toString()));
                        current.setLength(0);
                    }
                    if(!current.isEmpty())current.append(' ');
                    current.append(word);
                }
                if(!current.isEmpty())lines.add(flavourLine(current.toString()));
            }
            meta.lore(lines);
        });
        if(serving!=null&&!serving.drink()&&serving.nutrition()>0){
            result.setData(DataComponentTypes.FOOD,FoodProperties.food()
                .nutrition(Math.min(20,serving.nutrition()+2)).saturation(Math.min(20,serving.saturation()+2))
                .canAlwaysEat(serving.hydration()>0));
        }
        return result;
    }

    private static Component flavourLine(String text){
        return Component.text(text,NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false);
    }

    static ItemStack output(ItemStack definition, String id, Material material, String model, String world,
                            int mark, int amount, String flavour, Serving serving, ItemMetadataOverlay metadata) {
        if (definition == null || definition.getType()!=material || mark < 1 || mark > 14
            || amount < 1 || amount > definition.getMaxStackSize() || ItemOrigin.label(world)==null) {
            throw new IllegalArgumentException("Invalid regional item definition: "+id);
        }
        var result=definition.clone();
        var meta=result.getItemMeta();
        var data=meta.getPersistentDataContainer();
        if (!id.equals(data.get(ENGINE_ID,PersistentDataType.STRING)) || data.has(ItemOrigin.WORLD)) {
            throw new IllegalArgumentException("Wrong regional item identity: "+id);
        }
        data.set(FOOD_ID,PersistentDataType.STRING,id);
        data.set(new NamespacedKey("dunerealms","quality"),PersistentDataType.STRING,CraftingGrades.quality(mark));
        data.set(new NamespacedKey("dunerealms","equipment_mark"),PersistentDataType.STRING,Integer.toString(mark));
        data.set(new NamespacedKey("dunerealms","item_class"),PersistentDataType.STRING,serving==null?"resource":"consumable");
        data.set(new NamespacedKey("dunerealms","metadata_policy"),PersistentDataType.STRING,ItemMetadataPolicy.VERSION);
        if (model != null) meta.setItemModel(new NamespacedKey("dunerealms",model));
        var lore=new ArrayList<>(meta.hasLore()?meta.lore():List.<Component>of());
        if (!flavour.isBlank()) lore.add(Component.text(flavour,NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false));
        if (serving != null && serving.hydration() > 0)
            data.set(THIRST,PersistentDataType.INTEGER,serving.hydration());
        if (serving != null && serving.intoxicationChance() > 0) lore.add(Component.text(
            "Drunkenness: "+serving.intoxicationChance()+"% · "+serving.intoxicationSeconds()+" s",
            NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false));
        meta.lore(lore);
        result.setItemMeta(meta);
        if (serving != null) {
            result.setData(DataComponentTypes.FOOD,FoodProperties.food().nutrition(serving.nutrition())
                .saturation(serving.saturation()).canAlwaysEat(serving.drink()||serving.hydration()>0));
            var consume=Consumable.consumable().consumeSeconds(1.6f)
                .animation(serving.drink()?ItemUseAnimation.DRINK:ItemUseAnimation.EAT)
                .sound(Key.key(serving.drink()?"entity.generic.drink":"entity.generic.eat"))
                .hasConsumeParticles(!serving.drink());
            result.setData(DataComponentTypes.CONSUMABLE,consume);
            Material container=RegionalCraftRemainders.container(material);
            if(container!=null)result.setData(DataComponentTypes.USE_REMAINDER,UseRemainder.useRemainder(new ItemStack(container)));
        } else {
            result.unsetData(DataComponentTypes.FOOD);
            result.unsetData(DataComponentTypes.CONSUMABLE);
        }
        ItemOrigin.created(result,world);
        metadata.stamp(result);
        result.setAmount(amount);
        return result;
    }
}
