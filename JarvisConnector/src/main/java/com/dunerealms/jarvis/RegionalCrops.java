package com.dunerealms.jarvis;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.math.Position;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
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
import org.bukkit.block.data.Bisected;
import org.bukkit.entity.Item;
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
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.block.data.type.Tripwire;

/** Regional crop identity, native growth, stage models, and confirmed regional harvests. */
final class RegionalCrops implements Listener {
    private static final String PREFIX = "regional_crop_";
    private static final long GRAPE_REGROWTH = 9600;
    private static final Map<String, Material> MATURE_STALKS = Map.of(
        "tomato",Material.ROSE_BUSH,"red_grapes",Material.LILAC,"white_grapes",Material.PEONY);
    private static RegionalCrops active;
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Map<String, Set<String>> WORLDS = Map.of(
        "tomato", Set.of("caladan","kaitain"),
        "lettuce", Set.of("caladan","kaitain","sigma_draconis_iv","giedi_prime"),
        "cabbage", Set.of("sigma_draconis_iv"),
        "white_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "red_grapes", Set.of("caladan","kaitain","sigma_draconis_iv"),
        "witloof", Set.of("caladan"));
    static Set<String> origins(String id) { return WORLDS.getOrDefault(id, Set.of()); }
    private static final Map<String, Material> CARRIERS = Map.of(
        "tomato", Material.BEETROOT, "lettuce", Material.KELP, "cabbage", Material.DRIED_KELP,
        "white_grapes", Material.GLOW_BERRIES, "red_grapes", Material.SWEET_BERRIES,
        "witloof", Material.CARROT);
    private record Pos(UUID world, int x, int y, int z) {
        static Pos at(Block b) { return new Pos(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ()); }
    }
    private record UpperCollapse(Block root, BlockBreakEvent event) {}
    private record CropBreak(String crop, Material carrier, boolean mature, BlockBreakEvent event) {}

    private static final List<String> VISUAL_IDS=List.of("tomato","lettuce","cabbage","white_grapes","red_grapes","witloof");
    private static final List<BlockFace> VISUAL_BITS=List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST);
    private final BlockData[] visuals = new BlockData[31];
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private RaidWorldGuard guards;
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
        if (identity==null || !identity.equals(marked(target)) || !cropBlock(identity,target.getType())) return null;
        if (!seed.getItemMeta().getPersistentDataContainer().has(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING)
            || !seed.getItemMeta().getPersistentDataContainer().get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING).equals(identity+"_seeds")) return null;
        Block soil=target.getRelative(BlockFace.DOWN);
        if (!(soil.getBlockData() instanceof org.bukkit.block.data.type.Farmland farmland) || farmland.getMoisture()==0) return null;
        Block upper=target.getRelative(BlockFace.UP);
        boolean vertical=tallCrop(identity);
        if (vertical) {
            if (!stalkSegment(target.getType()) || upper.getType()!=target.getType()) return null;
        } else if (!(target.getBlockData() instanceof Ageable age) || age.getAge()!=age.getMaximumAge()) return null;
        if (grape(identity)) return null;
        var result=crops.cooking.item(identity,target.getWorld().getName()).asQuantity(3);
        if (replant) {
            if (vertical) upper.setType(Material.AIR,false);
            target.setBlockData(growthBlock(identity).createBlockData(),false);
            Bukkit.getScheduler().runTask(crops.plugin,()->crops.render(target));
        }
        return result;
    }

    private RegionalCrops(Plugin plugin, RegionalCooking cooking) {
        this.plugin=plugin;
        this.cooking=cooking;
        for(int i=0;i<visuals.length;i++){
            var wire=(Tripwire)Material.TRIPWIRE.createBlockData();
            wire.setAttached(false);
            wire.setDisarmed(true);
            wire.setPowered(i>=16);
            for(int bit=0;bit<VISUAL_BITS.size();bit++) wire.setFace(VISUAL_BITS.get(bit),(i&(1<<bit))!=0);
            visuals[i]=wire;
        }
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

    private static NamespacedKey fruitKey(Block at) {
        return new NamespacedKey("dunerealms","grape_ripe_"+(at.getX()&15)+"_"+at.getY()+"_"+(at.getZ()&15));
    }

    private static boolean grape(String id) { return "white_grapes".equals(id) || "red_grapes".equals(id); }

    private static boolean ripe(Block at) {
        return at.getWorld().getFullTime()>=at.getChunk().getPersistentDataContainer()
            .getOrDefault(fruitKey(at),PersistentDataType.LONG,0L);
    }

    private void pickGrapes(Block root) {
        root.getChunk().getPersistentDataContainer().set(fruitKey(root),PersistentDataType.LONG,
            root.getWorld().getFullTime()+GRAPE_REGROWTH);
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(loaded(root)&&grape(marked(root)))render(root);
        },GRAPE_REGROWTH);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void pickVine(PlayerInteractEvent event) {
        Block at=event.getClickedBlock();
        if (at==null || event.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND
            || event.getAction()!=Action.RIGHT_CLICK_BLOCK || !stalkSegment(at.getType())) return;
        // Vanilla may pre-deny an empty hand on a decorative block. The custom harvest event and plot checks gate picking.
        if (event.getItem()!=null && !event.getItem().isEmpty()
            && (event.useInteractedBlock()==Event.Result.DENY || event.useItemInHand()==Event.Result.DENY)) return;
        Block root=stalkRoot(at);
        if (root==null || !hasUpperSpace(root)) return;
        String identity=marked(root);
        if (!grape(identity)) return;
        Block upper=root.getRelative(BlockFace.UP);
        if (upper.getType()!=root.getType() || !ripe(root)) return;
        var player=event.getPlayer();
        if (player.getGameMode()!=GameMode.SURVIVAL) return;
        if (guards==null) {
            try { guards=new RaidWorldGuard(); }
            catch (Exception unavailable) { return; }
        }
        if (!guards.harvest(player,root) || !guards.harvest(player,upper)) return;
        var items=new ArrayList<ItemStack>();
        items.add(cooking.item(identity,root.getWorld().getName()).asQuantity(3));
        var picked=new PlayerHarvestBlockEvent(player,at,event.getHand(),items);
        Bukkit.getPluginManager().callEvent(picked);
        event.setCancelled(true);
        // Paper resends native blocks after a cancelled interaction. Repaint after that resend.
        Bukkit.getScheduler().runTask(plugin, () -> render(root));
        if(picked.isCancelled() || picked.getItemsHarvested().isEmpty() || !identity.equals(marked(root))
            || !ripe(root) || root.getType()!=upper.getType() || !stalkSegment(root.getType())) return;
        pickGrapes(root);
        for(var item:picked.getItemsHarvested()) at.getWorld().dropItemNaturally(at.getLocation().add(.5,.4,.5),item);
        at.getWorld().playSound(at.getLocation(),"block.sweet_berry_bush.pick_berries",SoundCategory.BLOCKS,1,1);
        player.swingHand(event.getHand());
    }

    private static Material growthBlock(String id) {
        return switch (id) {
            case "tomato", "white_grapes", "red_grapes" -> Material.WHEAT;
            case "cabbage", "witloof" -> Material.CARROTS;
            case "lettuce" -> Material.POTATOES;
            default -> throw new IllegalArgumentException("Unknown regional crop " + id);
        };
    }

    private static boolean cropBlock(String id, Material material) {
        return material == Material.BEETROOTS || material == growthBlock(id)
            || tallCrop(id) && (material==Material.SUGAR_CANE || material==MATURE_STALKS.get(id));
    }

    private static boolean stalkSegment(Material material) {
        return material==Material.SUGAR_CANE || MATURE_STALKS.containsValue(material);
    }

    private static boolean carrierDrop(Material block, Material drop) {
        return switch (block) {
            case SUGAR_CANE -> drop == Material.SUGAR_CANE;
            case ROSE_BUSH, LILAC, PEONY -> drop == block;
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
        if (tallCrop(marked(at)) && stalkSegment(at.getType())) return at;
        var below=at.getRelative(BlockFace.DOWN);
        return below.getType()==at.getType() && stalkSegment(below.getType()) && tallCrop(marked(below)) ? below : null;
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
        if (soil!=null && MATURE_STALKS.containsValue(soil.getType()) && event.getAction()==Action.RIGHT_CLICK_BLOCK
            && event.getItem()!=null && event.getItem().getType()==Material.BONE_MEAL && stalkRoot(soil)!=null) {
            event.setCancelled(true);
            return;
        }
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
        if (tallCrop(id) && (!hydrated(soil) || !at.canPlace(cropData))) {
            event.setCancelled(true);
            actor.sendMessage("Plant this crop on hydrated farmland.");
            return;
        }
        var tags=at.getChunk().getPersistentDataContainer();
        tags.set(key(at),PersistentDataType.STRING,id);
        tags.remove(fruitKey(at));
        at.setBlockData(cropData,false);
        var place=new BlockPlaceEvent(at,prior,soil,seed.clone(),actor,true,event.getHand());
        customPlaces.add(place);
        try { Bukkit.getPluginManager().callEvent(place); }
        finally { customPlaces.remove(place); }
        var held=actor.getInventory().getItem(event.getHand());
        if (place.isCancelled() || !place.canBuild() || !id.equals(crop(held,soil.getWorld()))
            || !at.getBlockData().equals(cropData) || soil.getType()!=Material.FARMLAND
            || (tallCrop(id) && (!hasUpperClearance(at) || !hydrated(soil)))) {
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
        Bukkit.getScheduler().runTask(plugin,()->render(at));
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
        Block root=stalkSegment(at.getType())?stalkRoot(at):null;
        if (id!=null) Bukkit.getScheduler().runTask(plugin, () -> render(at));
        if (event.isCancelled()) return;
        if (root==null) {
            if (id!=null && cropBlock(id,at.getType()) && at.getBlockData() instanceof Ageable crop)
                captureBreak(at,id,crop.getAge()==crop.getMaximumAge(),event);
            return;
        }
        boolean base=root.equals(at);
        Block upper=base&&hasUpperSpace(root)?root.getRelative(BlockFace.UP):null;
        String identity=marked(root);
        boolean fruiting=!grape(identity)||ripe(root);
        captureBreak(at,fruiting?identity:identity+"_seeds",!base || upper!=null && upper.getType()==root.getType(),event);
        if (upper!=null&&upper.getType()==Material.SUGAR_CANE) {
            var collapse=new UpperCollapse(root,event);
            collapsing.put(Pos.at(upper),collapse);
            Bukkit.getScheduler().runTaskLater(plugin,()->collapsing.remove(Pos.at(upper),collapse),3);
        }
        Bukkit.getScheduler().runTask(plugin,()->{
            if (!event.isCancelled()&&loaded(at)&&!stalkSegment(at.getType()))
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

    private static boolean hydrated(Block soil) {
        return soil.getBlockData() instanceof org.bukkit.block.data.type.Farmland farmland && farmland.getMoisture()>0;
    }

    private void promoteStalk(Block root) {
        if (!loaded(root) || root.getType()!=Material.WHEAT || !tallCrop(marked(root)) || !hasUpperClearance(root)
            || !hydrated(root.getRelative(BlockFace.DOWN)) || !(root.getBlockData() instanceof Ageable age)
            || age.getAge()!=age.getMaximumAge()) return;
        var lower=(Bisected)MATURE_STALKS.get(marked(root)).createBlockData();
        lower.setHalf(Bisected.Half.BOTTOM);
        if (!root.canPlace(lower)) return;
        var upper=root.getRelative(BlockFace.UP);
        var top=(Bisected)lower.clone();
        top.setHalf(Bisected.Half.TOP);
        var proposal=upper.getState();
        proposal.setBlockData(top);
        var grow=new BlockGrowEvent(upper,proposal);
        Bukkit.getPluginManager().callEvent(grow);
        if (grow.isCancelled() || !upper.getType().isAir() || !root.getBlockData().equals(age)
            || !hydrated(root.getRelative(BlockFace.DOWN))) return;
        root.setBlockData(lower,false);
        upper.setBlockData(top,false);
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
        if (marked(at)!=null) Bukkit.getScheduler().runTask(plugin,()->{
            if (!event.isCancelled()) {
                promoteStalk(at);
                render(at);
            }
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void harvest(BlockDropItemEvent event) {
        var at=event.getBlock();
        Material carrier = event.getBlockState().getType();
        var confirmed=cropBreaks.remove(Pos.at(at));
        if (confirmed==null || confirmed.carrier()!=carrier || confirmed.event().isCancelled()
            || confirmed.event().getPlayer()!=event.getPlayer()) return;
        String id=confirmed.crop();
        boolean seed=id!=null && id.endsWith("_seeds");
        if (id==null || !cropBlock(seed?id.substring(0,id.length()-6):id, carrier)) return;
        // Reuse the accepted native drop entity, then remove the remaining native crop drops.
        Item product=null;
        for (Item drop : event.getItems()) {
            var type=drop.getItemStack().getType();
            if (carrierDrop(carrier, type)) { product=drop; break; }
        }
        if (product!=null) {
            int amount=!seed&&confirmed.mature()?3:1;
            var output=cooking.item(id,at.getWorld().getName()).asQuantity(amount);
            final Item selected=product;
            event.getItems().removeIf(drop -> drop != selected && carrierDrop(carrier, drop.getItemStack().getType()));
            selected.setItemStack(output);
        } else if (MATURE_STALKS.containsValue(carrier)) {
            Bukkit.getScheduler().runTask(plugin,()->{
                if (!event.isCancelled() && confirmed.event().isDropItems() && loaded(at) && at.getType()!=carrier)
                    at.getWorld().dropItemNaturally(at.getLocation().add(.5,.2,.5),
                        cooking.item(id,at.getWorld().getName()).asQuantity(!seed&&confirmed.mature()?3:1));
            });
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
            forEachCrop(chunk, at -> visual(at,player));
        });
    }

    @EventHandler
    public void packLoaded(PlayerResourcePackStatusEvent event) {
        if (event.getStatus()!=PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) return;
        var player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> repaintVisibleCrops(player));
    }

    @EventHandler
    public void joined(PlayerJoinEvent event) {
        var player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> repaintVisibleCrops(player), 60L);
    }

    private void repaintVisibleCrops(org.bukkit.entity.Player player) {
        if (!player.isOnline() || !world(player.getWorld())) return;
        var world = player.getWorld();
        for (var chunk : world.getLoadedChunks()) {
            if (world.getPlayersSeeingChunk(chunk).contains(player)) {
                forEachCrop(chunk, at -> visual(at, player));
            }
        }
    }

    @EventHandler public void load(ChunkLoadEvent event) {
        if (world(event.getWorld())) queued.addLast(event.getChunk());
    }

    @EventHandler public void unload(ChunkUnloadEvent event) {
        queued.remove(event.getChunk());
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
        String id=marked(at);
        if(id==null||!cropBlock(id,at.getType())){
            if(id!=null)at.getChunk().getPersistentDataContainer().remove(key(at));
            if(id!=null)at.getChunk().getPersistentDataContainer().remove(fruitKey(at));
            return;
        }
        for (var player:at.getWorld().getPlayersSeeingChunk(at.getChunk())) visual(at,player);
    }

    private void visual(Block at,org.bukkit.entity.Player player) {
        String id=marked(at);
        if(id==null)return;
        int index=VISUAL_IDS.indexOf(id);
        // The proxy delivers the Java pack during configuration, before backend pack status is available.
        // Keep native plant carriers for Floodgate players, including proxy-only Floodgate UUIDs.
        if (index < 0 || !cropBlock(id, at.getType()) || player.getUniqueId().getMostSignificantBits() == 0
            || FloodgateViewer.bedrock(player)) return;
        boolean vertical=tallCrop(id) && stalkSegment(at.getType());
        int stage=at.getBlockData() instanceof Ageable age?age.getAge()*3/age.getMaximumAge():3;
        boolean bare=vertical && grape(id) && !ripe(at);
        int lowerIndex=bare?(id.equals("white_grapes")?23:24):id.equals("witloof")?27+stage:index*4+(vertical?3:stage);
        if (vertical && hasUpperSpace(at)) {
            Block upper = at.getRelative(BlockFace.UP);
            if (upper.getType() == at.getType()) {
                int upperIndex = switch (id) {
                    case "tomato" -> 20;
                    case "white_grapes" -> bare ? 25 : 21;
                    case "red_grapes" -> bare ? 26 : 22;
                    default -> throw new IllegalStateException("Unknown tall crop: " + id);
                };
                // A section update sends both halves together, avoiding intermediate carrier states.
                player.sendMultiBlockChange(Map.of(
                    Position.block(at.getX(), at.getY(), at.getZ()), visuals[lowerIndex],
                    Position.block(upper.getX(), upper.getY(), upper.getZ()), visuals[upperIndex]));
                return;
            }
        }
        player.sendBlockChange(at.getLocation(), visuals[lowerIndex]);
    }

}
