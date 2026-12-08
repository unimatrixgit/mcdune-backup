package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Furnace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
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
    static final List<String> WORLDS=List.of("arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv");
    private static final Set<String> DAIRY=Set.of("cream","butter","cheese");
    private static final NamespacedKey TYPE=new NamespacedKey("dunerealms","food_workshop"),
        ORIGINAL=new NamespacedKey("dunerealms","food_workshop_item"),
        SKIN=new NamespacedKey("dunerealms","food_workshop_skin");
    static final int WATER_CAPACITY=9,BUCKET_CHARGES=3,BOTTLE_CHARGES=1;
    private static final NamespacedKey WATER=new NamespacedKey("dunerealms","dough_maker_water");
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
    static boolean portable(String id){return DAIRY.contains(id)||id.equals("flour_sack");}
    static List<ItemStack> variants(RegionalCooking cooking,String id){
        var origins=DAIRY.contains(id)?List.of("kaitain","caladan"):WORLDS;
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
            if(!id.matches("[a-z_]+")||!Set.of("craft","blast","dough","mill","fermenter","ager","wine_ager","sparkling_ager").contains(station))throw new IllegalArgumentException("Invalid workshop recipe");
            var inputs=new ArrayList<RegionalFoodStations.Ingredient>();
            for(var entry:row.getAsJsonArray("inputs")){
                var input=entry.getAsJsonObject();String key=input.get("id").getAsString();int amount=input.get("amount").getAsInt();
                if(amount<1||amount>9)throw new IllegalArgumentException("Invalid workshop ingredient count");
                RecipeChoice choice;String identity=key;
                if(key.startsWith("minecraft:")){var plain=Material.valueOf(key.substring(10).toUpperCase(Locale.ROOT));choice="craft".equals(station)?cooking.plainIngredient(plain):new RecipeChoice.MaterialChoice(plain);identity=null;}
                else if(portable(key))choice=new RecipeChoice.ExactChoice(variants(cooking,key));
                else if(cooking.product(key)!=null)choice=new RecipeChoice.ExactChoice(cooking.ingredientVariants(key));
                else throw new IllegalArgumentException("Unknown workshop ingredient "+key);
                for(int n=0;n<amount;n++)inputs.add(new RegionalFoodStations.Ingredient(choice,identity,null));
            }
            ItemStack output=cooking.item(row.get("output").getAsString());int amount=row.get("amount").getAsInt();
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
            && (machine.equals("flour_mill")?world.getName().equals("caladan"):
                machine.equals("dough_maker")?WORLDS.contains(world.getName()):
                Set.of("fermenter","cheese_ager","wine_aging_barrel","champenoise_barrel").contains(machine)
                    &&Set.of("caladan","kaitain","sigma_draconis_iv").contains(world.getName()));
    }
    private String machine(org.bukkit.block.Block block){
        return block.getState()instanceof Furnace tile?tile.getPersistentDataContainer().get(TYPE,PersistentDataType.STRING):null;
    }
    private boolean plain(ItemStack item){
        return item!=null&&!item.isEmpty()&&!item.getItemMeta().getPersistentDataContainer().has(RegionalFoodItem.ENGINE_ID)
            &&!item.getItemMeta().getPersistentDataContainer().has(RegionalFoodItem.FOOD_ID)
            &&!item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey("dunerealms","preview_only"));
    }
    private RegionalFoodStations.Production matching(org.bukkit.block.Block block,ItemStack input){
        String type=machine(block);if(type==null||!permitted(type,block.getWorld()))return null;
        for(var row:machineRecipes.values())if(type.equals(recipeMachines.get(row.key()))
            &&RegionalFoodStations.matches(row.ingredients(),new ItemStack[]{input}))return row;
        return null;
    }
    /** Every workshop machine, barrels included, burns every native furnace fuel and every extra fuel ExtraFuels
     *  prices (infused charcoal, alchemical coal, plain redstone, and any fuel added there later); other custom items stay out. */
    static boolean acceptsFuel(String machine,Material fuel){
        return fuel.isFuel();
    }
    static boolean acceptsFuel(String machine,ItemStack fuel){
        if(fuel==null||fuel.isEmpty())return false;
        if(ExtraFuels.burnTicks(fuel,Material.FURNACE,false)>0)return true;
        if(!acceptsFuel(machine,fuel.getType()))return false;
        var data=fuel.getItemMeta().getPersistentDataContainer();
        return !data.has(RegionalFoodItem.ENGINE_ID)&&!data.has(RegionalFoodItem.FOOD_ID)
            &&!data.has(new NamespacedKey("dunerealms","preview_only"))&&!data.has(new NamespacedKey("dunerealms","item"));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fuel(FurnaceBurnEvent event){
        if(!(event.getBlock().getState()instanceof Furnace furnace))return;
        var input=furnace.getInventory().getSmelting();String type=machine(event.getBlock());
        if(type!=null){
            // The native furnace decides whether this material burns and for how long.
            if(matching(event.getBlock(),input)==null||!acceptsFuel(type,event.getFuel())
                ||"dough_maker".equals(type)&&water(event.getBlock())<1
                ||!finalizerReady)event.setCancelled(true);
        }else if(input!=null&&(input.getType()==Material.HAY_BLOCK||input.getType()==Material.MILK_BUCKET)
            &&!machineRecipes.isEmpty())event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cooking(BlockCookEvent event){
        var key=event.getRecipe()instanceof Keyed keyed?keyed.getKey():null;
        String type=machine(event.getBlock());var row=machineRecipes.get(key);
        if(type==null&&row==null)return;
        if(row==null||!Objects.equals(type,recipeMachines.get(key))||!permitted(type,event.getBlock().getWorld())
            ||matching(event.getBlock(),event.getSource())!=row||!finalizerReady
            ||"dough_maker".equals(type)&&water(event.getBlock())<1)event.setCancelled(true);
    }
    private void complete(BlockCookEvent event){
        if(event.isCancelled()||!(event.getRecipe()instanceof Keyed keyed))return;
        var row=machineRecipes.get(keyed.getKey());
        if(row!=null&&"knead_dough".equals(keyed.getKey().getKey())){spendWater(event.getBlock());return;}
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
    /** Water charges held by a Dough Maker: one bottle is one charge, a bucket is three; each flour sack spends one. */
    private int water(org.bukkit.block.Block block){
        return block.getState(false)instanceof Furnace tile?tile.getPersistentDataContainer().getOrDefault(WATER,PersistentDataType.INTEGER,0):0;
    }
    private void spendWater(org.bukkit.block.Block block){
        if(!(block.getState(false)instanceof Furnace tile))return;
        int left=Math.max(0,tile.getPersistentDataContainer().getOrDefault(WATER,PersistentDataType.INTEGER,0)-1);
        tile.getPersistentDataContainer().set(WATER,PersistentDataType.INTEGER,left);
    }
    static int refill(int charges,int add){return charges+add>WATER_CAPACITY?-1:charges+add;}
    @EventHandler(priority=EventPriority.HIGHEST) public void pour(PlayerInteractEvent event){
        var block=event.getClickedBlock();
        if(block==null||event.getAction()!=Action.RIGHT_CLICK_BLOCK||event.getHand()!=EquipmentSlot.HAND
            ||!"dough_maker".equals(machine(block))||!permitted("dough_maker",block.getWorld()))return;
        var held=event.getItem();
        int add;Material left;
        if(held!=null&&held.getType()==Material.WATER_BUCKET&&plain(held)){add=BUCKET_CHARGES;left=Material.BUCKET;}
        else if(held!=null&&held.getType()==Material.POTION&&RegionalCooking.plainWater(held)){add=BOTTLE_CHARGES;left=Material.GLASS_BOTTLE;}
        else return;
        event.setCancelled(true);
        var player=event.getPlayer();
        if(!(block.getState(false)instanceof Furnace tile))return;
        int next=refill(tile.getPersistentDataContainer().getOrDefault(WATER,PersistentDataType.INTEGER,0),add);
        if(next<0){player.sendActionBar(net.kyori.adventure.text.Component.text("The Dough Maker's tank is full."));return;}
        tile.getPersistentDataContainer().set(WATER,PersistentDataType.INTEGER,next);
        if(player.getGameMode()!=org.bukkit.GameMode.CREATIVE){
            var emptied=new ItemStack(left);
            if(held.getAmount()==1)player.getInventory().setItemInMainHand(emptied);
            else{
                held.setAmount(held.getAmount()-1);
                player.getInventory().addItem(emptied).values().forEach(extra->player.getWorld().dropItemNaturally(player.getLocation(),extra));
            }
        }
        block.getWorld().playSound(block.getLocation().add(.5,.5,.5),org.bukkit.Sound.ITEM_BUCKET_EMPTY,1,1);
        player.sendActionBar(net.kyori.adventure.text.Component.text("Dough Maker water: "+next+"/"+WATER_CAPACITY));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void placing(BlockPlaceEvent event){
        var item=event.getItemInHand();String id=item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING);
        if(!MACHINES.contains(id==null?"":id))return;
        boolean authentic=WORLDS.stream().flatMap(origin->cooking.ingredientVariants(id,origin).stream()).anyMatch(item::isSimilar);
        if(!authentic||!permitted(id,event.getBlock().getWorld())||event.getBlock().getType()!=(id.equals("cheese_ager")?Material.SMOKER:Material.FURNACE)
            ||!(event.getBlock().getState()instanceof Furnace)){
            event.setCancelled(true);event.getPlayer().sendMessage("This workshop cannot be placed here.");return;
        }
        var tile=(Furnace)event.getBlock().getState();
        tile.getPersistentDataContainer().set(TYPE,PersistentDataType.STRING,id);
        tile.getPersistentDataContainer().set(ORIGINAL,PersistentDataType.BYTE_ARRAY,item.asOne().serializeAsBytes());
        tile.customName(net.kyori.adventure.text.Component.text(switch(id){
            case "flour_mill"->"Flour Mill";
            case "dough_maker"->"Dough Maker";
            case "cheese_ager"->"Cheese Ager";
            case "wine_aging_barrel"->"Wine Aging Barrel";
            case "champenoise_barrel"->"Champenoise Barrel";
            default->"Fermenter";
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
        if(raw==null)return;var original=ItemStack.deserializeBytes(raw).asOne();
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
                    continueMilk(tile.getLocation());
                    show(tile.getLocation());
                }
        }
        for(int budget=Math.min(64,checking.size());budget>0;budget--){
            Location at=checking.removeFirst();var display=skins.get(at);if(display==null)continue;
            if(!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)||machine(at.getBlock())==null){
                if(display.isValid())display.remove();skins.remove(at);
            }else {continueMilk(at);checking.addLast(at);}
        }
    }
    private void show(Location at){
        if(!at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return;
        String id=machine(at.getBlock());if(id==null||!permitted(id,at.getWorld()))return;
        var old=skins.get(at);if(old!=null&&old.isValid())return;
        ItemStack skin=cooking.item(id);skin.setAmount(1);
        var facing=((org.bukkit.block.data.Directional)at.getBlock().getBlockData()).getFacing();
        float angle=switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;};
        var display=at.getWorld().spawn(at.clone().add(.5,.5,.5),ItemDisplay.class,entity->{
            entity.setPersistent(false);entity.getPersistentDataContainer().set(SKIN,PersistentDataType.BYTE,(byte)1);
            entity.setItemStack(skin);entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setBrightness(new org.bukkit.entity.Display.Brightness(11, 0));
            entity.setTransformation(new org.bukkit.util.Transformation(new Vector3f(),new Quaternionf().rotateY((float)Math.toRadians(angle)),new Vector3f(1.004f),new Quaternionf()));
            entity.setViewRange(1);
        });
        skins.put(at.clone(),display);checking.remove(at);checking.addLast(at.clone());
    }
}

