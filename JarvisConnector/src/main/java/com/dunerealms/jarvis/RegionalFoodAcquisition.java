package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Item;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

final class RegionalFoodAcquisition implements Listener {
    static final List<String> STRAWBERRY_WORLDS = List.of(
        "arrakis", "caladan", "giedi_prime", "kaitain", "sigma_draconis_iv", "salusa_secundus"
    );
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final Map<UUID,Milk> milking=new HashMap<>();
    private record Milk(org.bukkit.entity.Cow source,EquipmentSlot hand, String product) {}

    RegionalFoodAcquisition(Plugin plugin,RegionalCooking cooking){
        this.plugin=plugin;
        this.cooking=cooking;
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    private static boolean mooshroomWorld(World world){
        return world.getEnvironment()==World.Environment.NORMAL&&java.util.Set.of("kaitain","sigma_draconis_iv").contains(world.getName());
    }

    private static boolean mutatedCowWorld(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && world.getName().equals("giedi_prime");
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void death(EntityDeathEvent event){
        var entity=event.getEntity();
        if(entity.hasMetadata("NPC"))return;
        World world=entity.getWorld();
        if (entity instanceof Frog frog && dropSandtrout(event, frog)) return;
        String id;
        Material raw,cooked;
        if (entity instanceof org.bukkit.entity.Cow && mutatedCowWorld(world) && cooking.product("mutated_beef") != null) {
            id="mutated_beef";raw=Material.BEEF;cooked=Material.COOKED_BEEF;
        }else if(entity instanceof MushroomCow&&mooshroomWorld(world)){
            id="mooshroom_cuts";raw=Material.BEEF;cooked=Material.COOKED_BEEF;
        }else if(entity.getType()==EntityType.HOGLIN&&world.getEnvironment()==World.Environment.NETHER
                  &&world.getName().equals("giedi_prime_nether")){
            id="hoglin_cuts";raw=Material.PORKCHOP;cooked=Material.COOKED_PORKCHOP;
        }else return;
        var drops=event.getDrops();
        var replaced=new ArrayList<ItemStack>();
        for(ItemStack item:drops){
            if(item.getType()!=raw&&item.getType()!=cooked){replaced.add(item);continue;}
            var product=cooking.item(id,world.getName());
            product.setAmount(item.getAmount());
            replaced.add(product);
        }
        drops.clear();drops.addAll(replaced);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void seaCatch(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH || !(event.getCaught() instanceof Item catchItem)) return;
        var hook = event.getHook().getLocation();
        var world = hook.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) return;
        if (world.getName().equals("caladan")) {
            caladanFishingBonus(event, catchItem);
            return;
        }
        Material material = catchItem.getItemStack().getType();
        if (material != Material.COD && material != Material.SALMON && material != Material.TROPICAL_FISH
            && material != Material.PUFFERFISH) return;
        int roll = ThreadLocalRandom.current().nextInt(100);
        boolean ocean = hook.getBlock().getBiome().getKey().getKey().endsWith("ocean");
        String id = switch (world.getName()) {
            case "kaitain" -> !ocean ? null : roll < 4 ? "rock_lobster" : roll < 15 ? "coastal_shrimp"
                : roll < 25 ? "reef_oysters" : roll < 30 ? "kaitain_caviar" : null;
            case "sigma_draconis_iv" -> ocean && roll < 15 ? "reef_oysters"
                : material == Material.SALMON && roll < 65 ? "ordos_wild_salmon" : null;
            case "arrakis" -> !sietchTabr(hook.getBlock()) ? null : roll < 12 ? "spice_shrimp"
                : roll < 19 ? "spice_trout" : roll < 22 ? "spice_roggevleugel" : null;
            default -> null;
        };
        if (id != null && cooking.product(id) != null)
            catchItem.setItemStack(cooking.item(id, world.getName()).asOne());
    }


    private static boolean sietchTabr(Block hook) {
        // Use the documented Sietch Tabr core chunks, excluding the terrain-preservation buffer.
        int chunkX = hook.getX() >> 4;
        int chunkZ = hook.getZ() >> 4;
        return chunkX >= 46 && chunkX <= 52 && chunkZ >= 88 && chunkZ <= 92;
    }

    private void caladanFishingBonus(PlayerFishEvent event, Item vanillaCatch) {
        var random = ThreadLocalRandom.current();
        int count = 1 + random.nextInt(2);
        var rewards = new ArrayList<ItemStack>(count);
        for (int i = 0; i < count; i++) {
            int roll = random.nextInt(26);
            String id = roll < 4 ? "rock_lobster" : roll < 15 ? "coastal_shrimp" : roll < 25 ? "reef_oysters" : "caladan_caviar";
            if (cooking.product(id) != null) rewards.add(cooking.item(id, "caladan").asOne());
        }
        if (rewards.isEmpty()) return;
        // The native fishing hook launches the catch after PlayerFishEvent returns.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (event.isCancelled()) return;
            if (!vanillaCatch.isValid()) {
                Player player = event.getPlayer();
                if (player.isOnline() && player.getWorld().equals(vanillaCatch.getWorld())) {
                    for (ItemStack reward : rewards) player.getWorld().dropItem(player.getLocation(), reward);
                }
                return;
            }
            var at = vanillaCatch.getLocation();
            var velocity = vanillaCatch.getVelocity();
            for (ItemStack reward : rewards) {
                at.getWorld().dropItem(at, reward, item -> item.setVelocity(velocity));
            }
        });
    }
    private boolean dropSandtrout(EntityDeathEvent event, Frog frog) {
        var world = frog.getWorld();
        if (!world.getName().equals("arrakis") || world.getEnvironment() != World.Environment.NORMAL
            || cooking.product("sandtrout_meat") == null) return false;
        Long birth = frog.getPersistentDataContainer().get(new NamespacedKey("dunecore", "little_maker_birth"), PersistentDataType.LONG);
        if (birth == null) return false;
        var core = Bukkit.getPluginManager().getPlugin("DuneCore");
        if (!(core instanceof org.bukkit.plugin.java.JavaPlugin nativeCore)) return false;
        double hours = nativeCore.getConfig().getDouble("sandworms.life.sandtrout-hours", 1);
        if (!Double.isFinite(hours) || hours <= 0) hours = 1;
        long age = System.currentTimeMillis() - birth;
        if (age >= 0 && age < hours * 3_600_000) {
            event.getDrops().clear();
            event.getDrops().add(cooking.item("sandtrout_meat", "arrakis").asOne());
        }
        return true;
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void beginMilk(PlayerInteractEntityEvent event){
        if (!(event.getRightClicked() instanceof org.bukkit.entity.Cow source) || !source.isAdult()
            || source.hasMetadata("NPC")
            || event.getPlayer().getInventory().getItem(event.getHand()).getType() != Material.BUCKET) return;
        String product;
        if (mutatedCowWorld(source.getWorld())) product = "polluted_milk";
        else if (source instanceof MushroomCow && mooshroomWorld(source.getWorld())) product = "mooshroom_milk";
        else return;
        if (cooking.product(product) == null) return;
        UUID player=event.getPlayer().getUniqueId();
        var intent=new Milk(source,event.getHand(),product);
        milking.put(player,intent);
        Bukkit.getScheduler().runTask(plugin,()->milking.remove(player,intent));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void fillMilk(PlayerBucketFillEvent event){
        if(event.getItemStack()==null||event.getItemStack().getType()!=Material.MILK_BUCKET)return;
        var intent=milking.remove(event.getPlayer().getUniqueId());
        if(intent==null||intent.hand()!=event.getHand()||!intent.source().isValid()
            ||!intent.source().getLocation().getBlock().equals(event.getBlockClicked()))return;
        event.setItemStack(cooking.item(intent.product(),intent.source().getWorld().getName()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void harvestStrawberries(PlayerHarvestBlockEvent event) {
        Block bush = event.getHarvestedBlock();
        if (bush.getType() == Material.SWEET_BERRY_BUSH && !RegionalCrops.managedCrop(bush)
            && event.getItemsHarvested().stream().anyMatch(RegionalFoodAcquisition::sweetBerry)) {
            ItemStack strawberry = strawberryDrop(bush.getWorld());
            if (strawberry != null) event.getItemsHarvested().add(strawberry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breakBerryBush(BlockDropItemEvent event) {
        if (event.getBlockState().getType() != Material.SWEET_BERRY_BUSH
            || event.getItems().stream().noneMatch(drop -> sweetBerry(drop.getItemStack()))) return;
        ItemStack strawberry = strawberryDrop(event.getBlock().getWorld());
        if (strawberry != null) event.getBlock().getWorld().dropItemNaturally(
            event.getBlock().getLocation().add(.5, .3, .5), strawberry);
    }

    private static boolean sweetBerry(ItemStack stack) {
        return stack.getType() == Material.SWEET_BERRIES && !stack.hasItemMeta();
    }

    private ItemStack strawberryDrop(World world) {
        if (world.getEnvironment() != World.Environment.NORMAL || !STRAWBERRY_WORLDS.contains(world.getName())
            || cooking.product("strawberries") == null || !ThreadLocalRandom.current().nextBoolean()) return null;
        return cooking.item("strawberries", world.getName()).asOne();
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void forage(LeavesDecayEvent event){
        var block=event.getBlock();World world=block.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL
            || !(block.getBlockData() instanceof Leaves leaves) || leaves.isPersistent()) return;
        String product;
        if (block.getType() == Material.CHERRY_LEAVES && cooking.product("coffee_beans") != null
            && (world.getName().equals("caladan") || world.getName().equals("kaitain"))) {
            product = "coffee_beans";
        } else if (world.getName().equals("caladan")
            && (block.getType() == Material.OAK_LEAVES || block.getType() == Material.BIRCH_LEAVES)) {
            product = "hazelnuts";
        } else return;
        if (ThreadLocalRandom.current().nextDouble() >= .02) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!event.isCancelled() && world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && block.getType().isAir()) {
                world.dropItemNaturally(block.getLocation().add(.5, .5, .5), cooking.item(product, world.getName()));
            }
        });
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void consumed(PlayerItemConsumeEvent event){
        var data=event.getItem().getItemMeta().getPersistentDataContainer();
        String id=data.get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING);
        if(id==null||!id.equals(data.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING)))return;
        var row=cooking.product(id);
        if (row == null || row.serving() == null) return;
        if ("brew".equals(row.station())) {
            if (FoodWorkshops.variants(cooking, id).stream().noneMatch(prototype -> prototype.isSimilar(event.getItem()))) return;
            Player player = event.getPlayer();
            boolean melange = "melange_espresso".equals(id);
            int amplifier = melange ? 1 : 0;
            int ticks = melange ? 6000 : 600;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline() || event.isCancelled() || (player.getGameMode() != GameMode.SURVIVAL
                    && player.getGameMode() != GameMode.ADVENTURE)) return;
                PotionEffect current = player.getPotionEffect(PotionEffectType.HASTE);
                if (current != null && (current.getAmplifier() > amplifier
                    || current.getAmplifier() == amplifier && current.getDuration() >= ticks)) return;
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, ticks, amplifier));
            });
            return;
        }
        if (row.serving().intoxicationChance() == 0) return;
        if(cooking.ingredientVariants(id).stream().noneMatch(prototype->prototype.isSimilar(event.getItem())))return;
        Player player=event.getPlayer();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline()||event.isCancelled()||!survivalWorld(player)
                ||ThreadLocalRandom.current().nextInt(100)>=row.serving().intoxicationChance())return;
            player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA,row.serving().intoxicationSeconds()*20,0));
        });
    }

    private static boolean survivalWorld(Player player){
        if(player.getGameMode()!=GameMode.SURVIVAL&&player.getGameMode()!=GameMode.ADVENTURE)return false;
        String name=player.getWorld().getName();
        return ItemOrigin.label(name)!=null&&!name.startsWith("lobby")&&!name.equals("guild_lobby");
    }
}
