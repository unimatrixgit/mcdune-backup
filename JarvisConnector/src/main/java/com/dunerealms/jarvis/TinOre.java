package com.dunerealms.jarvis;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.*;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.plugin.Plugin;

/**
 * Tin ore is the reserved X axis state of infested deepslate.
 * Mining it with a suitable tool yields Raw Tin (fortune applies like other ores); silk touch keeps the block.
 */
final class TinOre implements Listener {
    static final Material CARRIER = Material.INFESTED_DEEPSLATE;
    static boolean ore(org.bukkit.block.Block b) {
        return b.getType() == CARRIER && b.getBlockData() instanceof org.bukkit.block.data.Orientable o
            && o.getAxis() == org.bukkit.Axis.X;
    }

    @EventHandler(priority=EventPriority.HIGH, ignoreCancelled=true)
    public void place(org.bukkit.event.block.BlockPlaceEvent event) {
        var b = event.getBlockPlaced();
        if (b.getType()!=CARRIER) return;
        var state = (org.bukkit.block.data.Orientable)b.getBlockData();
        var meta = event.getItemInHand().getItemMeta();
        boolean tin = meta != null && new NamespacedKey("dunerealms","tin/tin_ore").equals(meta.getItemModel());
        if (!tin && state.getAxis()!=org.bukkit.Axis.X) return;
        state.setAxis(tin ? org.bukkit.Axis.X : org.bukkit.Axis.Y);
        b.setBlockData(state,false);
    }

    @EventHandler(ignoreCancelled=true)
    public void protectOre(org.bukkit.event.entity.EntityChangeBlockEvent event) {
        if (event.getEntityType()==org.bukkit.entity.EntityType.SILVERFISH && (ore(event.getBlock())
            || event.getBlockData() instanceof org.bukkit.block.data.Orientable o
            && event.getTo()==CARRIER && o.getAxis()==org.bukkit.Axis.X)) event.setCancelled(true);
    }

    private final RegionalCooking cooking;

    TinOre(Plugin plugin, RegionalCooking cooking) {
        this.cooking = cooking;
        registerRawStorage(plugin);
        Bukkit.getPluginManager().registerEvents(new ResourceExperience(), plugin);
        registerStorage(plugin);
        org.bukkit.Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    static final Material RAW_CARRIER = Material.POLISHED_BASALT;
    private static final NamespacedKey RAW_KEY = new NamespacedKey("dunetekkit","raw_tin_block");
    private static final NamespacedKey RAW_MODEL = new NamespacedKey("dunerealms","tin/raw_tin_block");

    static boolean rawBlock(ItemStack item) {
        if (item == null || (item.getType()!=RAW_CARRIER && item.getType()!=Material.ECHO_SHARD)
                || !item.hasItemMeta()) return false;
        var meta=item.getItemMeta();
        var tags=meta.getPersistentDataContainer();
        return RAW_MODEL.equals(meta.getItemModel())
            && !tags.has(new NamespacedKey("dunerealms","preview_only"))
            && Byte.valueOf((byte)1).equals(tags.get(RAW_KEY,org.bukkit.persistence.PersistentDataType.BYTE));
    }

    static ItemStack rawBlockItem(int amount) {
        var block = new ItemStack(RAW_CARRIER,amount);
        block.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey("dunerealms", "tin/raw_tin_block"));
            meta.displayName(net.kyori.adventure.text.Component.text("Block of Raw Tin"));
            meta.getPersistentDataContainer().set(new NamespacedKey("dunetekkit", "raw_tin_block"),
                org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        });
        return block;
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void upgradeLegacy(org.bukkit.event.player.PlayerInteractEvent event) {
        if (event.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || event.getHand()==null
                || event.getMaterial()!=Material.ECHO_SHARD || !rawBlock(event.getItem())) return;
        var inventory=event.getPlayer().getInventory();
        var held=inventory.getItem(event.getHand());
        if (!event.getItem().equals(held)) return;
        event.setCancelled(true);
        inventory.setItem(event.getHand(),held.withType(RAW_CARRIER));
        event.getPlayer().sendMessage("Raw tin block updated. Right-click again to place.");
    }

    private void registerRawStorage(Plugin plugin) {
        var block=rawBlockItem(1);
        var pack = new ShapedRecipe(new NamespacedKey("dunetekkit", "raw_tin_block"), block);
        pack.shape("RRR", "RRR", "RRR");
        pack.setIngredient('R', new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "raw_tin")));
        var raw = cooking.item("raw_tin", FoodWorkshops.server(plugin)).clone();
        raw.setAmount(9);
        var unpack = new ShapelessRecipe(new NamespacedKey("dunetekkit", "raw_tin_block_unpack"), raw);
        try {
            var factory=RecipeChoice.class.getMethod("predicateChoice",java.util.function.Predicate.class,ItemStack.class);
            java.util.function.Predicate<ItemStack> matches=TinOre::rawBlock;
            unpack.addIngredient((RecipeChoice)factory.invoke(null,matches,block));
        } catch(NoSuchMethodException legacy) {
            unpack.addIngredient(new RecipeChoice.ExactChoice(block,block.withType(Material.ECHO_SHARD)));
        } catch(ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot register raw tin unpacking",error);
        }
        if (!Bukkit.addRecipe(unpack)) throw new IllegalStateException("Duplicate raw tin unpacking recipe");
        if (!Bukkit.addRecipe(pack)) {
            Bukkit.removeRecipe(unpack.getKey());
            throw new IllegalStateException("Duplicate raw tin packing recipe");
        }
    }

    private void registerStorage(Plugin plugin) {
        if (!Tag.BEACON_BASE_BLOCKS.isTagged(Material.PETRIFIED_OAK_SLAB)) {
            plugin.getLogger().warning("Tin storage disabled: missing beacon and drop pack");
            return;
        }
        ItemStack block = Bukkit.getItemFactory().createItemStack(
            "minecraft:petrified_oak_slab[minecraft:block_state={type:'double',waterlogged:'false'},"
            + "minecraft:item_model='dunerealms:tin/tin_block',minecraft:custom_name={text:'Block of Tin',italic:false}]");
        var pack = new ShapedRecipe(new NamespacedKey("dunetekkit", "tin_block"), block);
        pack.shape("III", "III", "III");
        pack.setIngredient('I', new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "tin_ingot")));
        ItemStack ingots = cooking.item("tin_ingot", FoodWorkshops.server(plugin)).clone();
        ingots.setAmount(9);
        var unpack = new ShapelessRecipe(new NamespacedKey("dunetekkit", "tin_block_unpack"), ingots);
        unpack.addIngredient(Material.PETRIFIED_OAK_SLAB);
        if (!Bukkit.addRecipe(unpack)) throw new IllegalStateException("Duplicate tin unpacking recipe");
        if (!Bukkit.addRecipe(pack)) {
            Bukkit.removeRecipe(unpack.getKey());
            throw new IllegalStateException("Duplicate tin packing recipe");
        }
        plugin.getLogger().info("Tin storage recipes ready with beacon support");
    }

    /** Raw tin dropped for a given fortune level and draw in [0,1): 1, or up to 1+fortune like iron. */
    static int amount(int fortune, double draw) {
        if (fortune <= 0) return 1;
        double bonus = Math.max(0, (int) Math.floor(draw * (fortune + 2)) - 1);
        return 1 + (int) bonus;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void mined(BlockBreakEvent event) {
        var block = event.getBlock();
        if (!ore(block)) return;
        var tool = event.getPlayer().getInventory().getItemInMainHand();

        event.setDropItems(false);
        if (!block.isPreferredTool(tool) || event.getPlayer().getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        if (tool.containsEnchantment(Enchantment.SILK_TOUCH)) {
            block.getWorld().dropItemNaturally(block.getLocation(), cooking.item("tin_ore", block.getWorld().getName()).clone());
            return;
        }
        ItemStack raw = cooking.item("raw_tin", block.getWorld().getName());
        raw.setAmount(amount(tool.getEnchantmentLevel(Enchantment.FORTUNE), ThreadLocalRandom.current().nextDouble()));
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), raw);
    }
}
