package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionType;

final class RegionalCooking {
    private static final Set<String> STATIONS=Set.of("craft","smoker","furnace","blast","harvest","forage","milk","crop","ager","ferment","brew","fish");
    private static final Set<String> SEAFOOD = Set.of("rock_lobster", "coastal_shrimp", "reef_oysters");
    private static final Map<String,Material> LEGACY=Map.of(
        "light_spice",Material.YELLOW_DYE,"spice",Material.ORANGE_DYE,"spice_paste",Material.SLIME_BALL,"spice_dough",Material.WHEAT,
        "spice_bread",Material.BREAD,"jerboa_raw_meat",Material.RABBIT,"jerboa_cooked_meat",Material.COOKED_RABBIT,
        "chukka_cooked_meat",Material.COOKED_CHICKEN,"chukka_egg",Material.EGG);
    private final Set<String> localIngredientRecipes = new java.util.HashSet<>();
    private final Map<String,Product> products=new LinkedHashMap<>();
    private final Map<String,ItemStack> prototypes=new LinkedHashMap<>();
    private final Map<String,ItemStack> originalPrototypes=new LinkedHashMap<>();
    private final Map<String,ItemStack> previousStyledPrototypes = new LinkedHashMap<>();
    private final ItemMetadataOverlay metadata;

    record Product(String id, String world, Material material, String model, String station,
                   int mark, int amount, String lore, RegionalFoodItem.Serving serving, List<Input> inputs) {}
    record Input(String id, int amount) {}
    private final Map<String,Map<String,List<ItemStack>>> hydrationVariants=new LinkedHashMap<>();

    private static volatile RegionalCooking current;

    /** A fresh regional item for other plugins' machines, or null when this server does not define it. */
    static ItemStack create(String id,String origin){
        var cooking=current;
        return cooking==null||!cooking.prototypes.containsKey(id)?null:cooking.item(id,origin);
    }

    static void start(Plugin plugin,ItemMetadataOverlay metadata,SurvivalFoodRecipes engine) throws ReflectiveOperationException {
        var cooking=new RegionalCooking(plugin,metadata,engine);
        current=cooking;
        String server=plugin.getConfig().getString("native.server-key",
            plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName());
        var recipes=new ArrayList<>(cooking.recipes());
        recipes.addAll(FoodWorkshops.additionalRecipes(plugin,cooking,server));
        var stations = new RegionalFoodStations(plugin,server,recipes);
        stations.registerAsphaltTar(cooking);
        if ("kaitain".equals(server) && cooking.product(RegionalFoodStations.KAITAIN_HONEY) != null)
            stations.addKaitainSugarRecipes(cooking);
        FoodWorkshops.start(plugin,cooking,server);
        ExtraFuels.start(plugin);
        LavaHarvester.start(plugin,cooking);
        new RegionalFoodAcquisition(plugin,cooking);
        new KaitainHoney(plugin,cooking);
        HazelnutPods.start(plugin,cooking,server);
        CoffeeBrewing.start(plugin,cooking,server);
        RegionalCrops.start(plugin,cooking);
        OrdosDeer.start(plugin,cooking);
        SeaSaltHarvest.start(plugin,cooking,server);
        FoodRecipeGuard.start(plugin);
        plugin.getLogger().info("Regional Cooking & Baking recipes and products ready");
    }

    static int hydrationRestoration(ItemStack item){
        if(item==null||item.getAmount()<1||!item.hasItemMeta())return 0;
        String id=item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID,
            org.bukkit.persistence.PersistentDataType.STRING);
        if(id==null)return 0;
        var cooking=current;
        if(cooking==null)return 0;
        var product=cooking.product(id);
        if(product==null||product.serving()==null)return 0;
        int amount=foodHydration(id,product.serving().hydration());
        if(amount<=0)return 0;
        String origin=item.getItemMeta().getPersistentDataContainer().getOrDefault(ItemOrigin.WORLD,
            PersistentDataType.STRING,product.world());
        if(ItemOrigin.label(origin)==null)return 0;
        // Consume events run on the server thread. Compare the full item for its production world.
        var variants=cooking.hydrationVariants.computeIfAbsent(id,key->new LinkedHashMap<>())
            .computeIfAbsent(origin,world->cooking.ingredientVariants(id,world));
        return variants.stream().anyMatch(prototype->prototype.isSimilar(item))?amount:0;
    }

    // Consumption only. Keep old stacks and exact crafting inputs compatible.
    static int foodHydration(String id,int configured){
        if(configured>0)return configured;
        return switch(id){
            case "beef_stock","red_mushroom_broth","brown_mushroom_broth","ordos_salmon_potato_chowder",
                 "ordos_oyster_cabbage_soup","ordos_cullen_skink","spice_shrimp_broth","spice_trout_broth",
                 "spice_roggevleugel_broth" -> 14;
            case "venison_stew","hutsepot","ham_sauerkraut_pot","house_menu_smoky_salmon_oyster_pot" -> 9;
            case "strawberries","scottish_turnip","braised_witloof","roasted_pumpkin","nutrient_gel",
                 "house_menu_pickled_sootroot_ribbons","house_menu_pickled_cabbage_hearts",
                 "house_menu_strawberry_whey_jelly","house_menu_eiswein_snow_ice" -> 4;
            case "garden_salad","winter_root_salad","caladan_garden_salad","liege_salad","witloof_apple_salad",
                 "house_menu_apple_and_beet_slaw","house_menu_apple_sprout_slaw","house_menu_vineyard_tomato_salad",
                 "house_menu_rabbit_and_beet_salad","house_menu_frost_garden_slaw","house_menu_strawberry_leaf_salad",
                 "house_menu_date_palm_slaw" -> 6;
            case "caladan_beef_stew_fries","caladan_beef_stew_mash","ordos_venison_stovies","mutton_neep_stovies",
                 "house_menu_ashcap_lettuce_cups","house_menu_bratwurst_lettuce_boats","giedi_hoglin_lettuce_parcels",
                 "giedi_zombie_lettuce_wraps","beef_and_lettuce_rolls","strawberry_custard","sootroot_custard",
                 "house_menu_riesling_poached_oysters","house_menu_oysters_in_pinot_grigio","caladan_baked_oysters" -> 3;
            default -> 0;
        };
    }

    private RegionalCooking(Plugin plugin,ItemMetadataOverlay metadata,SurvivalFoodRecipes engine) throws ReflectiveOperationException {
        this.metadata=metadata;
        var stream=plugin.getResource("regional-cooking.json");
        if(stream==null)throw new IllegalStateException("Missing cooking catalogue");
        JsonObject doc=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
        if(doc.get("schema").getAsInt()!=1)throw new IllegalArgumentException("Invalid cooking catalogue");
        for(var element:doc.getAsJsonArray("items")){
            var definition = element.getAsJsonObject();
            Product row=FoodWorkshops.localProduct(plugin,parse(definition),definition);
            if (definition.has("localIngredients") && definition.get("localIngredients").getAsBoolean())
                localIngredientRecipes.add(row.id());
            if(products.putIfAbsent(row.id(),row)!=null)throw new IllegalArgumentException("Duplicate regional product "+row.id());
            ItemStack prototype = definition.has("nativePrototype") && definition.get("nativePrototype").getAsBoolean()
                ? nativePrototype(definition, row) : engine.nativeItem(row.id());
            ItemStack item=RegionalFoodItem.output(prototype,row.id(),row.material(),row.model(),row.world(),
                row.mark(),row.amount(),row.lore(),row.serving(),metadata);
            if (definition.has("previousDisplayName")) {
                ItemStack previous = item.clone();
                if (definition.has("nativePrototype") && definition.get("nativePrototype").getAsBoolean()) {
                    previous.editMeta(meta -> meta.displayName(Component.text(text(definition, "previousDisplayName"))));
                }
                originalPrototypes.put(row.id(), previous);
                previousStyledPrototypes.put(row.id(), RegionalFoodItem.styled(previous, row.lore(), row.serving()));
                item.editMeta(meta -> meta.displayName(Component.text(text(definition, "name"))));
            } else {
                originalPrototypes.put(row.id(), item);
            }
            prototypes.put(row.id(),RegionalFoodItem.styled(item,row.lore(),row.serving()));
        }
    }

    private static ItemStack nativePrototype(JsonObject definition, Product row) {
        var prototype = new ItemStack(row.material());
        prototype.editMeta(meta -> {
            meta.displayName(Component.text(text(definition, "name")));
            // The regional ingredient and crop matchers also check the existing item identity key.
            meta.getPersistentDataContainer().set(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING, row.id());
        });
        return prototype;
    }

    private static Product parse(JsonObject row) {
        String id=text(row,"id"),world=text(row,"world"),station=text(row,"station"),kind=text(row,"kind"),model=text(row,"model");
        int mark=row.get("mark").getAsInt(),amount=row.get("amount").getAsInt();
        var material=Material.valueOf(text(row,"material").toUpperCase(Locale.ROOT));
        boolean localArtwork = row.has("localIngredients") && row.get("localIngredients").getAsBoolean()
            && row.has("nativePrototype") && row.get("nativePrototype").getAsBoolean()
            && model.matches("dunerealms:cooking/[a-z_]+");
        boolean validModel=Set.of("tin_ore","raw_tin","tin_ingot","tin_dust").contains(id) && kind.equals("resource") && model.equals("dunerealms:tin/"+id)
            || localArtwork || model.equals("dunerealms:cooking/"+id)
            || (id.endsWith("_must")||id.endsWith("_base")||id.endsWith("_tirage"))&&kind.equals("resource")&&model.equals("dunerealms:cooking/wine_must")
            ||kind.equals("wine")&&(id.endsWith("_cellared")||id.endsWith("_reserve"))
                &&model.equals("dunerealms:cooking/"+id.substring(0,id.lastIndexOf('_')))
            ||id.endsWith("_curd")&&kind.equals("resource")&&model.equals("dunerealms:cooking/aging_curds");
        if(!id.matches("[a-z_]+")||!STATIONS.contains(station)||!validModel
            ||mark<3||mark>14||!CraftingGrades.quality(mark).equals(text(row,"quality")))throw new IllegalArgumentException("Invalid product "+id);
        var alcohol=row.getAsJsonObject("alcohol");
        int hydration=row.get("hydration").getAsInt();
        if(alcohol!=null){
            int strength=switch(kind){case "beer"->1;case "wine"->2;case "liqueur"->3;case "vodka"->4;default->0;};
            int chance=switch(strength){case 1->10;case 2->20;case 3->25;case 4->35;default->0;};
            if(strength==0||strength!=alcohol.get("strength").getAsInt()
                ||chance!=Math.round(alcohol.get("chance").getAsFloat()*100)||hydration<1||hydration>22)
                throw new IllegalArgumentException("Invalid alcoholic serving: "+id);
            if(row.has("cellarAgeTier")){
                int permitted=switch(text(row,"cellarAgeTier")){case "young"->5;case "cellared"->12;case "reserve"->22;default->0;};
                if(!kind.equals("wine")||!station.equals("ager")||hydration!=permitted)
                    throw new IllegalArgumentException("Invalid cellar hydration: "+id);
            }
        }
        var serving=kind.equals("resource") ? null : new RegionalFoodItem.Serving(
            row.get("nutrition").getAsInt(),row.get("saturation").getAsFloat(),kind.equals("drink")||alcohol!=null,
            hydration,alcohol==null?0:Math.round(alcohol.get("chance").getAsFloat()*100),
            alcohol==null?0:alcohol.get("nauseaSeconds").getAsInt());
        var inputs=new ArrayList<Input>();
        for(var entry:row.getAsJsonArray("inputs")){
            var input=entry.getAsJsonObject();
            inputs.add(new Input(text(input,"id"),input.get("amount").getAsInt()));
        }
        var lore=new ArrayList<String>();row.getAsJsonArray("lore").forEach(line->lore.add(line.getAsString()));
        return new Product(id,world,material,model.substring("dunerealms:".length()),station,mark,amount,String.join(" ",lore),serving,List.copyOf(inputs));
    }

    private static String text(JsonObject row,String field){return row.get(field).getAsString();}

    List<Product> brews() {
        return products.values().stream().filter(product -> product.station().equals("brew")).toList();
    }

    Product product(String id){return products.get(id);}
    ItemStack item(String id){return prototypes.get(id).clone();}
    ItemStack item(String id,String origin){
        ItemStack result = withOrigin(item(id),origin);
        return SEAFOOD.contains(id) && "caladan".equals(origin) ? premiumSeafood(result) : result;
    }

    private ItemStack premiumSeafood(ItemStack result) {
        result.editMeta(meta -> {
            var data = meta.getPersistentDataContainer();
            String id = data.get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
            meta.setItemModel(new NamespacedKey("dunerealms", "cooking/" + id + "_caladan_premium"));
            data.set(ItemMetadataOverlay.MARK, PersistentDataType.STRING, "6");
            data.set(ItemMetadataOverlay.QUALITY, PersistentDataType.STRING, CraftingGrades.quality(6));
            data.set(ItemMetadataOverlay.CLASS, PersistentDataType.STRING, "consumable");
        });
        result.setData(DataComponentTypes.FOOD, FoodProperties.food()
            .nutrition(3).saturation(4).canAlwaysEat(true));
        result.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(1.6f));
        metadata.stamp(result);
        return result;
    }

    private ItemStack withOrigin(ItemStack result,String origin){
        result.editMeta(meta->meta.getPersistentDataContainer().remove(ItemOrigin.WORLD));
        if ("arrakis".equals(origin)) result.editMeta(meta -> {
            String id = meta.getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID, PersistentDataType.STRING);
            if ("cabbage".equals(id) || "cabbage_seeds".equals(id)) {
                meta.setItemModel(new NamespacedKey("dunerealms","cooking/" + ("cabbage".equals(id) ? "desert_salad" : "desert_salad_seeds")));
                meta.displayName(Component.text("cabbage".equals(id) ? "Desert Salad" : "Desert Salad Seeds"));
            }
        });
        ItemOrigin.created(result,origin);
        metadata.stamp(result);
        return result;
    }

    List<ItemStack> ingredientVariants(String id) {
        if (SEAFOOD.contains(id)) {
            var varieties = new ArrayList<>(ingredientVariants(id,"caladan"));
            varieties.addAll(ingredientVariants(id,"kaitain"));
            if (id.equals("reef_oysters")) varieties.addAll(ingredientVariants(id,"sigma_draconis_iv"));
            return varieties;
        }
        return ingredientVariants(id,product(id).world());
    }

    List<ItemStack> ingredientVariants(String id,String origin) {
        boolean local=product(id).world().equals(origin);
        ItemStack current=local?item(id).asOne():withOrigin(item(id),origin).asOne();
        ItemStack original=originalPrototypes.get(id).asOne();
        if(!local)original=withOrigin(original,origin);
        var serving=product(id).serving();
        var variants=new ArrayList<ItemStack>(List.of(current,original));
        var previous = previousStyledPrototypes.get(id);
        if (previous != null) {
            var previousAtOrigin = local ? previous.asOne() : withOrigin(previous.asOne(), origin);
            variants.add(previousAtOrigin);
        }
        if (SEAFOOD.contains(id) && "caladan".equals(origin)) variants.add(premiumSeafood(current.clone()));
        if(serving!=null&&serving.intoxicationChance()>0){
            ItemStack older=original.clone();
            older.editMeta(meta->meta.getPersistentDataContainer().remove(RegionalFoodItem.THIRST));
            variants.add(older);
        }
        if(serving!=null&&!(serving.drink()||serving.hydration()>0))
            // Food made before everything could be eaten at full hunger carries the old component; it must still match recipes.
            for(ItemStack variant:new ArrayList<>(variants)){
                ItemStack before=variant.clone();
                before.setData(io.papermc.paper.datacomponent.DataComponentTypes.FOOD,io.papermc.paper.datacomponent.item.FoodProperties.food()
                    .nutrition(serving.nutrition()).saturation(serving.saturation()).canAlwaysEat(false));
                variants.add(before);
            }
        return variants;
    }

    private RecipeChoice.ExactChoice plainIngredient(Material material) {
        var plain = RegionalFoodStations.plainCraft(material).getItemStack();
        var variants = new LinkedHashSet<ItemStack>();
        variants.add(plain);
        var stamped = plain.clone();
        metadata.stamp(stamped);
        variants.add(stamped);
        for (String origin : PlanetItemArtwork.recipeOrigins()) {
            var sourced = plain.clone();
            ItemOrigin.created(sourced, origin);
            variants.add(sourced);
            var decorated = sourced.clone();
            metadata.stamp(decorated);
            variants.add(decorated);
        }
        return new RecipeChoice.ExactChoice(new ArrayList<>(variants));
    }

    RegionalFoodStations.Ingredient craftIngredient(Material material, String origin, String world) {
        var plain = plainIngredient(material);
        if (material != Material.SUGAR || !"kaitain".equals(world)
            || !products.containsKey(RegionalFoodStations.KAITAIN_HONEY))
            return new RegionalFoodStations.Ingredient(plain, null, origin);
        var choices = new LinkedHashSet<>(plain.getChoices());
        choices.addAll(ingredientVariants(RegionalFoodStations.KAITAIN_HONEY));
        return new RegionalFoodStations.Ingredient(new RecipeChoice.ExactChoice(new ArrayList<>(choices)), null, origin, true);
    }

    private List<RegionalFoodStations.Production> recipes() {
        var rows=new ArrayList<RegionalFoodStations.Production>();
        for(Product row:products.values()){
            RegionalFoodStations.Station station=switch(row.station()){
                case "craft"->RegionalFoodStations.Station.CRAFTING;
                case "smoker"->RegionalFoodStations.Station.SMOKER;
                case "furnace"->RegionalFoodStations.Station.FURNACE;
                case "blast"->RegionalFoodStations.Station.BLAST;
                default->null;
            };
            if(station==null)continue;
            var inputs=new ArrayList<RegionalFoodStations.Ingredient>();
            for(Input input:row.inputs()){
                if(input.amount()<1||input.amount()>9)throw new IllegalArgumentException("Invalid ingredient count in "+row.id());
                String id=input.id(),origin=row.id().equals("spice_beer")&&id.equals("minecraft:wheat")?"caladan":null;
                RecipeChoice choice;
                if(id.startsWith("minecraft:")){
                    var material=Material.valueOf(id.substring("minecraft:".length()).toUpperCase(Locale.ROOT));
                    if (station == RegionalFoodStations.Station.CRAFTING) {
                        var ingredient = craftIngredient(material, origin, row.world());
                        for (int n = 0; n < input.amount(); n++) inputs.add(ingredient);
                        continue;
                    }
                    choice=new RecipeChoice.MaterialChoice(material);
                    id=null;
                }else if (localIngredientRecipes.contains(row.id()) && (id.equals("strawberries") || !RegionalCrops.origins(id).isEmpty())) {
                    origin = row.world();
                    choice = new RecipeChoice.ExactChoice(ingredientVariants(id, origin));
                }else if(id.equals("mooshroom_cuts")||id.equals("mooshroom_milk")){
                    origin=row.world().equals("sigma_draconis_iv")?"sigma_draconis_iv":"kaitain";
                    choice=new RecipeChoice.ExactChoice(ingredientVariants(id,origin));
                }else if(id.equals("hoglin_cuts"))choice=new RecipeChoice.ExactChoice(ingredientVariants(id,"giedi_prime_nether"));
                else if(id.equals("white_beet_vodka"))choice=new RecipeChoice.ExactChoice(
                    java.util.stream.Stream.of("sigma_draconis_iv","kaitain")
                        .flatMap(place->ingredientVariants("white_beet_vodka",place).stream()).toList());
                else if(id.equals("sea_salt"))choice=new RecipeChoice.ExactChoice(
                    java.util.stream.Stream.of("caladan","kaitain")
                        .flatMap(place->ingredientVariants("sea_salt",place).stream()).toList());
                else if(!RegionalCrops.origins(id).isEmpty()){
                    String crop=id;
                    choice=new RecipeChoice.ExactChoice(RegionalCrops.origins(crop).stream().sorted()
                        .flatMap(place->ingredientVariants(crop,place).stream()).toList());
                }else if(FoodWorkshops.portable(id))choice=new RecipeChoice.ExactChoice(FoodWorkshops.variants(this,id));
                else if(products.containsKey(id))choice=new RecipeChoice.ExactChoice(ingredientVariants(id));
                else if(LEGACY.containsKey(id))choice=new RecipeChoice.MaterialChoice(LEGACY.get(id));
                else throw new IllegalArgumentException("Unknown ingredient "+id);
                for(int n=0;n<input.amount();n++)inputs.add(new RegionalFoodStations.Ingredient(choice,id,origin));
            }
            rows.add(new RegionalFoodStations.Production(new NamespacedKey("dunerealms",row.id()),row.world(),station,inputs,item(row.id()),100));
        }
        return rows;
    }

    static boolean plainWater(ItemStack item){
        if(item==null||item.getType()!=Material.POTION||!(item.getItemMeta() instanceof PotionMeta potion))return false;
        var tags=potion.getPersistentDataContainer();
        return potion.getBasePotionType()==PotionType.WATER&&potion.getCustomEffects().isEmpty()
            &&!potion.hasItemModel()&&!potion.hasCustomName()
            &&!tags.has(RegionalFoodItem.ENGINE_ID)&&!tags.has(RegionalFoodItem.FOOD_ID)
            &&!tags.has(new NamespacedKey("dunerealms","item"))&&!tags.has(new NamespacedKey("dunerealms","preview_only"));
    }
}
