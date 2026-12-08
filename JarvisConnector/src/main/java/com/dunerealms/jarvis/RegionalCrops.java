package com.dunerealms.jarvis;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Regional crop identity, native growth, stage models, and confirmed regional harvests. */
final class RegionalCrops implements Listener {
    private static final String PREFIX = "regional_crop_";
    private static RegionalCrops active;
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Map<String, Set<String>> WORLDS = Map.of(
        "tomato", Set.of("caladan","kaitain"),
        "lettuce", Set.of("caladan","kaitain","sigma_draconis_iv","giedi_prime"),
        "cabbage", Set.of("sigma_draconis_iv"),
        "white_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "red_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"));
    static Set<String> origins(String id) { return WORLDS.getOrDefault(id, Set.of()); }
    private static final Map<String, Material> CARRIERS = Map.of(
        "tomato", Material.BEETROOT, "lettuce", Material.KELP, "cabbage", Material.DRIED_KELP,
        "white_grapes", Material.GLOW_BERRIES, "red_grapes", Material.SWEET_BERRIES);
    private record Pos(UUID world, int x, int y, int z) {
        static Pos at(Block b) { return new Pos(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ()); }
    }
    private record Skin(ItemDisplay display, int age, String crop) {
        void remove() { display.remove(); }
    }
    private record UpperCollapse(Block root, BlockBreakEvent event) {}
    private record CropBreak(String crop, Material carrier, boolean mature, BlockBreakEvent event) {}

    private final BlockData hiddenCrop = Material.STRUCTURE_VOID.createBlockData();
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Map<Pos,Skin> skins = new HashMap<>();
    private final Map<Pos,UpperCollapse> collapsing = new HashMap<>();
    private final Map<Pos,CropBreak> cropBreaks = new HashMap<>();
    private final Set<BlockPlaceEvent> customPlaces=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final ArrayDeque<Chunk> queued = new ArrayDeque<>();

    static void start(Plugin plugin, RegionalCooking cooking) {
        if (WORLDS.keySet().stream().allMatch(id -> cooking.product(id)!=null&&cooking.product(id+"_seeds")!=null))
            active=new RegionalCrops(plugin,cooking);
    }

    static ItemStack ixianHarvest(Plugin caller,Block target,ItemStack seed,boolean replant) {
        var crops=active;
        if (crops==null || crops.plugin!=caller || !Bukkit.isPrimaryThread() || !loaded(target) || !hasUpperSpace(target)) return null;
        String identity=crop(seed,target.getWorld());
        if (identity==null || !identity.equals(marked(target)) || target.getType()!=growthBlock(identity)
            || !(target.getBlockData() instanceof Ageable growth)) return null;
        if (!seed.getItemMeta().getPersistentDataContainer().has(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING)
            || !seed.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING).equals(identity+"_seeds")) return null;
        Block soil=target.getRelative(BlockFace.DOWN);
        if (!(soil.getBlockData() instanceof org.bukkit.block.data.type.Farmland farmland) || farmland.getMoisture()==0) return null;
        Block upper=target.getRelative(BlockFace.UP);
        boolean vertical=tallCrop(identity);
        if (vertical ? upper.getType()!=target.getType() || !target.canPlace(growth) : growth.getAge()!=growth.getMaximumAge()) return null;
        var result=crops.cooking.item(identity,target.getWorld().getName()).asQuantity(3);
        if (replant) {
            if (vertical) upper.setType(Material.AIR,false);
            growth.setAge(0);
            target.setBlockData(growth,false);
            crops.render(target);
        }
        return result;
    }

    private RegionalCrops(Plugin plugin, RegionalCooking cooking) {
        this.plugin=plugin;
        this.cooking=cooking;
        Bukkit.getPluginManager().registerEvents(this,plugin);
        for (World world : Bukkit.getWorlds()) if (world(world)) queued.addAll(List.of(world.getLoadedChunks()));
        Bukkit.getScheduler().runTaskTimer(plugin,this::restore,1,1);
    }

    private static boolean world(World world) {
        return world.getEnvironment()==World.Environment.NORMAL && WORLDS.values().stream().anyMatch(worlds -> worlds.contains(world.getName()));
    }

    private static boolean allowed(String id, World world) {
        return id!=null && world.getEnvironment()==World.Environment.NORMAL && WORLDS.getOrDefault(id,Set.of()).contains(world.getName());
    }

    private static NamespacedKey key(Block at) {
        return new NamespacedKey("dunerealms",PREFIX+(at.getX()&15)+"_"+at.getY()+"_"+(at.getZ()&15));
    }

    private static Material growthBlock(String id) {
        return switch (id) {
            case "tomato", "white_grapes", "red_grapes" -> Material.SUGAR_CANE;
            case "cabbage" -> Material.CARROTS;
            case "lettuce" -> Material.POTATOES;
            default -> throw new IllegalArgumentException("Unknown regional crop " + id);
        };
    }

    private static boolean cropBlock(String id, Material material) {
        return material == Material.BEETROOTS || material == growthBlock(id) || tallCrop(id) && material == Material.WHEAT;
    }

    private static boolean carrierDrop(Material block, Material drop) {
        return switch (block) {
            case SUGAR_CANE -> drop == Material.SUGAR_CANE;
            case WHEAT -> drop == Material.WHEAT || drop == Material.WHEAT_SEEDS;
            case CARROTS -> drop == Material.CARROT;
            case POTATOES -> drop == Material.POTATO || drop == Material.POISONOUS_POTATO;
            case BEETROOTS -> drop == Material.BEETROOT || drop == Material.BEETROOT_SEEDS;
            default -> false;
        };
    }

    private static boolean tallCrop(String id) {
        return "tomato".equals(id) || "white_grapes".equals(id) || "red_grapes".equals(id);
    }

    private static boolean hasUpperClearance(Block root) {
        return root.getY()+1<root.getWorld().getMaxHeight() && root.getRelative(BlockFace.UP).getType().isAir();
    }

    private static boolean loaded(Block at) {
        return at.getWorld().isChunkLoaded(at.getX()>>4,at.getZ()>>4);
    }

    private static String marked(Block at) {
        if (!loaded(at) || !world(at.getWorld())) return null;
        String id=at.getChunk().getPersistentDataContainer().get(key(at),PersistentDataType.STRING);
        return allowed(id,at.getWorld())?id:null;
    }

    private static Block stalkRoot(Block at) {
        if (at.getY()<=at.getWorld().getMinHeight()) return null;
        if (tallCrop(marked(at)) && at.getType()==Material.SUGAR_CANE) return at;
        var below=at.getRelative(BlockFace.DOWN);
        return below.getType()==Material.SUGAR_CANE && tallCrop(marked(below)) ? below : null;
    }

    private static String crop(ItemStack item, World world) {
        if (item==null || item.isEmpty() || !item.hasItemMeta()) return null;
        var data=item.getItemMeta().getPersistentDataContainer();
        if (data.has(PREVIEW)) return null;
        String identity=data.get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING);
        if(identity==null||!identity.equals(data.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING))) return null;
        boolean seed=identity.endsWith("_seeds");
        String id=seed?identity.substring(0,identity.length()-6):identity;
        String origin=data.get(ItemOrigin.WORLD,PersistentDataType.STRING);
        return allowed(id,world) && (seed?Material.WHEAT_SEEDS:CARRIERS.get(id))==item.getType()
            && WORLDS.get(id).contains(origin==null?"":origin)?id:null;
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void plant(PlayerInteractEvent event) {
        var soil=event.getClickedBlock();
        if (event.getAction()!=Action.RIGHT_CLICK_BLOCK || event.getHand()==null || soil==null || event.getBlockFace()!=BlockFace.UP
            || soil.getType()!=Material.FARMLAND || event.useInteractedBlock()==Event.Result.DENY || event.useItemInHand()==Event.Result.DENY)
            return;
        var seed=event.getItem();
        String id=crop(seed,soil.getWorld());
        if (id==null) return;
        var actor=event.getPlayer();
        if (actor.getGameMode()!=GameMode.SURVIVAL && actor.getGameMode()!=GameMode.CREATIVE) return;
        var at=soil.getRelative(BlockFace.UP);
        if (!loaded(at) || !at.getType().isAir()) return;
        if (tallCrop(id) && !hasUpperClearance(at)) {
            event.setCancelled(true);
            return;
        }
        var prior=at.getState();
        var cropData=growthBlock(id).createBlockData();
        if (tallCrop(id) && !at.canPlace(cropData)) {
            event.setCancelled(true);
            actor.sendMessage("Plant this crop on farmland directly beside water.");
            return;
        }
        var tags=at.getChunk().getPersistentDataContainer();
        tags.set(key(at),PersistentDataType.STRING,id);
        at.setBlockData(cropData,false);
        var place=new BlockPlaceEvent(at,prior,soil,seed.clone(),actor,true,event.getHand());
        customPlaces.add(place);
        try { Bukkit.getPluginManager().callEvent(place); }
        finally { customPlaces.remove(place); }
        var held=actor.getInventory().getItem(event.getHand());
        if (place.isCancelled() || !place.canBuild() || !id.equals(crop(held,soil.getWorld()))
            || !at.getBlockData().equals(cropData) || soil.getType()!=Material.FARMLAND || (tallCrop(id) && !hasUpperClearance(at))) {
            tags.remove(key(at));
            if (at.getBlockData().equals(cropData)) prior.update(true,false);
            event.setCancelled(true);
            return;
        }
        if (actor.getGameMode()==GameMode.SURVIVAL)
            actor.getInventory().setItem(event.getHand(),held.getAmount()==1?null:held.asQuantity(held.getAmount()-1));
        event.setCancelled(true);
        actor.swingHand(event.getHand());
        if (tallCrop(id)) at.getWorld().playSound(at.getLocation().add(.5,.5,.5),Sound.ITEM_CROP_PLANT,SoundCategory.BLOCKS,1,.95f);
        render(at);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void blockNativeSeeds(BlockPlaceEvent event) {
        if(customPlaces.contains(event)) return;
        var at=event.getBlock();
        if (at.getType()==Material.SUGAR_CANE &&
            (at.getRelative(BlockFace.DOWN).getType()==Material.FARMLAND || stalkRoot(at.getRelative(BlockFace.DOWN))!=null)) {
            event.setCancelled(true);
            return;
        }
        var item=event.getItemInHand();
        if(item.getType()!=Material.WHEAT_SEEDS||!item.hasItemMeta()) return;
        String identity=item.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING);
        if(identity!=null&&identity.endsWith("_seeds")&&WORLDS.containsKey(identity.substring(0,identity.length()-6)))
            event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void loot(LootGenerateEvent event) {
        if(event.isPlugin()||!(event.getInventoryHolder() instanceof Chest chest)||!chest.isPlaced()) return;
        var key=event.getLootTable().getKey();
        if(!Set.of("minecraft","dunerealms").contains(key.getNamespace())||!key.getKey().startsWith("chests/")) return;
        var world=chest.getWorld();
        if(!world(world)) return;
        var options=WORLDS.keySet().stream().filter(id->allowed(id,world)).sorted().toList();
        if(options.isEmpty()) return;
        var roll=new java.util.Random(chest.getSeed()^world.getSeed()^(31L*chest.getX()+chest.getY())*31L^chest.getZ());
        if(roll.nextInt(3)==0){
            String seed=options.get(roll.nextInt(options.size()))+"_seeds";
            event.getLoot().add(cooking.item(seed,world.getName()).asQuantity(1+roll.nextInt(3)));
        }
    }

    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void vanillaReplacement(BlockPlaceEvent event) {
        var at=event.getBlock();
        String id = marked(at);
        if (!customPlaces.contains(event) && id != null && !cropBlock(id, event.getBlockReplacedState().getType()))
            at.getChunk().getPersistentDataContainer().remove(key(at));
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void breakBlock(BlockBreakEvent event) {
        var at=event.getBlock();
        String id=marked(at);
        Block root=at.getType()==Material.SUGAR_CANE?stalkRoot(at):null;
        if (id!=null) Bukkit.getScheduler().runTask(plugin, () -> render(at));
        if (event.isCancelled()) return;
        if (root==null) {
            if (id!=null && cropBlock(id,at.getType()) && at.getBlockData() instanceof Ageable crop)
                captureBreak(at,id,crop.getAge()==crop.getMaximumAge(),event);
            return;
        }
        boolean base=root.equals(at);
        Block upper=base&&hasUpperSpace(root)?root.getRelative(BlockFace.UP):null;
        captureBreak(at,marked(root),!base || upper!=null && upper.getType()==Material.SUGAR_CANE,event);
        if (upper!=null&&upper.getType()==Material.SUGAR_CANE) {
            var collapse=new UpperCollapse(root,event);
            collapsing.put(Pos.at(upper),collapse);
            Bukkit.getScheduler().runTaskLater(plugin,()->collapsing.remove(Pos.at(upper),collapse),3);
        }
        Bukkit.getScheduler().runTask(plugin,()->{
            if (!event.isCancelled()&&loaded(at)&&at.getType()!=Material.SUGAR_CANE)
                at.getWorld().playSound(at.getLocation().add(.5,.5,.5),Sound.BLOCK_CROP_BREAK,SoundCategory.BLOCKS,.8f,1);
        });
    }

    private void captureBreak(Block at,String id,boolean mature,BlockBreakEvent event) {
        var position=Pos.at(at);
        var confirmed=new CropBreak(id,at.getType(),mature,event);
        cropBreaks.put(position,confirmed);
        Bukkit.getScheduler().runTask(plugin,()->cropBreaks.remove(position,confirmed));
    }

    private static boolean hasUpperSpace(Block root) {
        return root.getY()+1<root.getWorld().getMaxHeight();
    }

    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void preventDuplicateUpperDrop(ItemSpawnEvent event) {
        var item=event.getEntity();
        if (item.getItemStack().getType()!=Material.SUGAR_CANE||item.getThrower()!=null) return;
        var collapse=collapsing.get(Pos.at(event.getLocation().getBlock()));
        if (collapse!=null&&!collapse.event().isCancelled()&&collapse.root().getType()!=Material.SUGAR_CANE)
            event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void physics(BlockPhysicsEvent event) {
        var at=event.getBlock();
        if (marked(at) != null) Bukkit.getScheduler().runTask(plugin, () -> render(at));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void capStalkGrowth(BlockGrowEvent event) {
        var at=event.getBlock();
        if (event.getNewState().getType()!=Material.SUGAR_CANE||at.getY()<=at.getWorld().getMinHeight()) return;
        var below=at.getRelative(BlockFace.DOWN);
        if (below.getType()!=Material.SUGAR_CANE) return;
        var root=stalkRoot(below);
        if (root!=null&&!root.equals(below)) event.setCancelled(true);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void grow(BlockGrowEvent event) {
        var at=event.getBlock();
        if (marked(at)!=null) Bukkit.getScheduler().runTask(plugin,()->{if(!event.isCancelled())render(at);});
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void harvest(BlockDropItemEvent event) {
        var at=event.getBlock();
        Material carrier = event.getBlockState().getType();
        var confirmed=cropBreaks.remove(Pos.at(at));
        if (confirmed==null || confirmed.carrier()!=carrier || confirmed.event().isCancelled()
            || confirmed.event().getPlayer()!=event.getPlayer()) return;
        String id=confirmed.crop();
        if (id==null || !cropBlock(id, carrier)) return;
        // Reuse the accepted native drop entity, then remove the remaining native crop drops.
        Item product=null;
        for (Item drop : event.getItems()) {
            var type=drop.getItemStack().getType();
            if (carrierDrop(carrier, type)) { product=drop; break; }
        }
        if (product!=null) {
            int amount=confirmed.mature()?3:1;
            var output=cooking.item(id,at.getWorld().getName()).asQuantity(amount);
            final Item selected=product;
            event.getItems().removeIf(drop -> drop != selected && carrierDrop(carrier, drop.getItemStack().getType()));
            selected.setItemStack(output);
        }
        Bukkit.getScheduler().runTask(plugin,()->{if(!event.isCancelled())render(at);});
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void forage(BlockDropItemEvent event) {
        World world=event.getBlock().getWorld();
        if (!world(world) || !Set.of(Material.SHORT_GRASS,Material.TALL_GRASS).contains(event.getBlockState().getType())
            || ThreadLocalRandom.current().nextInt(8)!=0) return;
        var choices=WORLDS.keySet().stream().filter(id->allowed(id,world)).sorted().toList();
        boolean ordos=world.getName().equals("sigma_draconis_iv");
        if (choices.isEmpty()) return;
        for (Item drop : event.getItems()) if (drop.getItemStack().getType()==Material.WHEAT_SEEDS) {
            var random=ThreadLocalRandom.current();
            if (ordos && random.nextBoolean()) drop.setItemStack(new ItemStack(Material.POTATO));
            else drop.setItemStack(cooking.item(choices.get(random.nextInt(choices.size()))+"_seeds",world.getName()).asOne());
            return;
        }
    }

    @EventHandler
    public void viewChunk(PlayerChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        if (!world(chunk.getWorld())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            var player = event.getPlayer();
            if (!player.isOnline() || player.getWorld() != chunk.getWorld() || !chunk.isLoaded()
                || !chunk.getWorld().getPlayersSeeingChunk(chunk).contains(player)) return;
            forEachCrop(chunk, at -> {
                String id = marked(at);
                if (id != null && !tallCrop(id) && cropBlock(id, at.getType()))
                    player.sendBlockChange(at.getLocation(), hiddenCrop);
            });
        });
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (world(event.getWorld())) queued.addLast(event.getChunk());
    }

    @EventHandler public void unload(ChunkUnloadEvent event) {
        var chunk=event.getChunk();
        queued.remove(chunk);
        var iterator=skins.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry=iterator.next();
            var pos=entry.getKey();
            if (pos.world().equals(event.getWorld().getUID()) && pos.x()>>4==chunk.getX() && pos.z()>>4==chunk.getZ()) {
                entry.getValue().remove();
                iterator.remove();
            }
        }
    }

    private void restore() {
        for(int i=0;i<2&&!queued.isEmpty();i++) {
            var chunk=queued.removeFirst();
            if (!chunk.isLoaded()) continue;
            forEachCrop(chunk, this::render);
        }
    }

    private void forEachCrop(Chunk chunk, java.util.function.Consumer<Block> action) {
        for (NamespacedKey key : chunk.getPersistentDataContainer().getKeys()) {
            if (!key.getNamespace().equals("dunerealms") || !key.getKey().startsWith(PREFIX)) continue;
            String[] fields=key.getKey().substring(PREFIX.length()).split("_");
            if(fields.length!=3)continue;
            try {
                int x=Integer.parseInt(fields[0]),y=Integer.parseInt(fields[1]),z=Integer.parseInt(fields[2]);
                if(x>=0&&x<16&&z>=0&&z<16&&y>=chunk.getWorld().getMinHeight()&&y<chunk.getWorld().getMaxHeight())
                    action.accept(chunk.getBlock(x,y,z));
            } catch(NumberFormatException ignored) { }
        }
    }

    private void render(Block at) {
        if(!loaded(at))return;
        var position=Pos.at(at);
        String id=marked(at);
        var old=skins.get(position);
        if(id==null||!cropBlock(id,at.getType())||!(at.getBlockData() instanceof Ageable age)){
            if(old!=null){old.remove();skins.remove(position);showCarrier(at, at.getBlockData());}
            if(id!=null)at.getChunk().getPersistentDataContainer().remove(key(at));
            return;
        }
        if (tallCrop(id)) {
            if (old!=null) { old.remove(); skins.remove(position); }
            return;
        }
        int stage = age.getAge() * 3 / age.getMaximumAge();
        showCarrier(at, hiddenCrop);
        if(old!=null&&old.age()==stage&&old.crop().equals(id)&&old.display().isValid())return;
        if(old!=null)old.remove();
        var stack=new ItemStack(Material.WHEAT_SEEDS);
        stack.editMeta(meta->meta.setItemModel(new NamespacedKey("dunerealms","crops/"+id+"_"+stage)));
        double y = at.getY() + .5;
        var location=new Location(at.getWorld(),at.getX()+.5,y,at.getZ()+.5);
        var display=at.getWorld().spawn(location,ItemDisplay.class,entity->{
            entity.setItemStack(stack);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setTransformation(new Transformation(new Vector3f(),new Quaternionf(),new Vector3f(1,1,1),new Quaternionf()));
            entity.setPersistent(false);
            entity.setViewRange(.6f);
        });
        skins.put(position,new Skin(display,stage,id));
    }

    private void showCarrier(Block at, BlockData visual) {
        for (var player : at.getWorld().getPlayersSeeingChunk(at.getChunk()))
            player.sendBlockChange(at.getLocation(), visual);
    }

}
