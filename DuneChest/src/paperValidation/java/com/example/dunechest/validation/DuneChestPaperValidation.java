package com.example.dunechest.validation;

import com.example.dunechest.DuneChest;
import com.example.dunechest.StorageModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Test-only plugin for an isolated Paper server with a disposable world. */
public final class DuneChestPaperValidation extends JavaPlugin implements Listener {
    @Override
    public void onEnable() {
        if (!Boolean.getBoolean("dunechest.validation.disposable")) {
            throw new IllegalStateException("This test requires an explicitly disposable server");
        }
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        if (event.getType() != ServerLoadEvent.LoadType.STARTUP) return;
        Bukkit.getScheduler().runTask(this, () -> {
            try {
                validateCrafter();
                getLogger().info("DUNECHEST_VALIDATION {\"ok\":true,\"cases\":9}");
            } catch (Exception | AssertionError failure) {
                getLogger().log(java.util.logging.Level.SEVERE, "DUNECHEST_VALIDATION {\"ok\":false}", failure);
            } finally {
                Bukkit.shutdown();
            }
        });
    }

    private void validateCrafter() throws ReflectiveOperationException {
        StorageModule module = JavaPlugin.getPlugin(DuneChest.class).storage();
        ItemStack mk1 = module.issue("speed_hopper", 1);
        ItemStack mk2 = module.issue("speed_hopper", 2);
        ItemStack mk3 = module.issue("speed_hopper", 3);
        Block table = Bukkit.getWorlds().getFirst().getSpawnLocation().add(0, 12, 0).getBlock();
        table.setType(Material.CRAFTING_TABLE);
        Inventory input = chest(table.getRelative(BlockFace.UP));
        Inventory output = chest(table.getRelative(BlockFace.DOWN));

        Class<?> placedType = Class.forName("com.example.dunechest.StorageData$Placed",
                true, module.getClass().getClassLoader());
        var constructor = placedType.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object placed = constructor.newInstance();
        Field recipe = placedType.getDeclaredField("recipe");
        recipe.setAccessible(true);
        ItemStack diamond = new ItemStack(Material.DIAMOND);
        ItemStack redstone = new ItemStack(Material.REDSTONE_BLOCK);
        recipe.set(placed, new ItemStack[]{
                diamond, redstone, diamond, redstone, mk1, redstone, diamond, redstone, diamond
        });
        Method craft = module.getClass().getDeclaredMethod("crafter", Block.class, placedType);
        craft.setAccessible(true);

        load(input, new ItemStack(Material.HOPPER), 4, redstone);
        assertRejected(craft, module, table, placed, input, output);
        input.setItem(0, mk3.clone());
        assertRejected(craft, module, table, placed, input, output);
        load(input, mk1, 3, redstone);
        assertRejected(craft, module, table, placed, input, output);

        load(input, mk3, 4, redstone);
        input.setItem(3, mk1.asQuantity(2));
        craft.invoke(module, table, placed);
        if (!output.containsAtLeast(mk2, 1) || output.containsAtLeast(mk2, 2)
                || !mk3.equals(input.getItem(0)) || input.getItem(1) != null
                || input.getItem(2) != null || !mk1.equals(input.getItem(3))) {
            throw new AssertionError("Valid upgrade did not credit and debit the exact stacks");
        }
        validateRecipePreview(module, table.getWorld(), placedType, placed, mk1, mk2);

        ItemStack legacy = mk1.clone();
        var legacyMeta = legacy.getItemMeta();
        legacyMeta.displayName(Component.text("Speed Hopper Mk I", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        legacy.setItemMeta(legacyMeta);
        load(input, legacy, 4, redstone);
        output.clear();
        craft.invoke(module, table, placed);
        if (!output.containsAtLeast(mk2, 1) || !input.isEmpty()) {
            throw new AssertionError("Renaming the hopper broke upgrades using the previous name");
        }

        ItemStack stamped = jarvisDecorated(legacy);
        output.clear();
        load(input, jarvisDecorated(mk3), 4, redstone);
        assertRejected(craft, module, table, placed, input, output);

        input.setItem(0, stamped.asQuantity(2));
        input.setItem(1, jarvisDecorated(input.getItem(1)));
        input.setItem(2, jarvisDecorated(input.getItem(2)));
        craft.invoke(module, table, placed);
        if (!output.containsAtLeast(mk2, 1) || !stamped.equals(input.getItem(0))
                || input.getItem(1) != null || input.getItem(2) != null) {
            throw new AssertionError("Stamped ingredients did not upgrade with the original metadata preserved");
        }
    }

    private static ItemStack jarvisDecorated(ItemStack source) {
        ItemStack stamped = source.clone();
        var meta = stamped.getItemMeta();
        var data = meta.getPersistentDataContainer();
        var fields = java.util.Map.of("quality", "common", "equipment_mark", "1",
                "item_class", "resource", "metadata_policy", "validation",
                "metadata_lore_header", "COMMON | MK I", "origin_world", "arrakis");
        fields.forEach((key, value) -> data.set(new NamespacedKey("dunerealms", key), PersistentDataType.STRING, value));
        var lore = new java.util.ArrayList<Component>();
        lore.add(Component.text("COMMON | MK I"));
        lore.add(Component.empty());
        if (meta.hasLore()) lore.addAll(meta.lore());
        lore.add(Component.text("Origin world: Arrakis"));
        meta.lore(lore);
        stamped.setItemMeta(meta);
        return stamped;
    }

    private void validateRecipePreview(StorageModule module, World world, Class<?> placedType,
                                       Object placed, ItemStack mk1, ItemStack mk2) throws ReflectiveOperationException {
        Class<?> holderType = Class.forName("com.example.dunechest.StorageModule$Menu",
                true, module.getClass().getClassLoader());
        var holder = holderType.getDeclaredConstructor(String.class, String.class, placedType);
        holder.setAccessible(true);
        Method open = module.getClass().getDeclaredMethod("recipePreview", holderType, World.class);
        open.setAccessible(true);
        Method close = module.getClass().getDeclaredMethod("saveRecipeAndClearPreview", Inventory.class, placedType);
        close.setAccessible(true);

        Inventory preview = (Inventory) open.invoke(module, holder.newInstance("recipe", "validation", placed), world);
        if (preview.getType() != InventoryType.WORKBENCH || preview.getSize() != 10 || preview.getHolder() == null
                || !mk2.equals(preview.getItem(0)) || !mk1.equals(preview.getItem(5))) {
            throw new AssertionError("Recipe preview did not expose the expected workbench layout");
        }
        close.invoke(module, preview, placed);
        if (!preview.isEmpty()) throw new AssertionError("Recipe preview did not clear on normal close");

        Inventory orphan = (Inventory) open.invoke(module, holder.newInstance("recipe", "validation", placed), world);
        close.invoke(module, orphan, null);
        if (!orphan.isEmpty()) throw new AssertionError("Orphaned recipe preview did not clear");
    }

    private static Inventory chest(Block block) {
        block.setType(Material.CHEST);
        return ((Chest) block.getState()).getBlockInventory();
    }

    private static void load(Inventory inventory, ItemStack hopper, int diamonds, ItemStack redstone) {
        inventory.clear();
        inventory.setItem(0, hopper.clone());
        inventory.setItem(1, new ItemStack(Material.DIAMOND, diamonds));
        inventory.setItem(2, redstone.asQuantity(4));
    }

    private static void assertRejected(Method craft, StorageModule module, Block table, Object placed,
                                       Inventory input, Inventory output) throws ReflectiveOperationException {
        ItemStack[] before = Arrays.stream(input.getStorageContents())
                .map(stack -> stack == null ? null : stack.clone()).toArray(ItemStack[]::new);
        craft.invoke(module, table, placed);
        if (!Arrays.equals(before, input.getStorageContents()) || !output.isEmpty()) {
            throw new AssertionError("A rejected craft changed an inventory");
        }
    }
}
