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

/** A freight unit holds a catalogue-defined quantity of one exact stack, including the original Jarvis data. */
final class GuildFreight implements Listener {
    static final int CAPACITY = 16;
    private static final java.util.Set<String> BULK = bulkGoods();
    private static java.util.Set<String> bulkGoods() {
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(GuildFreight.class.getResourceAsStream("/guild-freight.tsv")), StandardCharsets.UTF_8))) {
            return reader.lines().filter(line -> line.endsWith("\ttimber") || line.endsWith("\tmasonry"))
                .map(line -> line.substring(0, line.indexOf('\t'))).collect(java.util.stream.Collectors.toUnmodifiableSet());
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    static int capacity(String key) { return key != null && BULK.contains(key) ? 64 : CAPACITY; }
    private static int stackCapacity(ItemStack item) {
        return item.getType() == null ? CAPACITY : capacity(item.getType().getKey().toString());
    }
    private static final NamespacedKey CONTENT = new NamespacedKey("dunetekkit", "guild_freight");
    private static final NamespacedKey REVERSE = new NamespacedKey("dunetekkit", "unpack_freight");
    private static final NamespacedKey FOOD = new NamespacedKey("dunerealms", "regional_food");
    private static final NamespacedKey ITEM = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey EI = new NamespacedKey("executableitems", "ei-id");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");
    private static final Set<String> DECORATION = Set.of("origin_world", "origin_season", "metadata_lore_header",
        "quality", "equipment_mark", "item_class", "metadata_policy");
    private static Map<String,String> labels = Map.of();

    // Temporary additive Java layer until the next network pack incorporates the pallet models.
    @org.bukkit.event.EventHandler
    public void offerPalletModels(org.bukkit.event.player.PlayerJoinEvent event) {
        var player = event.getPlayer();
        if (player.getUniqueId().getMostSignificantBits() == 0L || player.getName().startsWith(".")) return;
        var plugin = JavaPlugin.getProvidingPlugin(GuildFreight.class);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            player.addResourcePack(java.util.UUID.fromString("6b0701cf-dc5f-45bf-8426-aa8d55b0cf76"),
                "https://www.dunerealms.com/downloads/DuneRealms-Freight-d518b8f68095c061cfb8a62fcb3e93fa9c819238.zip",
                java.util.HexFormat.of().parseHex("b8f145e43f55d76d3f292d41d2b01bfd54e805fc"),
                "DuneRealms Guild pallets and emerald splitters", false);
        }, 60L);
    }

    static void start(JavaPlugin plugin) {
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(plugin.getResource("guild-freight.tsv")), StandardCharsets.UTF_8))) {
            labels = catalog(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the Guild freight catalogue", e);
        }
        Objects.requireNonNull(plugin.getCommand("consolidate")).setExecutor((sender, command, alias, args) -> {
            if (!(sender instanceof Player p)) { sender.sendMessage("Use this command in-game."); return true; }
            if (!staff(p)) {
                p.sendMessage("Staff only. Use a Major Guild Freighter or sneak-right-click a crafting table.");
                return true;
            }
            if (args.length > 1 || (args.length == 1 && !"unpack".equalsIgnoreCase(args[0]))) return false;
            convert(p, args.length == 1);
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

    // Only canonicalize for recognition. Packing and batching retain the original stack.
    static boolean matchesTin(ItemStack expected, ItemStack item) {
        if (expected.isSimilar(item)) return true;
        if (!item.hasItemMeta()) return false;
        var meta = item.getItemMeta();
        var tags = meta.getPersistentDataContainer();
        var keys = new java.util.HashSet<>(tags.getKeys());
        var rawKey = new NamespacedKey("dunetekkit","raw_tin_block");
        if (expected.hasItemMeta() && expected.getItemMeta().getPersistentDataContainer().has(rawKey)) keys.remove(rawKey);
        if (keys.isEmpty() || keys.stream().anyMatch(k -> !"dunerealms".equals(k.getNamespace())
                || !DECORATION.contains(k.getKey()))) return false;
        var header = tags.get(new NamespacedKey("dunerealms","metadata_lore_header"), PersistentDataType.STRING);
        boolean origin = tags.has(new NamespacedKey("dunerealms","origin_world"), PersistentDataType.STRING);
        if (meta.hasLore()) {
            var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
            for (var line : meta.lore()) {
                var text = plain.serialize(line).trim();
                if (text.isEmpty() || text.equals(header)) continue;
                if (origin && (text.startsWith("Origin world: ") || text.startsWith("Herkomstwereld: "))) continue;
                return false;
            }
            meta.lore(null);
        }
        keys.forEach(tags::remove);
        var copy = item.clone();
        return copy.setItemMeta(meta) && expected.isSimilar(copy);
    }

    static String identity(ItemStack item) {
        if (item == null || item.isEmpty() || item.getType() == Material.BARREL) return null;
        if ((item.getType() == Material.ECHO_SHARD || item.getType() == Material.POLISHED_BASALT) && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(
                    new NamespacedKey("dunetekkit","raw_tin_block"), PersistentDataType.BYTE)) {
            var recipe = Bukkit.getRecipe(new NamespacedKey("dunetekkit", "raw_tin_block"));
            if (recipe == null) return null;
            var expected = recipe.getResult().withType(item.getType());
            return matchesTin(expected, item) ? "item:raw_tin_block" : null;
        }
        if (item.getType() == Material.PETRIFIED_OAK_SLAB) {
            var recipe = Bukkit.getRecipe(new NamespacedKey("dunetekkit", "tin_block"));
            return recipe != null && matchesTin(recipe.getResult(), item) ? "item:tin_block" : null;
        }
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
            meta.displayName(Component.text(labels.get(id) + " × " + capacity(id), NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("Spacing Guild Freight", NamedTextColor.GRAY),
                Component.text("Sneak-right-click a crafting table to unpack.", NamedTextColor.GRAY)));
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
            item.setAmount(capacity(key));
            return item;
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    static boolean staff(Player player) {
        return player.hasPermission("group.dr_access_staff")
            || player.hasPermission("group.dr_access_corestaff")
            || player.hasPermission("group.dr_access_owners");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void table(org.bukkit.event.player.PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                || event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND
                || !event.getPlayer().isSneaking() || event.getClickedBlock() == null
                || event.getClickedBlock().getType() != Material.CRAFTING_TABLE
                || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY
                || event.useItemInHand() == org.bukkit.event.Event.Result.DENY) return;
        var player = event.getPlayer();
        var inv = player.getInventory();
        var held = inv.getItemInMainHand();
        if (isBox(held)) {
            event.setCancelled(true);
            convert(player, true);
            return;
        }
        if (freightKey(held) == null) return;
        event.setCancelled(true);
        int needed = capacity(freightKey(held));
        var box = pack(held);
        if (box == null) return;
        var next = plan(inv.getStorageContents(), inv.getHeldItemSlot(), needed, box);
        if (next == null) {
            player.sendMessage("You need " + needed + " matching items and room for the crate.");
            return;
        }
        inv.setStorageContents(next);
        player.sendMessage("Packed " + needed + " matching items.");
    }

    record Packed(ItemStack[] slots, int boxes, int skipped) {}

    static Packed consolidate(ItemStack[] contents, java.util.function.Function<ItemStack,ItemStack> factory) {
        var next = contents.clone();
        var groups = new java.util.ArrayList<java.util.List<Integer>>();
        boolean[] seen = new boolean[contents.length];
        for (int i = 0; i < contents.length; i++) {
            var sample = contents[i];
            if (seen[i] || empty(sample)) continue;
            var group = new java.util.ArrayList<Integer>();
            for (int j = i; j < contents.length; j++) {
                if (!seen[j] && !empty(contents[j]) && sample.isSimilar(contents[j])) {
                    group.add(j);
                    seen[j] = true;
                }
            }
            groups.add(group);
        }
        // Free slots with split stacks and exact multiples before packing partial stacks.
        groups.sort(java.util.Comparator.comparingInt(g -> {
            int amount = g.stream().mapToInt(i -> contents[i].getAmount()).sum();
            return (amount % stackCapacity(contents[g.getFirst()]) == 0 ? 0 : 1) - g.size();
        }));
        int packed = 0, skipped = 0;
        for (var group : groups) {
            int units = group.stream().mapToInt(i -> contents[i].getAmount()).sum();
            int size = stackCapacity(contents[group.getFirst()]);
            if (units < size) continue;
            int first = group.getFirst();
            var sample = contents[first];
            var box = factory.apply(sample);
            if (box == null) continue;
            int count = units / size;
            var trial = next.clone();
            int rest = units % size;
            for (int i : group) {
                int keep = Math.min(rest, sample.getMaxStackSize());
                trial[i] = keep == 0 ? null : sample.asQuantity(keep);
                rest -= keep;
            }
            int left = count;
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int j = 0; j < trial.length && left > 0; j++) {
                    int slot = (first + j) % trial.length;
                    var stack = trial[slot];
                    if (pass == 0 ? empty(stack) || !box.isSimilar(stack) : !empty(stack)) continue;
                    int have = empty(stack) ? 0 : stack.getAmount();
                    int add = Math.min(left, box.getMaxStackSize() - have);
                    if (add <= 0) continue;
                    trial[slot] = box.asQuantity(have + add);
                    left -= add;
                }
            }
            if (left != 0 || rest != 0) { skipped += count; continue; }
            next = trial;
            packed += count;
        }
        return new Packed(next, packed, skipped);
    }

    private static void convert(Player player, boolean opening) {
        if (player.isDead() || !player.isOnline()) return;
        var inv = player.getInventory();
        if (!opening) {
            var result = consolidate(inv.getStorageContents(), GuildFreight::pack);
            if (result.boxes() > 0) inv.setStorageContents(result.slots());
            player.sendMessage("Guild freight boxes packed: " + result.boxes()
                + (result.skipped() > 0 ? ". Make room for " + result.skipped() + " more." : ""));
            return;
        }
        var result = unpack(inv.getItemInMainHand());
        if (result == null) { player.sendMessage("Hold a Guild freight box to unpack."); return; }
        var next = plan(inv.getStorageContents(), inv.getHeldItemSlot(), 1, result);
        if (next == null) { player.sendMessage("Make room for all " + result.getAmount() + " items first."); return; }
        inv.setStorageContents(next);
        player.sendMessage("Unpacked " + result.getAmount() + " items.");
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
        return result != null && result.getMaxStackSize() >= result.getAmount() ? result : null;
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
