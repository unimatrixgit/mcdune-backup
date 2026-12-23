package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Crafter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class RegionalFoodStations implements Listener {
    private static final Set<String> WORLDS=Set.of("arrakis","caladan","giedi_prime","kaitain","sigma_draconis_iv","salusa_secundus");
    static final String KAITAIN_HONEY = "kaitain_honey";
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final NamespacedKey LEGACY=new NamespacedKey("dunerealms","item");
    private final Map<NamespacedKey,Production> productions = new HashMap<>();
    private final Set<NamespacedKey> kaitainSugarRecipes = new HashSet<>();
    private final Plugin plugin;

    enum Station { CRAFTING, FURNACE, SMOKER, BLAST }

    /** Plain vanilla ingredient for a crafting grid. A material-only choice also accepts custom items of that material
     *  (a flour sack, a yeast, a sausage...), so vanilla can pick the wrong recipe and this plugin then blanks the result.
     *  Matching the unmodified stack keeps custom items out of plain slots at the first, native match. */
    static RecipeChoice plainCraft(Material material) {
        var stack=new ItemStack(material);
        if(material==Material.POTION)stack.editMeta(org.bukkit.inventory.meta.PotionMeta.class,
            meta->meta.setBasePotionType(org.bukkit.potion.PotionType.WATER));
        return new RecipeChoice.ExactChoice(stack);
    }

    static boolean kaitainHoney(ItemStack item) {
        if (item == null || item.getType() != Material.HONEY_BOTTLE || !item.hasItemMeta()) return false;
        var data = item.getItemMeta().getPersistentDataContainer();
        return KAITAIN_HONEY.equals(data.get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING))
            && "kaitain".equals(data.get(ItemOrigin.WORLD, PersistentDataType.STRING))
            && !data.has(PREVIEW);
    }

    record Ingredient(RecipeChoice choice, String itemId, String origin, boolean sugarOrHoney) {
        Ingredient(RecipeChoice choice, String itemId, String origin) {
            this(choice, itemId, origin, false);
        }

        boolean matches(ItemStack item) {
            if (item == null || item.isEmpty() || !choice.test(item)) return false;
            var data=item.getItemMeta().getPersistentDataContainer();
            String actual=data.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING);
            if (data.has(PREVIEW)) return false;
            if (sugarOrHoney && item.getType() == Material.HONEY_BOTTLE) return kaitainHoney(item);
            if ("light_spice".equals(itemId) && !ExchangeInventory.saleSpice(item,"light")) return false;
            if ("spice".equals(itemId)&&!ExchangeInventory.rawSpice(item))return false;
            if (itemId == null) {
                if (actual != null || data.has(LEGACY) || item.getType()==Material.POTION&&!RegionalCooking.plainWater(item)) return false;
            } else if (!itemId.equals(actual) && !itemId.equals(data.get(LEGACY,PersistentDataType.STRING))) return false;
            return origin == null || origin.equals(data.get(ItemOrigin.WORLD,PersistentDataType.STRING));
        }
    }

    record Production(NamespacedKey key, String world, Station station, List<Ingredient> ingredients,
                      ItemStack result, int cookTicks) {
        Production {
            ingredients=List.copyOf(ingredients);
            if (!WORLDS.contains(world) || ingredients.isEmpty() || ingredients.size() > 9
                || station != Station.CRAFTING && (ingredients.size() != 1 || cookTicks <= 0))
                throw new IllegalArgumentException("Invalid regional recipe "+key);
        }
    }

    RegionalFoodStations(Plugin plugin, String serverKey, List<Production> rows) throws ReflectiveOperationException {
        this.plugin=plugin;
        String local=serverKey.replace('-','_');
        RegionalCraftRemainders remainders=null;
        for (Production row : rows) {
            if (FoodWorkshops.directMaceration(row.key())) continue;
            if (!local.equals(row.world()) && !(local.equals("kaitain") && row.world().equals("salusa_secundus"))) continue;
            if (productions.putIfAbsent(row.key(),row)!=null || Bukkit.getRecipe(row.key())!=null)
                throw new IllegalStateException("Duplicate regional recipe "+row.key());
            if (!Bukkit.addRecipe(recipe(row))) throw new IllegalStateException("Could not register "+row.key());
            if(row.station()==Station.CRAFTING && (RegionalCraftRemainders.filledGlass(row.result().getType())
                ||row.ingredients().stream().anyMatch(ingredient->ingredient.sugarOrHoney()
                    ||RegionalCraftRemainders.container(ingredient.choice().getItemStack().getType())!=null))){
                if(remainders==null)remainders=new RegionalCraftRemainders();
                remainders.install(row.key(),row.result());
            }
        }
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    void registerAsphaltTar(RegionalCooking cooking) throws ReflectiveOperationException {
        var key = new NamespacedKey("dunerealms","macerator_asphalt");
        var recipe = productions.get(key);
        if (recipe != null) new RegionalCraftRemainders().install(key,recipe.result(),cooking.item("tar"));
    }

    void addKaitainSugarRecipes(RegionalCooking cooking) throws ReflectiveOperationException {
        var honey = new RecipeChoice.ExactChoice(cooking.ingredientVariants(KAITAIN_HONEY));
        var remainders = new RegionalCraftRemainders();

        // These alternatives require at least one honey. Plain sugar grids keep their original native recipe.
        for (String id : List.of("pumpkin_pie", "fermented_spider_eye")) {
            if (!(Bukkit.getRecipe(NamespacedKey.minecraft(id)) instanceof ShapelessRecipe original)) continue;
            var choices = original.getChoiceList();
            if (choices.stream().filter(RegionalFoodStations::sugarSlot).count() != 1) continue;
            var alternative = new ShapelessRecipe(honeyRecipeKey(id), original.getResult());
            for (var choice : choices)
                alternative.addIngredient(sugarSlot(choice) ? honey : plainVanillaChoice(cooking, choice));
            registerHoneyRecipe(alternative, remainders);
        }

        if (!(Bukkit.getRecipe(NamespacedKey.minecraft("cake")) instanceof ShapedRecipe original)) return;
        var shape = original.getShape().clone();
        var choices = original.getChoiceMap();
        if (shape.length != 3 || shape[1].length() != 3
            || !sugarSlot(choices.get(shape[1].charAt(0))) || !sugarSlot(choices.get(shape[1].charAt(2)))) return;
        String originalGrid = String.join("", shape);
        if (originalGrid.chars().filter(symbol -> sugarSlot(choices.get((char) symbol))).count() != 2) return;
        char firstHoney = '#';
        while (choices.containsKey(firstHoney)) firstHoney++;
        shape[1] = firstHoney + shape[1].substring(1);
        var alternative = new ShapedRecipe(honeyRecipeKey("cake"), original.getResult()).shape(shape);
        alternative.setIngredient(firstHoney, honey);
        String newGrid = String.join("", shape);
        for (var entry : choices.entrySet()) {
            if (entry.getValue() == null || newGrid.indexOf(entry.getKey()) < 0) continue;
            var choice = sugarSlot(entry.getValue()) ? cooking.craftIngredient(Material.SUGAR, null, "kaitain").choice()
                : plainVanillaChoice(cooking, entry.getValue());
            alternative.setIngredient(entry.getKey(), choice);
        }
        // Vanilla shaped matching mirrors the grid, so either side can supply the required honey.
        registerHoneyRecipe(alternative, remainders);
    }

    private void registerHoneyRecipe(Recipe recipe, RegionalCraftRemainders remainders) throws ReflectiveOperationException {
        var key = ((Keyed) recipe).getKey();
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Could not register " + key);
        remainders.install(key, recipe.getResult());
        kaitainSugarRecipes.add(key);
    }

    private static NamespacedKey honeyRecipeKey(String id) {
        return new NamespacedKey("dunerealms", "kaitain_honey_sugar_" + id);
    }

    private static boolean sugarSlot(RecipeChoice choice) {
        return choice instanceof RecipeChoice.MaterialChoice materials
            && materials.getChoices().equals(List.of(Material.SUGAR));
    }

    private static RecipeChoice plainVanillaChoice(RegionalCooking cooking, RecipeChoice choice) {
        if (!(choice instanceof RecipeChoice.MaterialChoice materials)) return choice;
        var choices = new ArrayList<ItemStack>();
        for (Material material : materials.getChoices()) {
            var exact = (RecipeChoice.ExactChoice) cooking.craftIngredient(material, null, null).choice();
            choices.addAll(exact.getChoices());
        }
        return new RecipeChoice.ExactChoice(choices);
    }

    private boolean wrongHoneyWorld(Recipe recipe, World world) {
        return recipe instanceof Keyed keyed && kaitainSugarRecipes.contains(keyed.getKey())
            && (world == null || world.getEnvironment() != World.Environment.NORMAL || !"kaitain".equals(world.getName()));
    }

    static Recipe recipe(Production row) {
        if (row.station()==Station.CRAFTING) {
            var recipe=new ShapelessRecipe(row.key(),row.result());
            for (Ingredient ingredient : row.ingredients()) recipe.addIngredient(ingredient.choice());
            return recipe;
        }
        RecipeChoice choice=row.ingredients().getFirst().choice();
        return switch(row.station()){
            case FURNACE->new FurnaceRecipe(row.key(),row.result(),choice,0f,row.cookTicks());
            case BLAST->new org.bukkit.inventory.BlastingRecipe(row.key(),row.result(),choice,0f,row.cookTicks());
            default->new SmokingRecipe(row.key(),row.result(),choice,0f,row.cookTicks());
        };
    }

    static boolean permitted(Production row, World world, ItemStack[] matrix) {
        return world != null && world.getEnvironment()==World.Environment.NORMAL && (row.world().equals(world.getName()) || FoodWorkshops.maceratorRecipe(row.key()) && FoodWorkshops.WORLDS.contains(world.getName()))
            && matches(row.ingredients(),matrix);
    }

    static boolean matches(List<Ingredient> ingredients, ItemStack[] matrix) {
        var items=new ArrayList<ItemStack>();
        for (ItemStack item : matrix) if (item!=null&&!item.isEmpty()) items.add(item);
        return ingredients.size()==items.size() && match(ingredients,items,0,0);
    }

    private static boolean match(List<Ingredient> ingredients,List<ItemStack> items,int current,int assigned) {
        if (current==ingredients.size()) return true;
        for (int index=0;index<items.size();index++) {
            int bit=1<<index;
            if ((assigned&bit)==0 && ingredients.get(current).matches(items.get(index))
                && match(ingredients,items,current+1,assigned|bit)) return true;
        }
        return false;
    }

    private Production managed(Recipe recipe) {
        return recipe instanceof Keyed keyed ? productions.get(keyed.getKey()) : null;
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void prepare(PrepareItemCraftEvent event) {
        Production row=managed(event.getRecipe());
        var at=event.getInventory().getLocation();
        var world=at!=null ? at.getWorld() : event.getView().getPlayer().getWorld();
        if (wrongHoneyWorld(event.getRecipe(), world)) event.getInventory().setResult(null);
        if (row == null) return;
        if (!permitted(row,world,event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
            if (plugin!=null && plugin.getConfig().getBoolean("debug.recipes",false))
                plugin.getLogger().info("Recipe "+row.key().getKey()+" refused: "+why(row,world,event.getInventory().getMatrix()));
        }
    }

    /** Why a native recipe match was refused, for the optional debug.recipes log. */
    static String why(Production row, World world, ItemStack[] matrix) {
        if (world==null || world.getEnvironment()!=World.Environment.NORMAL || !(row.world().equals(world.getName()) || FoodWorkshops.maceratorRecipe(row.key()) && FoodWorkshops.WORLDS.contains(world.getName())))
            return "wrong world "+(world==null?"null":world.getName())+", recipe is for "+row.world();
        var items=new ArrayList<ItemStack>();
        for (ItemStack item : matrix) if (item!=null&&!item.isEmpty()) items.add(item);
        if (items.size()!=row.ingredients().size()) return "grid has "+items.size()+" items, recipe needs "+row.ingredients().size();
        var report=new StringBuilder();
        for (Ingredient need : row.ingredients()) {
            boolean any=items.stream().anyMatch(need::matches);
            if (!any) report.append("no item fits ").append(need.itemId()==null?"a plain vanilla ingredient":need.itemId()).append("; ");
        }
        return report.length()==0 ? "ingredients fit one by one but not together" : report.toString();
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void take(CraftItemEvent event) {
        Production row=managed(event.getRecipe());
        var at=event.getInventory().getLocation();
        var world=at!=null ? at.getWorld() : event.getWhoClicked().getWorld();
        if (wrongHoneyWorld(event.getRecipe(), world)
            || (row != null && !permitted(row,world,event.getInventory().getMatrix()))) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void automate(CrafterCraftEvent event) {
        Production row=managed(event.getRecipe());
        if (wrongHoneyWorld(event.getRecipe(), event.getBlock().getWorld())
            || (row!=null && (!(event.getBlock().getState() instanceof Crafter tile)
            || !permitted(row,event.getBlock().getWorld(),tile.getInventory().getContents())))) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void cook(BlockCookEvent event) {
        Production row=managed(event.getRecipe());
        if (row!=null && !permitted(row,event.getBlock().getWorld(),new ItemStack[]{event.getSource()})) event.setCancelled(true);
    }
}
