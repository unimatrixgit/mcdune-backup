package com.dunerealms.gui;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

final class RegionalCookbook {
    static final Map<String,String> REGIONS=Map.of(
        "arrakis","Arrakis","caladan","Caladan","kaitain","Kaitain",
        "giedi_prime","Giedi Prime","sigma_draconis_iv","Sigma Draconis IV","salusa_secundus","Salusa Secundus");
    static final List<String> REGION_ORDER=List.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv","salusa_secundus");
    private static final List<String> ROMAN=List.of("0","I","II","III","IV","V","VI","VII","VIII","IX","X","XI","XII","XIII","XIV");

    record Ingredient(String id,int amount){}
    record Entry(String id,String name,String region,String station,Material material,NamespacedKey model,
                 String grade,String lore,List<Ingredient> inputs,String effect){}
    private final Map<String,Entry> entries;
    private final Map<String,List<String>> productionWorlds;
    private final Map<String,Integer> rawHydration;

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
                if (row.has("haste")) {
                    var haste = row.getAsJsonObject("haste");
                    effect += " Haste " + ROMAN.get(haste.get("level").getAsInt()) + " for " + haste.get("seconds").getAsInt() + " seconds on all worlds.";
                }
                var worlds=new ArrayList<String>();
                if(row.has("productionWorlds"))row.getAsJsonArray("productionWorlds").forEach(world->worlds.add(world.getAsString()));
                else worlds.add(row.get("world").getAsString());
                productionWorlds.put(id,List.copyOf(worlds));
                if(worlds.size()>1)effect=(effect.isBlank()?"":effect+" · ")+"Available on "+worlds.stream().map(REGIONS::get).collect(Collectors.joining(", "))+".";
                if(row.get("amount").getAsInt()>1)effect=(effect.isBlank()?"":effect+" · ")+"Yield: "+row.get("amount").getAsInt()+".";
                if (id.equals("sea_salt")) effect = "Mine a coastal salt deposit on Caladan or Kaitain: 9 salt.";
                if(id.equals("flour_mill"))effect+=" Uses a Machine Connector. Hay milling is Caladan-only.";
                if(id.equals("fermenter"))effect+=" Uses native furnace fuels.";
                if(id.equals("white_grapes")||id.equals("red_grapes"))
                    effect+=" Plant on hydrated farmland. Pick ripe grapes by hand and leave the vine to regrow.";
                else if(id.equals("tomato"))effect+=" Plant on hydrated farmland with room for a second block.";
                else if(id.equals("witloof"))effect+=" Sow on Caladan farmland. The Ixian Farm Harvester can replant it.";
                else if(id.equals("brussels_sprouts"))effect+=" Sow on Caladan or Kaitain farmland. The Ixian Farm Harvester can replant it.";
                else if(id.equals("venison_cuts"))effect=" Hunt the reindeer herds of the Ordos tundra on Sigma Draconis IV.";
                else if(row.get("station").getAsString().equals("crop"))effect += row.has("notes")
                    ? " " + row.get("notes").getAsString() : " Plant its seeds on farmland.";
                if(id.endsWith("_seeds") && !row.has("localIngredients"))effect+=" Also found in local structure chests.";
                if(id.equals("cheese_ager"))effect+=" Uses native furnace fuels.";
                if(id.equals("wine_aging_barrel")||id.equals("champenoise_barrel"))effect+=" Uses native furnace fuels.";
                if (id.equals("kaitain_honey")) effect = "Use an empty glass bottle on a full beehive or bee nest on Kaitain.";
                if (id.equals("hazelnuts")) effect = "Plant hazelnuts on oak logs on Caladan. Ripe pods yield 3.";
                if (id.equals("sandtrout_meat")) effect = "Dropped by genuine sandtrout on Arrakis.";
                if (row.get("station").getAsString().equals("fish")) effect = "An ocean fishing catch on Caladan and Kaitain.";
                if (id.equals("coffee_beans")) effect = "Grows on cherry logs and drops from decaying cherry leaves on Caladan and Kaitain.";
                if (id.equals("coffee_brewer")) effect += " Sneak-use with leaves or furnace fuel to power it.";
                entries.add(new Entry(id,row.get("name").getAsString(),
                    row.get("world").getAsString(),id.equals("strawberries")?"strawberry_harvest":id.equals("kaitain_honey")?"honey_harvest":id.equals("polluted_milk")?"mutated_cow_milk":id.equals("ashcap_mushroom")?"ashcap_crop":row.get("station").getAsString(),
                    Material.valueOf(row.get("material").getAsString().toUpperCase(Locale.ROOT)),
                    NamespacedKey.fromString(row.get("model").getAsString()),
                    row.get("quality").getAsString().replace('_',' ').toUpperCase(Locale.ROOT)+" · MK "+ROMAN.get(row.get("mark").getAsInt()),
                    String.join(" ",lore),List.copyOf(input),effect));
            }
            if(document.has("additionalRecipes"))for(var value:document.getAsJsonArray("additionalRecipes")){
                var row=value.getAsJsonObject();String output=row.get("output").getAsString();
                var product=entries.stream().filter(entry->entry.id().equals(output)).findFirst()
                    .orElseGet(() -> vanillaWorkshopOutput(output));
                var worlds=new ArrayList<String>();row.getAsJsonArray("worlds").forEach(world->worlds.add(world.getAsString()));
                var inputs=new ArrayList<Ingredient>();for(var input:row.getAsJsonArray("inputs")){
                    var item=input.getAsJsonObject();inputs.add(new Ingredient(item.get("id").getAsString(),item.get("amount").getAsInt()));
                }
                String id=row.get("id").getAsString(),station=row.get("station").getAsString();
                String effect="Yield: "+row.get("amount").getAsInt()+" "+product.name()+". Available on "+worlds.stream().map(REGIONS::get).collect(Collectors.joining(", "))+".";
                if(row.has("cookTicks"))effect+=" "+(Math.ceil(row.get("cookTicks").getAsInt()/(row.has("machine")?4.0:1.0))/20)+" seconds of active cooking.";
                if(row.has("notes"))effect+=" "+row.get("notes").getAsString().replace("on BatBox power","with a powered Machine Connector");
                else if(row.has("machine"))effect+=" Requires a powered Machine Connector.";
                else if(!station.equals("craft"))effect+=" Fuel: native furnace fuels.";
                if(id.equals("fermenter_cheese"))effect+=" Collect the empty milk bucket from the input slot.";
                boolean mainRoute=product.station().equals("ager")||product.station().equals("ferment");
                if(mainRoute&&!product.effect().isBlank())effect=product.effect()+" "+effect;
                var entry=new Entry(mainRoute?output:id,mainRoute?product.name():row.get("name").getAsString(),
                    worlds.getFirst(),station,product.material(),product.model(),product.grade(),product.lore(),List.copyOf(inputs),effect);
                if(mainRoute)entries.set(entries.indexOf(product),entry);else entries.add(entry);
                productionWorlds.put(entry.id(),List.copyOf(worlds));
            }
            if (document.has("machineRecipes")) for (var element : document.getAsJsonArray("machineRecipes")) {
                var row = element.getAsJsonObject();
                String id = row.get("id").getAsString();
                var worlds = new ArrayList<String>();
                row.getAsJsonArray("worlds").forEach(world -> worlds.add(world.getAsString()));
                var grid = new ArrayList<Ingredient>();
                row.getAsJsonArray("grid").forEach(cell -> grid.add(new Ingredient(
                    cell.isJsonNull() ? "minecraft:air" : cell.getAsString(), 1)));
                if (grid.size() != 9 || worlds.isEmpty()) throw new IllegalArgumentException("Invalid machine recipe " + id);
                boolean acquisition = row.has("acquisition") && row.get("acquisition").getAsBoolean();
                productionWorlds.put(id, List.copyOf(worlds));
                entries.add(new Entry(id, row.get("name").getAsString(), worlds.getFirst(), acquisition ? "harvest" : "machine_craft",
                    Material.valueOf(row.get("material").getAsString().toUpperCase(Locale.ROOT)), row.has("model") ? NamespacedKey.fromString(row.get("model").getAsString()) : null,
                    "Workshops & Tools", row.get("notes").getAsString(), acquisition ? List.of() : List.copyOf(grid),
                    acquisition ? "" : row.has("shapeless") && row.get("shapeless").getAsBoolean()
                        ? "Arrange the ingredients in any order." : "Arrange the ingredients exactly as shown."));
            }
            var rawHydration=new java.util.HashMap<String,Integer>();
            var raw=document.getAsJsonObject("thirst").getAsJsonObject("rawFoodRestore");
            if(raw!=null)raw.entrySet().forEach(food->rawHydration.put(food.getKey(),food.getValue().getAsInt()));
            return new RegionalCookbook(entries,productionWorlds,rawHydration);
        }catch(Exception failure){
            plugin.getLogger().warning("Regional Cookbook unavailable: "+failure.getClass().getSimpleName());
            return new RegionalCookbook(List.of());
        }
    }

    private RegionalCookbook(List<Entry> rows){this(rows,Map.of(),Map.of());}
    private RegionalCookbook(List<Entry> rows,Map<String,List<String>> worlds,Map<String,Integer> raw){
        entries=rows.stream().collect(Collectors.toMap(Entry::id,row->row,(a,b)->{
            throw new IllegalArgumentException("Duplicate recipe "+a.id());
        },java.util.LinkedHashMap::new));
        productionWorlds=Map.copyOf(worlds);
        rawHydration=Map.copyOf(raw);
    }

    boolean available(){return !entries.isEmpty();}
    List<Entry> region(String region){return entries.values().stream().filter(entry->productionWorlds.getOrDefault(entry.id(),List.of(entry.region())).contains(region)||region.equals("kaitain")&&entry.id().equals("sea_salt"))
        .map(entry->entry.region().equals(region)?entry:new Entry(entry.id(),entry.name(),region,entry.station(),entry.material(),entry.model(),entry.grade(),entry.lore(),entry.inputs(),entry.effect())).toList();}
    static boolean cheese(Entry entry){
        return entry.id().equals("cheese")||entry.id().equals("fermenter_cheese")
            ||entry.station().equals("ager")||entry.id().equals("cheese_ager")||entry.id().endsWith("_curd");
    }
    static boolean workshop(Entry entry) {
        return entry.station().equals("machine_craft") || entry.id().equals("coffee_brewer")
            || Set.of("flour_mill", "fermenter", "cheese_ager", "wine_aging_barrel", "champenoise_barrel").contains(entry.id());
    }
    int rawHydration(String id){return rawHydration.getOrDefault(id,0);}
    Entry entry(String id){return entries.get(id);}
    private static Entry vanillaWorkshopOutput(String output) {
        if (!output.startsWith("minecraft:")) throw new IllegalArgumentException("Unknown workshop output " + output);
        Material material=Material.valueOf(output.substring("minecraft:".length()).toUpperCase(Locale.ROOT));
        String name=material==Material.POTION?"Water Bottle":material.name().toLowerCase(Locale.ROOT).replace('_',' ');
        return new Entry(output,name,"", "craft",material,null,"","",List.of(),"");
    }

    static String operation(String station){
        return switch(station){
            case "craft","machine_craft"->"Crafting table";
            case "brew"->"Coffee Brewer";
            case "fish"->"Ocean fishing";
            case "smoker"->"Smoker";
            case "furnace"->"Furnace";
            case "dough"->"Dough Maker";
            case "blast"->"Blast Furnace";
            case "mill"->"Macerator";
            case "fermenter"->"Extractor";
            case "ager"->"Cheese Ager";
            case "wine_ager"->"Wine Aging Barrel";
            case "sparkling_ager"->"Champenoise Barrel";
            case "crop"->"Plant on farmland";
            case "honey_harvest"->"Full beehive or bee nest";
            case "strawberry_harvest"->"Mature strawberry bush";
            case "forage"->"Natural oak or birch leaf decay";
            case "milk"->"Milk an adult mooshroom";
            case "mutated_cow_milk"->"Milk an adult mutated cow";
            case "ashcap_crop"->"Plant spores on mycelium or coarse dirt";
            case "harvest"->"Harvest in its native region";
            default->throw new IllegalArgumentException("Unknown station "+station);
        };
    }
}
