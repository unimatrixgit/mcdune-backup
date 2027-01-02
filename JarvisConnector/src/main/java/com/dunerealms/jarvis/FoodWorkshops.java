package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Furnace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Native furnace inventory, fuel, timing and saves; scoped food-machine recipes and skins. */
final class FoodWorkshops implements Listener {
    private static final Set<String> MACHINES=Set.of("flour_mill","dough_maker","fermenter","cheese_ager","wine_aging_barrel","champenoise_barrel");
    static final List<String> WORLDS=List.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv","salusa_secundus");
    private static final Set<String> DAIRY=Set.of("cream","butter","cheese");
    private static final NamespacedKey TYPE=new NamespacedKey("dunerealms","food_workshop"),
        ORIGINAL=new NamespacedKey("dunerealms","food_workshop_item"),
        SKIN=new NamespacedKey("dunerealms","food_workshop_skin");
    private static final NamespacedKey KNEAD_DOUGH=new NamespacedKey("dunerealms","knead_dough");
    private static final NamespacedKey MILL_PROGRESS=new NamespacedKey("dunerealms","macerator_progress");
    private static final NamespacedKey PENDING_TAR=new NamespacedKey("dunerealms","extractor_pending_tar");
    private static final NamespacedKey PENDING_DIRT=new NamespacedKey("dunerealms","macerator_pending_dirt");
    private static final NamespacedKey MILL_RECIPE=new NamespacedKey("dunerealms","macerator_recipe");
    private static final NamespacedKey MILK_BATCH=new NamespacedKey("dunerealms","fermenter_pending_milk");
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Map<NamespacedKey,RegionalFoodStations.Production> machineRecipes=new HashMap<>();
    private final Map<NamespacedKey,String> recipeMachines=new HashMap<>();
    private final Map<Location,ItemDisplay> skins=new HashMap<>();
    private final Deque<Chunk> chunks=new ArrayDeque<>();
    private final Deque<Location> checking=new ArrayDeque<>();
    private boolean finalizerReady,lateListenerWarned;

    static String server(Plugin plugin){
        String key=plugin.getConfig().getString("native.server-key");
        if(key==null)key=plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName();
        return key.replace('-','_');
    }
    static List<String> worlds(JsonObject row,String field,List<String> fallback){
        if(!row.has(field))return fallback;
        var result=new ArrayList<String>();
        for(var element:row.getAsJsonArray(field)){
            String world=element.getAsString();
            if(!WORLDS.contains(world)||result.contains(world))throw new IllegalArgumentException("Invalid production worlds");
            result.add(world);
        }
        if(result.isEmpty())throw new IllegalArgumentException("Missing production worlds");
        return List.copyOf(result);
    }
    static RegionalCooking.Product localProduct(Plugin plugin,RegionalCooking.Product row,JsonObject json){
        String local=server(plugin);
        if(!worlds(json,"productionWorlds",List.of(row.world())).contains(local))return row;
        return new RegionalCooking.Product(row.id(),local,row.material(),row.model(),row.station(),row.mark(),
            row.amount(),row.lore(),row.serving(),row.inputs());
    }
    static boolean portable(String id){return DAIRY.contains(id)||id.equals("flour_sack")||id.equals("strawberries");}
    static List<ItemStack> variants(RegionalCooking cooking,String id){
        var origins=id.equals("strawberries")?RegionalFoodAcquisition.STRAWBERRY_WORLDS:
            DAIRY.contains(id)?List.of("kaitain","caladan"):WORLDS;
        return origins.stream().flatMap(origin->cooking.ingredientVariants(id,origin).stream()).toList();
    }
    private static JsonObject catalogue(Plugin plugin){
        try(var stream=Objects.requireNonNull(plugin.getResource("regional-cooking.json"));
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
            return JsonParser.parseReader(reader).getAsJsonObject();
        }catch(Exception failure){throw new IllegalStateException("Food workshop catalogue unavailable",failure);}
    }
    static List<RegionalFoodStations.Production> additionalRecipes(Plugin plugin,RegionalCooking cooking,String server){
        String local=server.replace('-','_');var result=new ArrayList<RegionalFoodStations.Production>();
        var doc=catalogue(plugin);
        if(!doc.has("additionalRecipes"))return result;
        for(var element:doc.getAsJsonArray("additionalRecipes")){
            var row=element.getAsJsonObject();if(!worlds(row,"worlds",List.of()).contains(local))continue;
            String id=row.get("id").getAsString(),station=row.get("station").getAsString();
            if(!id.matches("[a-z_]+")||!Set.of("craft","furnace","blast","dough","mill","fermenter","ager","wine_ager","sparkling_ager").contains(station))throw new IllegalArgumentException("Invalid workshop recipe");
            var inputs=new ArrayList<RegionalFoodStations.Ingredient>();
            for(var entry:row.getAsJsonArray("inputs")){
                var input=entry.getAsJsonObject();String key=input.get("id").getAsString();int amount=input.get("amount").getAsInt();
                if(amount<1||amount>9)throw new IllegalArgumentException("Invalid workshop ingredient count");
                // A mill has one physical input slot. macerate checks and debits its stack size.
                if (MACERATE_INPUTS.containsKey(id)) {
                    if (!station.equals("mill") || !key.equals(id.equals("macerator_crush_coarse_dirt") ? "minecraft:coarse_dirt" : "minecraft:tuff") || amount!=macerateInputs(id))
                        throw new IllegalArgumentException("Invalid bulk conversion");
                    amount=1;
                }
                RecipeChoice choice;String identity=key;
                if(key.startsWith("minecraft:")){
                    var material = Material.valueOf(key.substring(10).toUpperCase(Locale.ROOT));
                    if ("craft".equals(station)) {
                        var ingredient = cooking.craftIngredient(material, null, local);
                        for (int n = 0; n < amount; n++) inputs.add(ingredient);
                        continue;
                    }
                    choice = new RecipeChoice.MaterialChoice(material);
                    identity = null;
                }
                else if(portable(key))choice=new RecipeChoice.ExactChoice(variants(cooking,key));
                else if(cooking.product(key)!=null)choice=new RecipeChoice.ExactChoice(cooking.ingredientVariants(key));
                else throw new IllegalArgumentException("Unknown workshop ingredient "+key);
                for(int n=0;n<amount;n++)inputs.add(new RegionalFoodStations.Ingredient(choice,identity,null));
            }
            String outputId=row.get("output").getAsString();
            ItemStack output=outputId.startsWith("minecraft:")?nativeOutput(outputId):cooking.item(outputId);
            int amount=row.get("amount").getAsInt();
            if(amount<1||amount>output.getMaxStackSize())throw new IllegalArgumentException("Invalid workshop output count");
            output.setAmount(amount);
            int ticks=row.has("cookTicks")?row.get("cookTicks").getAsInt():100;
            if(ticks<1||ticks>72000)throw new IllegalArgumentException("Invalid workshop cook time");
            result.add(new RegionalFoodStations.Production(new NamespacedKey("dunerealms",id),local,
                switch(station){
                    case "craft"->RegionalFoodStations.Station.CRAFTING;
                    case "blast"->RegionalFoodStations.Station.BLAST;
                    case "ager"->RegionalFoodStations.Station.SMOKER;
                    default->RegionalFoodStations.Station.FURNACE;
                },inputs,output,ticks));
        }
        return result;
    }
    private static ItemStack nativeOutput(String id) {
        Material material = Material.valueOf(id.substring("minecraft:".length()).toUpperCase(Locale.ROOT));
        var item = new ItemStack(material);
        if (material == Material.POTION) {
            var meta = (org.bukkit.inventory.meta.PotionMeta) item.getItemMeta();
            meta.setBasePotionType(org.bukkit.potion.PotionType.WATER);
            meta.setMaxStackSize(64);
            item.setItemMeta(meta);
        }
        return item;
    }

    static int workshopDuration(boolean macerator, int ticks) {
        return macerator ? Math.max(1, Math.ceilDiv(ticks, 10)) : BatBox.boostedDuration(ticks);
    }

    static boolean directMaceration(NamespacedKey key) {
        return key.getNamespace().equals("dunerealms")
            && (key.getKey().startsWith("macerator_crush_") || key.getKey().equals("macerator_extract_resin"));
    }

    static boolean maceratorRecipe(NamespacedKey key) {
        return key.getNamespace().equals("dunerealms")
            && (key.getKey().equals("flour_mill") || key.getKey().startsWith("macerator_"));
    }

    static void start(Plugin plugin,RegionalCooking cooking,String server){new FoodWorkshops(plugin,cooking,server);}
    private FoodWorkshops(Plugin plugin,RegionalCooking cooking,String server){
        this.plugin=plugin;this.cooking=cooking;
        var rows=additionalRecipes(plugin,cooking,server);var doc=catalogue(plugin);
        for(var element:doc.getAsJsonArray("additionalRecipes")){
            var row=element.getAsJsonObject();if(!row.has("machine"))continue;
            var key=new NamespacedKey("dunerealms",row.get("id").getAsString());
            rows.stream().filter(recipe->recipe.key().equals(key)).findFirst().ifPresent(recipe->{
                machineRecipes.put(key,recipe);recipeMachines.put(key,row.get("machine").getAsString());
            });
        }
        Bukkit.getPluginManager().registerEvents(this,plugin);
        new BatBox(plugin, this, cooking);
        new TinOre(plugin, cooking);
        // The native source mirror is changed only after every other cooking listener has accepted completion.
        Bukkit.getScheduler().runTask(plugin,()->{
            Bukkit.getPluginManager().registerEvent(BlockCookEvent.class,this,EventPriority.MONITOR,
                (listener,event)->complete((BlockCookEvent)event),plugin,true);
            finalizerReady=true;
        });
        for(World world:Bukkit.getWorlds())for(Chunk chunk:world.getLoadedChunks())enqueue(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin,this::visualTick,1,10);
        plugin.getLogger().info("Food workshops ready; native furnace fuels and conserved containers");
    }
    static boolean permitted(String machine,World world){
        return world!=null&&world.getEnvironment()==World.Environment.NORMAL
            && ((machine.equals("flour_mill")||machine.equals("fermenter"))?WORLDS.contains(world.getName()):
                machine.equals("dough_maker")?WORLDS.contains(world.getName()):
                Set.of("cheese_ager","wine_aging_barrel","champenoise_barrel").contains(machine)
                    &&Set.of("caladan","kaitain","sigma_draconis_iv").contains(world.getName()));
    }
    private String machine(org.bukkit.block.Block block){
        return block.getState()instanceof Furnace tile?tile.getPersistentDataContainer().get(TYPE,PersistentDataType.STRING):null;
    }
    private static RegionalFoodStations.Production extractPallet(ItemStack input, String world) {
        if (input == null || input.getType() != Material.BARREL || !input.hasItemMeta()) return null;
        var freight = org.bukkit.Bukkit.getPluginManager().getPlugin("DuneTekkit");
        if (freight == null || !freight.isEnabled()) return null;
        try {
            var stack = (ItemStack)freight.getClass().getMethod("unpackPallet", ItemStack.class).invoke(freight,input);
            if (stack == null) return null;
            String key = "extractor_unpack_" + stack.getType().getKey().getKey();
            var ingredient = new RegionalFoodStations.Ingredient(
                new org.bukkit.inventory.RecipeChoice.ExactChoice(input.asOne()), null, null);
            return new RegionalFoodStations.Production(new NamespacedKey("dunerealms",key),
                world, RegionalFoodStations.Station.FURNACE, java.util.List.of(ingredient),
                stack, 400);
        } catch (ReflectiveOperationException unavailable) {
            return null;
        }
    }

    private static RegionalFoodStations.Production resinPallet(ItemStack input, String world) {
        if (input == null || input.getType() != Material.BARREL || !input.hasItemMeta()) return null;
        var freight = org.bukkit.Bukkit.getPluginManager().getPlugin("DuneTekkit");
        if (freight == null || !freight.isEnabled()) return null;
        try {
            if (!Boolean.TRUE.equals(freight.getClass().getMethod("paleOakPallet", ItemStack.class).invoke(freight,input))) return null;
        } catch (ReflectiveOperationException unavailable) {
            return null;
        }
        var ingredient = new RegionalFoodStations.Ingredient(
            new org.bukkit.inventory.RecipeChoice.ExactChoice(input.asOne()), null, null);
        return new RegionalFoodStations.Production(new NamespacedKey("dunerealms","macerator_crush_pale_oak_pallet"),
            world, RegionalFoodStations.Station.FURNACE, java.util.List.of(ingredient),
            new ItemStack(Material.RESIN_CLUMP,12), 400);
    }

    static boolean directProcessing(NamespacedKey key) {
        return directMaceration(key) || ("dunerealms".equals(key.getNamespace())
            && key.getKey().startsWith("extractor_unpack_"));
    }

    private RegionalFoodStations.Production matching(org.bukkit.block.Block block,ItemStack input){
        String type=machine(block);if(type==null||!permitted(type,block.getWorld()))return null;
        if ("dough_maker".equals(type) && !doughWaterSupply(block)) return null;
        if ("flour_mill".equals(type) && input!=null && input.getType()==Material.BARREL)
            return resinPallet(input,block.getWorld().getName());
        if ("fermenter".equals(type) && input!=null && input.getType()==Material.BARREL)
            return extractPallet(input,block.getWorld().getName());
        for(var row:machineRecipes.values())if(type.equals(recipeMachines.get(row.key()))
            &&RegionalFoodStations.matches(row.ingredients(),new ItemStack[]{input}))return row;
        return null;
    }
    /** All workshops share the native and registered extra fuel rules. */
    static boolean acceptsFuel(String machine, Material fuel) {
        return fuel.isFuel();
    }

    static boolean acceptsFuel(String machine, ItemStack fuel) {
        if (fuel == null || fuel.isEmpty()) return false;
        if (fuel.hasItemMeta() && fuel.getItemMeta().getPersistentDataContainer()
            .has(new NamespacedKey("dunerealms", "preview_only"))) return false;
        return acceptsFuel(machine, fuel.getType()) || ExtraFuels.burnTicks(fuel, Material.FURNACE, false) > 0;
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fuel(FurnaceBurnEvent event){
        if(!(event.getBlock().getState()instanceof Furnace furnace))return;
        var input=furnace.getInventory().getSmelting();String type=machine(event.getBlock());
        if(type!=null){
            event.setCancelled(true);
        }else if(input!=null&&(input.getType()==Material.HAY_BLOCK||input.getType()==Material.MILK_BUCKET)
            &&!machineRecipes.isEmpty())event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cooking(BlockCookEvent event){
        var key=event.getRecipe()instanceof Keyed keyed?keyed.getKey():null;
        String type=machine(event.getBlock());var row=machineRecipes.get(key);
        if(type==null&&row==null)return;
        if(row==null||!Objects.equals(type,recipeMachines.get(key))||!permitted(type,event.getBlock().getWorld())
            ||matching(event.getBlock(),event.getSource())!=row||!finalizerReady
            ||"dough_maker".equals(type)&&!BatBox.available(event.getBlock(),1))event.setCancelled(true);
    }
    private void complete(BlockCookEvent event){
        if(event.isCancelled()||!(event.getRecipe()instanceof Keyed keyed))return;
        var row=machineRecipes.get(keyed.getKey());
        if(row==null||!"fermenter_cheese".equals(keyed.getKey().getKey()))return;
        var handlers=event.getHandlers().getRegisteredListeners();
        if(handlers.length==0||handlers[handlers.length-1].getListener()!=this){
            event.setCancelled(true);
            if(!lateListenerWarned){lateListenerWarned=true;plugin.getLogger().warning("Fermenter completion held: cooking listener order changed; containers unchanged.");}
            return;
        }
        ItemStack input=event.getSource();
        if(!input.getClass().getName().equals("org.bukkit.craftbukkit.inventory.CraftItemStack")
            ||input.getType()!=Material.MILK_BUCKET||input.getAmount()<1||input.getAmount()>64
            ||!event.getResult().isSimilar(row.result())||event.getResult().getAmount()!=row.result().getAmount()
            ||!(event.getBlock().getState(false) instanceof Furnace furnace)
            ||furnace.getPersistentDataContainer().has(MILK_BATCH)){
            event.setCancelled(true);return;
        }
        if(input.getAmount()>1){
            ItemStack remainder=input.asQuantity(input.getAmount()-1);
            furnace.getPersistentDataContainer().set(MILK_BATCH,PersistentDataType.BYTE_ARRAY,remainder.serializeAsBytes());
            // The live block entity stores the rest of the batch beside the native input slot.
            // Taking the empty bucket frees that slot for exactly one continuation of the saved batch.
        }
        // Paper 26.2 passes the real input mirror, then performs exactly one native shrink after this event.
        // Two empty buckets here become one native input-slot remainder; no separate item grant or delayed task.
        input.setType(Material.BUCKET);input.setItemMeta(new ItemStack(Material.BUCKET).getItemMeta());input.setAmount(2);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void preservePendingMilk(BlockBreakEvent event){
        if(event.getBlock().getState(false) instanceof Furnace mill
            && (mill.getPersistentDataContainer().has(PENDING_DIRT,PersistentDataType.BYTE)
                || mill.getPersistentDataContainer().has(PENDING_TAR,PersistentDataType.BYTE_ARRAY))) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("Collect the remaining byproduct before breaking this machine.");
            return;
        }
        if(!"fermenter".equals(machine(event.getBlock())))return;
        if(event.getBlock().getState(false) instanceof Furnace furnace
            &&furnace.getPersistentDataContainer().has(MILK_BATCH)){
            event.setCancelled(true);
            event.getPlayer().sendMessage("Collect the empty bucket and finish or remove the remaining milk before breaking this fermenter.");
        }
    }

    private void continueMilk(Location at){
        if(!"fermenter".equals(machine(at.getBlock()))||!(at.getBlock().getState(false) instanceof Furnace furnace))return;
        var tags=furnace.getPersistentDataContainer();
        byte[] raw=tags.get(MILK_BATCH,PersistentDataType.BYTE_ARRAY);
        if(raw==null||furnace.getInventory().getSmelting()!=null&&!furnace.getInventory().getSmelting().isEmpty())return;
        ItemStack pending=ItemStack.deserializeBytes(raw);
        if(pending.getType()!=Material.MILK_BUCKET||pending.getAmount()<1||pending.getAmount()>63)return;
        furnace.getInventory().setSmelting(pending);
        tags.remove(MILK_BATCH);
    }
    static boolean doughWaterSupply(Block machine) {
        if (!(machine.getBlockData() instanceof Directional front)) return false;
        // Left as seen by a player facing the front of the machine.
        BlockFace left = switch (front.getFacing()) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            case WEST -> BlockFace.NORTH;
            default -> null;
        };
        if (left == null) return false;
        Block supply = machine.getRelative(left);
        return supply.getWorld().isChunkLoaded(supply.getX() >> 4, supply.getZ() >> 4)
            && supply.getType() == Material.WATER_CAULDRON;
    }

    boolean poweredWorkshop(Furnace furnace) {
        String id = furnace.getPersistentDataContainer().get(TYPE, PersistentDataType.STRING);
        return id != null && permitted(id, furnace.getWorld());
    }

    record ManualProgress(int ticks, int duration) {}

    ManualProgress manualProgress(Furnace furnace) {
        if (!heavyPower(furnace) && !"fermenter".equals(furnace.getPersistentDataContainer().get(TYPE,PersistentDataType.STRING))) return null;
        var row = matching(furnace.getBlock(), furnace.getInventory().getSmelting());
        if (row == null || !directProcessing(row.key())) return null;
        var data = furnace.getPersistentDataContainer();
        int ticks = row.key().getKey().equals(data.get(MILL_RECIPE,PersistentDataType.STRING))
            ? data.getOrDefault(MILL_PROGRESS,PersistentDataType.INTEGER,0) : 0;
        return new ManualProgress(ticks, IndustrialUpgrade.duration(furnace,workshopDuration(heavyPower(furnace), row.cookTicks())));
    }

    void power(Furnace furnace) {
        if (!poweredWorkshop(furnace) || !finalizerReady || issueByproduct(furnace)) return;
        BatBox.externalOnly(furnace);
        var row = matching(furnace.getBlock(), furnace.getInventory().getSmelting());
        if (row == null) {
            var data = furnace.getPersistentDataContainer();
            data.remove(MILL_PROGRESS);
            data.remove(MILL_RECIPE);
        } else if (directProcessing(row.key())) {
            macerate(furnace,row);
        } else {
            BatBox.pulse(furnace,row.result(),workshopDuration(heavyPower(furnace), row.cookTicks()));
        }
    }

    /** Direct macerations that consume more than one input per cycle. */
    static final java.util.Map<String,Integer> MACERATE_INPUTS = java.util.Map.of("macerator_crush_tuff_obsidian", 4, "macerator_crush_coarse_dirt", 4);

    static int macerateInputs(String id) { return MACERATE_INPUTS.getOrDefault(id, 1); }

    private void macerate(Furnace furnace, RegionalFoodStations.Production row) {
        var inventory = furnace.getInventory();
        int cost = macerateInputs(row.key().getKey());
        var stack = inventory.getSmelting();
        if (stack == null || stack.getAmount() < cost) return;
        var output = inventory.getResult();
        var result = row.result().clone();
        if (!row.key().getKey().startsWith("extractor_unpack_"))
            ((JarvisTranslator) plugin).markCreatedItem(result, furnace.getWorld());
        if (output != null && !output.isEmpty()
            && (!output.isSimilar(result) || output.getAmount() + result.getAmount() > output.getMaxStackSize())) return;
        if (!BatBox.lit(furnace.getBlock())) return;
        var data = furnace.getPersistentDataContainer();
        String id = row.key().getKey();
        int progress = id.equals(data.get(MILL_RECIPE,PersistentDataType.STRING))
            ? data.getOrDefault(MILL_PROGRESS,PersistentDataType.INTEGER,0) : 0;
        // The BatBox visits its adjacent machines once every five ticks.
        int next = progress + BatBox.POWER_INTERVAL;
        furnace.setCookTime((short)0);
        furnace.setBurnTime((short)(BatBox.POWER_INTERVAL + 1));
        if (next < IndustrialUpgrade.duration(furnace,workshopDuration(heavyPower(furnace), row.cookTicks()))) {
            data.set(MILL_RECIPE,PersistentDataType.STRING,id);
            data.set(MILL_PROGRESS,PersistentDataType.INTEGER,next);
            return;
        }
        var input = inventory.getSmelting();
        if (!RegionalFoodStations.matches(row.ingredients(),new ItemStack[]{input})) return;
        inventory.setSmelting(input.getAmount()<=cost?null:input.asQuantity(input.getAmount()-cost));
        inventory.setResult(output == null || output.isEmpty()
            ? result.clone() : output.asQuantity(output.getAmount()+result.getAmount()));
        if (row.key().getKey().equals("macerator_crush_flint")) {
            data.set(PENDING_DIRT,PersistentDataType.BYTE,(byte)1);
        } else if (id.equals("macerator_crush_coarse_dirt")) {
            data.set(PENDING_TAR,PersistentDataType.BYTE_ARRAY,new ItemStack(Material.GRAVEL, 2).serializeAsBytes());
        } else if (id.equals("macerator_extract_resin")) {
            var tar = cooking.item("tar", furnace.getWorld().getName());
            data.set(PENDING_TAR,PersistentDataType.BYTE_ARRAY,tar.serializeAsBytes());
        }
        data.remove(MILL_PROGRESS);
        data.remove(MILL_RECIPE);
    }

    private boolean issueByproduct(Furnace furnace) {
        var data = furnace.getPersistentDataContainer();
        var pendingTar = data.get(PENDING_TAR, PersistentDataType.BYTE_ARRAY);
        boolean pendingDirt = data.has(PENDING_DIRT, PersistentDataType.BYTE);
        if (pendingTar == null && !pendingDirt) return false;
        var inventory = furnace.getInventory();
        var output = inventory.getResult();
        if (output == null || output.isEmpty()) {
            if (pendingTar != null) {
                var tar = ItemStack.deserializeBytes(pendingTar);
                ((JarvisTranslator) plugin).markCreatedItem(tar, furnace.getWorld());
                inventory.setResult(tar);
                data.remove(PENDING_TAR);
            } else {
                var dirt = new ItemStack(Material.DIRT);
                ((JarvisTranslator) plugin).markCreatedItem(dirt, furnace.getWorld());
                inventory.setResult(dirt);
                data.remove(PENDING_DIRT);
            }
        }
        return true;
    }

    static boolean heavyPower(Furnace furnace) {
        return "flour_mill".equals(furnace.getPersistentDataContainer().get(TYPE, PersistentDataType.STRING));
    }

    static boolean doughMaker(Furnace furnace) {
        return "dough_maker".equals(furnace.getPersistentDataContainer().get(TYPE, PersistentDataType.STRING));
    }

    boolean doughFlour(ItemStack item) {
        var recipe = machineRecipes.get(KNEAD_DOUGH);
        return recipe != null && RegionalFoodStations.matches(recipe.ingredients(), new ItemStack[]{item});
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void placing(BlockPlaceEvent event){
        var item=event.getItemInHand();String id=item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING);
        if(!MACHINES.contains(id==null?"":id))return;
        ItemStack candidate = canonicalWorkshopName(item,id);
        boolean authentic=authenticWorkshop(candidate,id);
        if(!authentic||!permitted(id,event.getBlock().getWorld())||event.getBlock().getType()!=(id.equals("cheese_ager")?Material.SMOKER:Material.FURNACE)
            ||!(event.getBlock().getState()instanceof Furnace)){
            event.setCancelled(true);event.getPlayer().sendMessage("This workshop cannot be placed here.");return;
        }
        var tile=(Furnace)event.getBlock().getState();
        tile.getPersistentDataContainer().set(TYPE,PersistentDataType.STRING,id);
        tile.getPersistentDataContainer().set(ORIGINAL,PersistentDataType.BYTE_ARRAY,candidate.asOne().serializeAsBytes());
        tile.customName(net.kyori.adventure.text.Component.text(switch(id){
            case "flour_mill"->"Macerator";
            case "dough_maker"->"Dough Maker";
            case "cheese_ager"->"Cheese Ager";
            case "wine_aging_barrel"->"Wine Aging Barrel";
            case "champenoise_barrel"->"Champenoise Barrel";
            default->"Extractor";
        }));
        if(!tile.update(false,false))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent event){
        var item=event.getItemInHand();String id=item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING);
        if(!MACHINES.contains(id==null?"":id)||!permitted(id,event.getBlock().getWorld()))return;
        if(!(event.getBlock().getState()instanceof Furnace tile))return;
        Bukkit.getScheduler().runTask(plugin,()->show(event.getBlock().getLocation()));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void drops(BlockDropItemEvent event){
        if(!(event.getBlockState()instanceof Furnace tile))return;
        byte[] raw=tile.getPersistentDataContainer().get(ORIGINAL,PersistentDataType.BYTE_ARRAY);
        if(raw==null)return;
        var saved=ItemStack.deserializeBytes(raw).asOne();
        String id = tile.getPersistentDataContainer().get(TYPE,PersistentDataType.STRING);
        var original=canonicalWorkshopName(saved,id);
        for(var item:event.getItems())if(item.getItemStack().getType()==original.getType()){item.setItemStack(original);break;}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explode(BlockExplodeEvent event){event.blockList().removeIf(block->machine(block)!=null);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explode(EntityExplodeEvent event){event.blockList().removeIf(block->machine(block)!=null);}
    @EventHandler public void loaded(ChunkLoadEvent event){enqueue(event.getChunk());}
    private void enqueue(Chunk chunk){if(chunks.size()<2048)chunks.addLast(chunk);}
    private void visualTick(){
        for(int budget=Math.min(4,chunks.size());budget>0;budget--){
            var chunk=chunks.removeFirst();if(chunk.isLoaded())for(var tile:chunk.getTileEntities())
                if(tile instanceof Furnace furnace&&furnace.getPersistentDataContainer().has(TYPE)){
                    BatBox.externalOnly(furnace);
                    issueByproduct(furnace);
                    continueMilk(tile.getLocation());
                    show(tile.getLocation());
                }
        }
        for(int budget=Math.min(64,checking.size());budget>0;budget--){
            Location at=checking.removeFirst();var display=skins.get(at);if(display==null)continue;
            if(!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)||machine(at.getBlock())==null){
                if(display.isValid())display.remove();skins.remove(at);
            }else {
                if (at.getBlock().getState(false) instanceof Furnace furnace) {
                    BatBox.externalOnly(furnace);
                    issueByproduct(furnace);
                }
                continueMilk(at);
                checking.addLast(at);
            }
        }
    }
    private static String workshopName(String id) {
        if ("flour_mill".equals(id)) return "Macerator";
        if ("fermenter".equals(id)) return "Extractor";
        return null;
    }

    static ItemStack canonicalWorkshopName(ItemStack item,String id) {
        String title=workshopName(id);
        if(title==null)return item;
        var name=net.kyori.adventure.text.Component.text(title,net.kyori.adventure.text.format.NamedTextColor.WHITE);
        if(name.equals(item.getItemMeta().displayName()))return item;
        var renamed = item.clone();
        renamed.editMeta(meta -> meta.displayName(name));
        return renamed;
    }

    private boolean authenticWorkshop(ItemStack candidate,String id) {
        return WORLDS.stream().flatMap(origin->cooking.ingredientVariants(id,origin).stream())
            .map(prototype->canonicalWorkshopName(prototype,id)).anyMatch(candidate::isSimilar);
    }

    private ItemStack migrateWorkshopName(ItemStack item) {
        if(item==null||!item.hasItemMeta())return item;
        String id=item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING);
        var updated=canonicalWorkshopName(item,id);
        return updated!=item&&authenticWorkshop(updated,id)?updated:item;
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void renameLegacyInventory(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!event.getPlayer().isOnline())return;
            var inventory=event.getPlayer().getInventory();
            for(int slot=0;slot<inventory.getSize();slot++){
                var previous=inventory.getItem(slot);
                var updated=migrateWorkshopName(previous);
                if(updated!=previous)inventory.setItem(slot,updated);
            }
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void renameLegacyPickup(EntityPickupItemEvent event) {
        if(!(event.getEntity() instanceof org.bukkit.entity.Player))return;
        var item=event.getItem().getItemStack();
        var updated=migrateWorkshopName(item);
        if(updated!=item)event.getItem().setItemStack(updated);
    }

    private void show(Location at){
        if(!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return;
        String id=machine(at.getBlock());if(id==null||!permitted(id,at.getWorld()))return;
        var old=skins.get(at);if(old!=null&&old.isValid())return;
        if (workshopName(id)!=null && at.getBlock().getState() instanceof Furnace mill) {
            var title = net.kyori.adventure.text.Component.text(workshopName(id));
            if (!title.equals(mill.customName())) {
                mill.customName(title);
                mill.update(false,false);
            }
        }
        ItemStack skin=cooking.item(id);skin.setAmount(1);
        var facing=((org.bukkit.block.data.Directional)at.getBlock().getBlockData()).getFacing();
        float angle=switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;};
        var display=at.getWorld().spawn(at.clone().add(.5,.5,.5),ItemDisplay.class,entity->{
            entity.setPersistent(false);entity.getPersistentDataContainer().set(SKIN,PersistentDataType.BYTE,(byte)1);
            entity.setItemStack(skin);entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            entity.setTransformation(new org.bukkit.util.Transformation(new Vector3f(),new Quaternionf().rotateY((float)Math.toRadians(angle)),new Vector3f(1.004f),new Quaternionf()));
            entity.setViewRange(1);
        });
        skins.put(at.clone(),display);checking.remove(at);checking.addLast(at.clone());
    }
}

