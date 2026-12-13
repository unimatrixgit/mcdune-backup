package com.example.dunechest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** A freight unit is always 16 copies of one exact stack, including the original Jarvis data. */
final class GuildFreight implements Listener {
    static final int CAPACITY = 16;
    private static final NamespacedKey CONTENT = new NamespacedKey("dunetekkit", "guild_freight");
    private static final NamespacedKey REVERSE = new NamespacedKey("dunetekkit", "unpack_freight");
    private static final NamespacedKey FOOD = new NamespacedKey("dunerealms", "regional_food");
    private static final NamespacedKey ITEM = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey EI = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Set<String> DECORATION = Set.of("origin_world", "origin_season", "metadata_lore_header",
        "quality", "equipment_mark", "item_class", "metadata_policy");
    private static Map<String,String> labels = Map.of();

    static void start(JavaPlugin plugin) {
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(plugin.getResource("guild-freight.tsv")), StandardCharsets.UTF_8))) {
            labels = catalog(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the Guild freight catalogue", e);
        }
        Objects.requireNonNull(plugin.getCommand("consolidate")).setExecutor((sender, command, alias, args) -> {
            if (sender instanceof Player p) convert(p);
            else sender.sendMessage("Hold the goods or a freight box in-game.");
            return true;
        });
        Bukkit.getPluginManager().registerEvents(new GuildFreight(), plugin);
        registerReverse(plugin);
    }

    static Map<String,String> catalog(BufferedReader reader) throws IOException {
        var result = new HashMap<String,String>();
        for (String line; (line = reader.readLine()) != null;) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] row = line.split("\\t", -1);
            if (row.length != 3 || !row[0].matches("(regional|minecraft|item):[a-z0-9_]+") || row[1].isBlank()
                    || result.putIfAbsent(row[0], row[1]) != null)
                throw new IOException("Invalid Guild freight entry: " + line);
        }
        if (result.isEmpty()) throw new IOException("Empty freight catalogue");
        return Map.copyOf(result);
    }

    static boolean isBox(ItemStack item) {
        return item != null && item.getType() == Material.BARREL && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(CONTENT);
    }

    private static String identity(ItemStack item) {
        if (item == null || item.isEmpty() || item.getType() == Material.BARREL) return null;
        if (!item.hasItemMeta()) return item.getType().getKey().toString();
        var meta = item.getItemMeta();
        var tags = meta.getPersistentDataContainer();
        if (tags.has(PREVIEW) || tags.has(CONTENT)) return null;
        for (var key : List.of(FOOD, ITEM, EI)) {
            if (!tags.has(key)) continue;
            if (!tags.has(key, PersistentDataType.STRING)) return null;
            String id = tags.get(key, PersistentDataType.STRING);
            if (id == null || id.isBlank()) return null;
            if ("spice".equals(id) || "light_spice".equals(id)) {
                if (!ITEM.equals(key)) return null;
                if ("spice".equals(id)) {
                    if (item.getType() != Material.ORANGE_DYE || tags.has(EI) &&
                        (!tags.has(EI, PersistentDataType.STRING) || !id.equals(tags.get(EI, PersistentDataType.STRING)))) return null;
                } else {
                    var origin = new NamespacedKey("dunerealms", "origin_world");
                    var light = new NamespacedKey("dunerealms", "salusa_light_spice");
                    if (item.getType() != Material.YELLOW_DYE || tags.has(EI)
                        || !tags.has(origin, PersistentDataType.STRING) || !"salusa_secundus".equals(tags.get(origin, PersistentDataType.STRING))
                        || !tags.has(light, PersistentDataType.BYTE) || tags.get(light, PersistentDataType.BYTE) != 1) return null;
                }
            }
            if (key.equals(FOOD)) return "regional:" + id;
            return labels.containsKey("item:" + id) ? "item:" + id : "regional:" + id;
        }
        if (meta.hasItemModel() || meta.hasCustomModelData() || tags.getKeys().stream()
                .anyMatch(k -> !"dunerealms".equals(k.getNamespace()) || !DECORATION.contains(k.getKey()))) return null;
        return item.getType().getKey().toString();
    }

    static String freightKey(ItemStack sample) {
        String key = identity(sample);
        return key != null && labels.containsKey(key) ? key : null;
    }

    static String label(String key) { return labels.get(key); }

    static ItemStack pack(ItemStack sample) {
        String id = identity(sample);
        if (id == null || !labels.containsKey(id)) return null;
        byte[] bytes = sample.asOne().serializeAsBytes();
        if (bytes.length > 32768) return null;
        var box = new ItemStack(Material.BARREL);
        box.editMeta(meta -> {
            meta.displayName(Component.text(labels.get(id) + " × 16", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("Spacing Guild Freight", NamedTextColor.GRAY),
                Component.text("Hold and use /consolidate to unpack.", NamedTextColor.GRAY)));
            meta.setItemModel(new NamespacedKey("dunerealms", "freight/" + id.replace(':', '/')));
            meta.getPersistentDataContainer().set(CONTENT, PersistentDataType.BYTE_ARRAY, bytes);
        });
        return box;
    }

    static ItemStack unpack(ItemStack box) {
        if (!isBox(box)) return null;
        var tags = box.getItemMeta().getPersistentDataContainer();
        if (tags.has(PREVIEW) || !tags.has(CONTENT, PersistentDataType.BYTE_ARRAY)) return null;
        byte[] bytes = tags.get(CONTENT, PersistentDataType.BYTE_ARRAY);
        if (bytes == null || bytes.length == 0 || bytes.length > 32768) return null;
        try {
            var item = ItemStack.deserializeBytes(bytes);
            String key = identity(item);
            if (item.getAmount() != 1 || key == null || !labels.containsKey(key)) return null;
            item.setAmount(CAPACITY);
            return item;
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    private static void convert(Player player) {
        if (player.isDead() || !player.isOnline()) return;
        var inv = player.getInventory();
        var held = inv.getItemInMainHand();
        boolean opening = isBox(held);
        ItemStack result = opening ? unpack(held) : pack(held);
        if (result == null) {
            player.sendMessage("Hold raw goods, spice, filled buckets or a Guild freight box.");
            return;
        }
        ItemStack[] next = plan(inv.getStorageContents(), inv.getHeldItemSlot(), opening ? 1 : CAPACITY, result);
        if (next == null) {
            player.sendMessage(opening ? "Make room for all 16 items first."
                : "You need 16 matching items and room for the box. Origin and quality must match.");
            return;
        }
        inv.setStorageContents(next);
        player.sendMessage(opening ? "Unpacked 16 items." : "Packed 16 items into one Guild freight box.");
    }

    // Only change copies. If any unit cannot fit, no player slot is changed.
    static ItemStack[] plan(ItemStack[] contents, int held, int needed, ItemStack result) {
        var sample = contents[held];
        if (empty(sample)) return null;
        var next = contents.clone();
        for (int i = 0; i < next.length && needed > 0; i++) {
            int slot = (held + i) % next.length;
            var stack = next[slot];
            if (empty(stack) || !sample.isSimilar(stack)) continue;
            int taken = Math.min(stack.getAmount(), needed);
            next[slot] = stack.getAmount() == taken ? null : stack.asQuantity(stack.getAmount() - taken);
            needed -= taken;
        }
        if (needed != 0) return null;
        int left = result.getAmount();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < next.length; i++) {
                int slot = (held + i) % next.length;
                var stack = next[slot];
                if (pass == 0 ? empty(stack) || !result.isSimilar(stack) : !empty(stack)) continue;
                int present = empty(stack) ? 0 : stack.getAmount();
                int transfer = Math.min(left, result.getMaxStackSize() - present);
                if (transfer <= 0) continue;
                next[slot] = result.asQuantity(present + transfer);
                left -= transfer;
                if (left == 0) return next;
            }
        }
        return null;
    }

    private static boolean empty(ItemStack stack) {
        return stack == null || stack.isEmpty();
    }

    private static void registerReverse(JavaPlugin plugin) {
        RecipeChoice choice;
        try {
            var factory = RecipeChoice.class.getMethod("predicateChoice", Predicate.class, ItemStack.class);
            Predicate<ItemStack> exact = GuildFreight::isBox;
            choice = (RecipeChoice) factory.invoke(null, exact, new ItemStack(Material.BARREL));
        } catch (NoSuchMethodException unavailable) {
            // Older Paper only supports static choices. Every result is still validated below.
            choice = new RecipeChoice.MaterialChoice(Material.BARREL);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot register freight ingredient", e);
        }
        // Never allow a recipe-book template to produce a real food item.
        var preview = new ItemStack(Material.BARREL);
        preview.editMeta(meta -> meta.displayName(Component.text("Unpack Guild freight")));
        Bukkit.removeRecipe(REVERSE);
        var recipe = new ShapelessRecipe(REVERSE, preview);
        recipe.addIngredient(choice);
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Cannot register freight recipe");
    }

    private static boolean reverse(Recipe recipe) {
        return recipe instanceof Keyed k && REVERSE.equals(k.getKey());
    }

    private static ItemStack output(ItemStack[] matrix) {
        ItemStack single = null;
        for (var item : matrix) {
            if (empty(item)) continue;
            if (single != null || !isBox(item)) return null;
            single = item;
        }
        ItemStack result = unpack(single);
        // A crafting slot must contain a legal stack. /consolidate can split across many slots.
        return result != null && result.getMaxStackSize() >= CAPACITY ? result : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepare(PrepareItemCraftEvent event) {
        var matrix = event.getInventory().getMatrix();
        if (reverse(event.getRecipe())) event.getInventory().setResult(output(matrix));
        else if (Arrays.stream(matrix).anyMatch(GuildFreight::isBox)) event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void take(CraftItemEvent event) {
        var matrix = event.getInventory().getMatrix();
        if (!reverse(event.getRecipe())) {
            if (Arrays.stream(matrix).anyMatch(GuildFreight::isBox)) event.setCancelled(true);
            return;
        }
        var result = output(matrix);
        if (result == null || !result.equals(event.getCurrentItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void crafter(CrafterCraftEvent event) {
        if (!(event.getBlock().getState(false) instanceof org.bukkit.block.Crafter crafter)) {
            if (reverse(event.getRecipe())) event.setCancelled(true);
            return;
        }
        var matrix = crafter.getInventory().getContents();
        if (reverse(event.getRecipe())) {
            var result = output(matrix);
            if (result == null) event.setCancelled(true);
            else event.setResult(result);
        } else if (Arrays.stream(matrix).anyMatch(GuildFreight::isBox)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void burn(FurnaceBurnEvent event) {
        if (isBox(event.getFuel())) event.setCancelled(true);
    }
}
