package com.dunerealms.gui;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

final class RegionalCookbook {
    static final Map<String,String> REGIONS=Map.of(
        "arrakis","Arrakis","caladan","Caladan","kaitain","Kaitain",
        "giedi_prime","Giedi Prime","sigma_draconis_iv","Sigma Draconis IV");
    static final List<String> REGION_ORDER=List.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv");
    private static final List<String> ROMAN=List.of("0","I","II","III","IV","V","VI","VII","VIII","IX","X","XI","XII","XIII","XIV");

    record Ingredient(String id,int amount){}
    record Entry(String id,String name,String region,String station,Material material,NamespacedKey model,
                 String grade,String lore,List<Ingredient> inputs,String effect){}
    private final Map<String,Entry> entries;

    private static final Map<JavaPlugin,RegionalCookbook> CATALOGUES=new java.util.WeakHashMap<>();
    static RegionalCookbook get(JavaPlugin plugin){return CATALOGUES.computeIfAbsent(plugin,RegionalCookbook::load);}

    private static RegionalCookbook load(JavaPlugin plugin){
        try(var stream=plugin.getResource("regional-cooking.json")){
            if(stream==null)throw new IllegalStateException("Missing cooking catalogue");
            var entries=new ArrayList<Entry>();
            var document=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            for(var item:document.getAsJsonArray("items")){
                var row=item.getAsJsonObject();
                var input=new ArrayList<Ingredient>();
                for(var element:row.getAsJsonArray("inputs")){
                    var ingredient=element.getAsJsonObject();
                    input.add(new Ingredient(ingredient.get("id").getAsString(),ingredient.get("amount").getAsInt()));
                }
                var lore=new ArrayList<String>();row.getAsJsonArray("lore").forEach(line->lore.add(line.getAsString()));
                var alcohol=row.getAsJsonObject("alcohol");
                String effect=alcohol==null?(row.get("hydration").getAsInt()>0?"Hydration +"+row.get("hydration").getAsInt():""):
                    Math.round(alcohol.get("chance").getAsFloat()*100)+"% chance of nausea · "+alcohol.get("nauseaSeconds").getAsInt()+" s";
                String id = row.get("id").getAsString();
                if (id.equals("sea_salt")) effect = "Mine a coastal salt deposit on Caladan or Kaitain: 9 salt.";
                if (id.equals("hazelnuts")) effect = "Plant hazelnuts on oak logs on Caladan. Ripe pods yield 3.";
                entries.add(new Entry(id,row.get("name").getAsString(),
                    row.get("world").getAsString(),row.get("station").getAsString(),
                    Material.valueOf(row.get("material").getAsString().toUpperCase(Locale.ROOT)),
                    NamespacedKey.fromString(row.get("model").getAsString()),
                    row.get("quality").getAsString().replace('_',' ').toUpperCase(Locale.ROOT)+" · MK "+ROMAN.get(row.get("mark").getAsInt()),
                    String.join(" ",lore),List.copyOf(input),effect));
            }
            return new RegionalCookbook(entries);
        }catch(Exception failure){
            plugin.getLogger().warning("Regional Cookbook unavailable: "+failure.getClass().getSimpleName());
            return new RegionalCookbook(List.of());
        }
    }

    private RegionalCookbook(List<Entry> rows){
        entries=rows.stream().collect(Collectors.toMap(Entry::id,row->row,(a,b)->{
            throw new IllegalArgumentException("Duplicate recipe "+a.id());
        },java.util.LinkedHashMap::new));
    }

    boolean available(){return !entries.isEmpty();}
    List<Entry> region(String region){return entries.values().stream().filter(entry->entry.region().equals(region)||region.equals("kaitain")&&entry.id().equals("sea_salt")).toList();}
    Entry entry(String id){return entries.get(id);}
    static String operation(String station){
        return switch(station){
            case "craft"->"Crafting table";
            case "smoker"->"Smoker";
            case "furnace"->"Furnace";
            case "forage"->"Natural oak or birch leaf decay";
            case "milk"->"Milk an adult mooshroom";
            case "harvest"->"Harvest in its native region";
            default->throw new IllegalArgumentException("Unknown station "+station);
        };
    }
}
