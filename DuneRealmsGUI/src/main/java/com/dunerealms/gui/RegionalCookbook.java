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
    private final Map<String,List<String>> productionWorlds;

    private static final Map<JavaPlugin,RegionalCookbook> CATALOGUES=new java.util.WeakHashMap<>();
    static RegionalCookbook get(JavaPlugin plugin){return CATALOGUES.computeIfAbsent(plugin,RegionalCookbook::load);}

    private static RegionalCookbook load(JavaPlugin plugin){
        try(var stream=plugin.getResource("regional-cooking.json")){
            if(stream==null)throw new IllegalStateException("Missing cooking catalogue");
            var entries=new ArrayList<Entry>();
            var productionWorlds=new java.util.LinkedHashMap<String,List<String>>();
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
                    "Hydration +"+row.get("hydration").getAsInt()+" / "+Math.round(alcohol.get("chance").getAsFloat()*100)+"% chance of nausea · "+alcohol.get("nauseaSeconds").getAsInt()+" s";
                String id = row.get("id").getAsString();
                var worlds=new ArrayList<String>();
                if(row.has("productionWorlds"))row.getAsJsonArray("productionWorlds").forEach(world->worlds.add(world.getAsString()));
                else worlds.add(row.get("world").getAsString());
                productionWorlds.put(id,List.copyOf(worlds));
                if(worlds.size()>1)effect=(effect.isBlank()?"":effect+" · ")+"Craftable on "+worlds.stream().map(REGIONS::get).collect(Collectors.joining(", "))+".";
                if(row.get("amount").getAsInt()>1)effect=(effect.isBlank()?"":effect+" · ")+"Yield: "+row.get("amount").getAsInt()+".";
                if (id.equals("sea_salt")) effect = "Mine a coastal salt deposit on Caladan or Kaitain: 9 salt.";
                if(id.equals("flour_mill"))effect+=" Works on Caladan. Fuel: coal or lava bucket.";
                if(id.equals("fermenter"))effect+=" Works on Caladan and Kaitain. Fuel: coal or lava bucket.";
                if (id.equals("hazelnuts")) effect = "Plant hazelnuts on oak logs on Caladan. Ripe pods yield 3.";
                entries.add(new Entry(id,row.get("name").getAsString(),
                    row.get("world").getAsString(),row.get("station").getAsString(),
                    Material.valueOf(row.get("material").getAsString().toUpperCase(Locale.ROOT)),
                    NamespacedKey.fromString(row.get("model").getAsString()),
                    row.get("quality").getAsString().replace('_',' ').toUpperCase(Locale.ROOT)+" · MK "+ROMAN.get(row.get("mark").getAsInt()),
                    String.join(" ",lore),List.copyOf(input),effect));
            }
            if(document.has("additionalRecipes"))for(var value:document.getAsJsonArray("additionalRecipes")){
                var row=value.getAsJsonObject();String output=row.get("output").getAsString();
                var product=entries.stream().filter(entry->entry.id().equals(output)).findFirst().orElseThrow();
                var worlds=new ArrayList<String>();row.getAsJsonArray("worlds").forEach(world->worlds.add(world.getAsString()));
                var inputs=new ArrayList<Ingredient>();for(var input:row.getAsJsonArray("inputs")){
                    var item=input.getAsJsonObject();inputs.add(new Ingredient(item.get("id").getAsString(),item.get("amount").getAsInt()));
                }
                String id=row.get("id").getAsString(),station=row.get("station").getAsString();
                String effect="Yield: "+row.get("amount").getAsInt()+" "+product.name()+". Available on "+worlds.stream().map(REGIONS::get).collect(Collectors.joining(", "))+".";
                if(station.equals("mill")||station.equals("fermenter"))effect+=" Fuel: coal or lava bucket. "+(row.get("cookTicks").getAsInt()/20)+" seconds per batch.";
                if(station.equals("fermenter"))effect+=" Collect the empty milk bucket from the input slot; lava fuel returns its bucket normally.";
                entries.add(new Entry(id,row.get("name").getAsString(),worlds.getFirst(),station,product.material(),product.model(),product.grade(),product.lore(),List.copyOf(inputs),effect));
                productionWorlds.put(id,List.copyOf(worlds));
            }
            return new RegionalCookbook(entries,productionWorlds);
        }catch(Exception failure){
            plugin.getLogger().warning("Regional Cookbook unavailable: "+failure.getClass().getSimpleName());
            return new RegionalCookbook(List.of());
        }
    }

    private RegionalCookbook(List<Entry> rows){this(rows,Map.of());}
    private RegionalCookbook(List<Entry> rows,Map<String,List<String>> worlds){
        entries=rows.stream().collect(Collectors.toMap(Entry::id,row->row,(a,b)->{
            throw new IllegalArgumentException("Duplicate recipe "+a.id());
        },java.util.LinkedHashMap::new));
        productionWorlds=Map.copyOf(worlds);
    }

    boolean available(){return !entries.isEmpty();}
    List<Entry> region(String region){return entries.values().stream().filter(entry->productionWorlds.getOrDefault(entry.id(),List.of(entry.region())).contains(region)||region.equals("kaitain")&&entry.id().equals("sea_salt"))
        .map(entry->entry.region().equals(region)?entry:new Entry(entry.id(),entry.name(),region,entry.station(),entry.material(),entry.model(),entry.grade(),entry.lore(),entry.inputs(),entry.effect())).toList();}
    Entry entry(String id){return entries.get(id);}
    static String operation(String station){
        return switch(station){
            case "craft"->"Crafting table";
            case "smoker"->"Smoker";
            case "furnace"->"Furnace";
            case "mill"->"Flour Mill";
            case "fermenter"->"Fermenter";
            case "forage"->"Natural oak or birch leaf decay";
            case "milk"->"Milk an adult mooshroom";
            case "harvest"->"Harvest in its native region";
            default->throw new IllegalArgumentException("Unknown station "+station);
        };
    }
}
