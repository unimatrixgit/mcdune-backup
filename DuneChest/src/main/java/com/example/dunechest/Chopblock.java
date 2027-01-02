package com.example.dunechest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class Chopblock implements Listener {
    private static final NamespacedKey ID = key("chopblock");
    private static final NamespacedKey OWNER = key("chopblock_owner");
    private static final NamespacedKey SEED = key("chopblock_seed");
    private static final NamespacedKey ORCHARD = key("chopblock_orchard");
    private static final NamespacedKey REGIONAL_ITEM = new NamespacedKey("dunerealms", "regional_food");
    private static final NamespacedKey GIANT = key("chopblock_giant");
    private static final NamespacedKey WOOD = key("chopblock_wood");
    private static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "tekkit/chopblock");
    private static final NamespacedKey ROLL = key("chopblock_roll");
    private static final NamespacedKey ROLL_AT = key("chopblock_roll_at");
    private static final int TIME_PER_LOG = 20;
    private static final int MAX_DOCKS_PER_PULSE = 12;
    private static final int MAX_TRACKED_WOOD = 512;

    private record Timber(int x, int y, int z, String blockData) {
        Timber(Block block, String data) { this(block.getX(), block.getY(), block.getZ(), data); }
        boolean leaf() { return blockData.contains("_leaves["); }
        String encode() { return x + "," + y + "," + z + "," + blockData; }
        static Timber decode(String value) {
            var fields = value.split(",", 4);
            return new Timber(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]), Integer.parseInt(fields[2]), fields[3]);
        }
    }

    private final Plugin plugin;
    private final MachineFaces faces = new MachineFaces();
    private final LinkedHashMap<Block, List<Timber>> docks = new LinkedHashMap<>();
    private final java.util.Map<Block, Integer> orchardCursor = new java.util.HashMap<>();
    private final TekkitPower power = new TekkitPower();

    private Chopblock(Plugin plugin) { this.plugin = plugin; }

    static Chopblock start(Plugin plugin) {
        var recipe = new ShapedRecipe(ID, item());
        recipe.shape("CRC", "ABA", "CRC");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('R', Material.REDSTONE);
        recipe.setIngredient('A', Material.IRON_AXE);
        recipe.setIngredient('B', Material.BARREL);
        Bukkit.addRecipe(recipe);
        var chopblock = new Chopblock(plugin);
        Bukkit.getPluginManager().registerEvents(chopblock, plugin);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) chopblock.track(chunk);
        Bukkit.getScheduler().runTaskTimer(plugin, chopblock::tick, 20, 10);
        return chopblock;
    }

    void stop() { Bukkit.removeRecipe(ID); faces.clear(); }

    private static NamespacedKey key(String id) { return new NamespacedKey("dunetekkit", id); }

    private static ItemStack item() {
        var result = new ItemStack(Material.BARREL);
        result.editMeta(meta -> {
            meta.displayName(Component.text("Chopblock"));
            meta.setItemModel(MODEL);
            meta.getPersistentDataContainer().set(ID, PersistentDataType.BYTE, (byte) 1);
        });
        return result;
    }

    private static Barrel dock(Block block) {
        return block.getType() == Material.BARREL && block.getState(false) instanceof Barrel barrel
            && barrel.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING) ? barrel : null;
    }

    private static Material seed(Barrel dock) {
        var value = dock.getPersistentDataContainer().get(SEED, PersistentDataType.STRING);
        return value == null ? null : Material.getMaterial(value);
    }

    private static BlockFace front(Barrel dock) { return ((Directional) dock.getBlockData()).getFacing(); }

    private static BlockFace right(BlockFace front) {
        return switch (front) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    private static Block pad(Barrel dock) { return dock.getBlock().getRelative(front(dock), 2); }

    private static boolean onPad(Barrel dock, Block origin) {
        var pad = pad(dock);
        return pad.getWorld() == origin.getWorld() && pad.getY() == origin.getY()
            && Math.abs(pad.getX() - origin.getX()) <= 1 && Math.abs(pad.getZ() - origin.getZ()) <= 1;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        invalidate(event.getBlock());
        var display = event.getItemInHand();
        if (display.getType() != Material.BARREL || !display.hasItemMeta()
            || !display.getItemMeta().getPersistentDataContainer().has(ID, PersistentDataType.BYTE)
            || !(event.getBlock().getState(false) instanceof Barrel dock)) return;
        var facing = (Directional) dock.getBlockData();
        facing.setFacing(event.getPlayer().getFacing());
        dock.setBlockData(facing);
        dock.customName(Component.text("Chopblock"));
        dock.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, event.getPlayer().getUniqueId().toString());
        if (dock.update(false, false)) {
            docks.put(event.getBlock(), List.of());
            Bukkit.getScheduler().runTask(plugin, () -> MachineDock.attach((DuneChest)plugin,event.getBlock(),event.getPlayer()));
            faces.show(event.getBlock(), facing.getFacing(), MODEL);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(BlockDropItemEvent event) {
        if (!(event.getBlockState() instanceof Barrel dock)
            || !dock.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING)) return;
        docks.remove(event.getBlock());
        orchardCursor.remove(event.getBlock());
        faces.remove(event.getBlock());
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() != Material.BARREL) continue;
            drop.setItemStack(item());
            break;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void select(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
            || event.getItem() == null) return;
        var seed = event.getItem().getType();
        boolean pods = orchardStock(event.getItem());
        if (!pods && !ChopblockGrowth.planting(seed)) return;
        var dock = dock(event.getClickedBlock());
        if (dock == null || !event.getPlayer().getUniqueId().toString()
            .equals(dock.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING))) return;
        if (!docks.getOrDefault(dock.getBlock(), List.of()).isEmpty()) return;
        event.setCancelled(true);
        var data = dock.getPersistentDataContainer();
        MachineDock.attach((DuneChest)plugin,dock.getBlock(),event.getPlayer());
        if (pods) {
            data.set(ORCHARD, PersistentDataType.BYTE, (byte) 1);
            data.remove(SEED);
            data.remove(GIANT);
            if (dock.update(false, false)) {
                orchardCursor.remove(dock.getBlock());
                event.getPlayer().sendMessage("Chopblock set to harvest ripe orchard pods 32 blocks ahead and 15 wide (7 on each side of the dock).");
            }
            return;
        }
        data.remove(ORCHARD);
        orchardCursor.remove(dock.getBlock());
        if("sapling".equals(Mooshroom.part(event.getItem())))data.set(Mooshroom.ID,PersistentDataType.BYTE,(byte)1);
        else data.remove(Mooshroom.ID);
        data.set(SEED, PersistentDataType.STRING, seed.name());
        boolean optionalGiant = GiantTrees.species(seed) != null || seed == Material.JUNGLE_SAPLING || seed == Material.SPRUCE_SAPLING;
        boolean giant = ChopblockGrowth.twoByTwo(seed) || optionalGiant && event.getPlayer().isSneaking();
        data.set(GIANT, PersistentDataType.BYTE, (byte) (giant ? 1 : 0));
        dock.update(false, false);
        event.getPlayer().sendMessage(ChopblockGrowth.mushroom(seed)
            ? "Mushroom mode. Put matching mushrooms and bone meal in the seed chest. Leave room above the pad."
            : giant ? "Chopblock set to plant 2×2 trees." : "Chopblock set to plant single trees.");
    }

    private static boolean orchardStock(ItemStack item) {
        if (!item.hasItemMeta()) return item.getType() == Material.COCOA_BEANS;
        var id = item.getItemMeta().getPersistentDataContainer().get(REGIONAL_ITEM, PersistentDataType.STRING);
        return "hazelnuts".equals(id) || "coffee_beans".equals(id) || "apple_seeds".equals(id) || "date_seeds".equals(id)
            || item.getType() == Material.COCOA_BEANS && id == null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void giantGrowth(StructureGrowEvent event) {
        var origin=event.getLocation().getBlock();
        boolean custom=origin.getType()==Material.BIRCH_SAPLING && "sapling".equals(Mooshroom.part(origin));
        if(!custom && origin.getType()==Material.BIRCH_SAPLING){
            var square=GiantTrees.square(origin,Material.BIRCH_SAPLING);
            if(square!=null)for(int x=0;x<2;x++)for(int z=0;z<2;z++)
                if(Mooshroom.part(square.getRelative(x,0,z))!=null)return;
        }
        if (!(custom?Mooshroom.grow(event):GiantTrees.grow(event))) return;
        var positions = event.getBlocks().stream().map(org.bukkit.block.BlockState::getBlock).toList();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!event.isCancelled()){
                if(custom)Mooshroom.finish(positions);
                GiantTrees.refresh(positions);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void grow(StructureGrowEvent event) {
        var origin = event.getLocation().getBlock();
        for (var entry : docks.entrySet()) {
            if (!entry.getValue().isEmpty() || entry.getKey().getWorld() != origin.getWorld()
                || Math.abs(entry.getKey().getX() - origin.getX()) > 4
                || Math.abs(entry.getKey().getZ() - origin.getZ()) > 4) continue;
            var dock = dock(entry.getKey());
            if (dock == null || !onPad(dock, origin) || seed(dock) == null) continue;
            var selected = seed(dock);
            if(selected==Material.BIRCH_SAPLING && dock.getPersistentDataContainer().has(Mooshroom.ID)
                    !="sapling".equals(Mooshroom.part(origin)))continue;
            if (ChopblockGrowth.mushroom(selected) && !origin.equals(pad(dock))) continue;
            var produced = ChopblockGrowth.wood(event, selected);
            if (produced.isEmpty() || produced.size() > MAX_TRACKED_WOOD + 2048) continue;
            long logs = produced.stream().filter(b -> !(b.getBlockData() instanceof Leaves)).count();
            if (logs == 0 || logs > MAX_TRACKED_WOOD) continue;
            var timber = produced.stream().map(state -> new Timber(state.getBlock(), state.getBlockData().getAsString()))
                .sorted(java.util.Comparator.comparing(Timber::leaf).thenComparingInt(Timber::y).reversed()).toList();
            boolean giant = ChopblockGrowth.twoByTwo(event);
            var anchor = entry.getKey();
            Bukkit.getScheduler().runTask(plugin, () -> {
                var current = dock(anchor);
                if (!event.isCancelled() && current != null && seed(current) == selected
                    && docks.getOrDefault(anchor, List.of()).isEmpty()) {
                    if (giant) current.getPersistentDataContainer().set(GIANT, PersistentDataType.BYTE, (byte) 1);
                    save(current, timber);
                }
            });
            return;
        }
    }

    private void invalidate(Block replaced) {
        for (var entry : docks.entrySet()) {
            if (entry.getKey().getWorld() != replaced.getWorld() || entry.getValue().isEmpty()
                || Math.abs(entry.getKey().getX() - replaced.getX()) > 16
                || Math.abs(entry.getKey().getZ() - replaced.getZ()) > 16) continue;
            var retained = entry.getValue().stream().filter(wood -> wood.x() != replaced.getX()
                || wood.y() != replaced.getY() || wood.z() != replaced.getZ()).toList();
            if (retained.size() != entry.getValue().size()) {
                var dock = dock(entry.getKey());
                if (dock != null) save(dock, retained);
            }
        }
    }

    @EventHandler public void load(ChunkLoadEvent event) { track(event.getChunk()); }

    private void track(org.bukkit.Chunk chunk) {
        for (var tile : chunk.getTileEntities(false)) {
            if (!(tile instanceof Barrel barrel) || !barrel.getPersistentDataContainer().has(OWNER)) continue;
            var queued = barrel.getPersistentDataContainer().getOrDefault(WOOD, PersistentDataType.LIST.strings(), List.of());
            docks.put(barrel.getBlock(), queued.stream().map(Timber::decode).toList());
            faces.show(barrel.getBlock(), front(barrel), MODEL);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        faces.remove(chunk);
        docks.keySet().removeIf(b -> b.getWorld() == chunk.getWorld() && b.getX() >> 4 == chunk.getX() && b.getZ() >> 4 == chunk.getZ());
        orchardCursor.keySet().retainAll(docks.keySet());
    }

    private void save(Barrel dock, List<Timber> wood) {
        var data = dock.getPersistentDataContainer();
        if (wood.isEmpty() || !wood.getFirst().encode().equals(data.get(ROLL_AT, PersistentDataType.STRING))) {
            data.remove(ROLL);
            data.remove(ROLL_AT);
        }
        if (wood.isEmpty()) data.remove(WOOD);
        else data.set(WOOD, PersistentDataType.LIST.strings(), wood.stream().map(Timber::encode).toList());
        if (dock.update(false, false)) docks.put(dock.getBlock(), wood);
    }

    private void tick() {
        var queue = new ArrayList<>(docks.keySet());
        for (var block : queue.subList(0, Math.min(MAX_DOCKS_PER_PULSE, queue.size()))) {
            var wood = docks.remove(block);
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) continue;
            var dock = dock(block);
            if (dock == null) { faces.remove(block); continue; }
            docks.put(block, wood);
            var owner = Bukkit.getPlayer(UUID.fromString(dock.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING)));
            if (owner == null || owner.getWorld() != block.getWorld() || owner.getGameMode() != GameMode.SURVIVAL) continue;
            if (MachineDock.paused(dock)) continue;
            if (!wood.isEmpty()) harvest(dock, owner, wood);
            else if (dock.getPersistentDataContainer().has(ORCHARD, PersistentDataType.BYTE)) orchard(dock, owner);
            else plant(dock, owner);
        }
    }

    private void orchard(Barrel dock, Player owner) {
        final int width = 15, depth = 32, layers = 45;
        final int cells = depth * width * layers;
        final int scanBudget = 324; // Keep work per pass independent of field size.
        var anchor = dock.getBlock();
        var world = anchor.getWorld();
        var ahead = front(dock);
        var side = right(ahead);
        int next = orchardCursor.getOrDefault(anchor, 0);
        for (int checked = 0; checked < scanBudget; checked++) {
            int cell = next;
            next = (next + 1) % cells;
            int y = anchor.getY() + cell / (width * depth) - 4;
            int forward = 1 + cell / width % depth;
            int sideways = cell % width - width / 2;
            int x = anchor.getX() + ahead.getModX() * forward + side.getModX() * sideways;
            int z = anchor.getZ() + ahead.getModZ() * forward + side.getModZ() * sideways;
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
            var block = world.getBlockAt(x, y, z);
            if (block.getType() != Material.COCOA || !(block.getBlockData() instanceof org.bukkit.block.data.type.Cocoa pod)
                || pod.getAge() != pod.getMaximumAge()) continue;
            var results = orchardYields(block);
            if (results == null || results.isEmpty()) continue;
            var stock = MachineDock.inventory(dock,true);
            var output = MachineDock.inventory(dock,false);
            if (stock == null || output == null) return;
            var permission = new BlockBreakEvent(block, owner);
            permission.setDropItems(false);
            permission.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(permission);
            if (permission.isCancelled() || !block.getBlockData().equals(pod)) continue;
            var deposit = orchardDeposit(stock, output, results);
            if (deposit == null) { next = cell; break; }
            if (!power.draw(anchor, TIME_PER_LOG)) { next = cell; break; }
            pod.setAge(0);
            block.setBlockData(pod, false);
            deposit.run();
            break;
        }
        orchardCursor.put(anchor, next);
    }

    static Runnable orchardDeposit(Inventory stock, Inventory output, List<ItemStack> results) {
        boolean separateSeeds = results.stream().anyMatch(i -> i.getType() == Material.APPLE || orchardSeed(i));
        if (!separateSeeds) {
            var target = fits(stock, results) ? stock : fits(output, results) ? output : null;
            return target == null ? null : () -> results.forEach(target::addItem);
        }
        // A standalone dock has only one inventory. Wait for separate chests.
        if (stock.equals(output) || stock.getLocation() != null && stock.getLocation().equals(output.getLocation())) return null;
        var seeds = new Slots(stock);
        var fruit = new Slots(output);
        for (var item : results) {
            if (orchardSeed(item)) seeds.offer(item, item.getAmount()); // burn only the excess
            else if (fruit.offer(item, item.getAmount()) != 0) return null;
        }
        return () -> { fruit.commit(); seeds.commit(); };
    }

    private static boolean orchardSeed(ItemStack item) {
        if (!item.hasItemMeta()) return false;
        String id = item.getItemMeta().getPersistentDataContainer().get(REGIONAL_ITEM, PersistentDataType.STRING);
        return "apple_seeds".equals(id) || "date_seeds".equals(id);
    }

    /** Whether every stack fits together, merging into partial stacks and then empty slots. */
    static boolean fits(Inventory inv, List<ItemStack> items) {
        var slots = new ItemStack[inv.getSize()];
        for (int i = 0; i < slots.length; i++) { var item = inv.getItem(i); slots[i] = item == null ? null : item.clone(); }
        for (var item : items) {
            int left = item.getAmount();
            for (int i = 0; i < slots.length && left > 0; i++) {
                if (slots[i] == null || slots[i].isEmpty() || !slots[i].isSimilar(item)) continue;
                int add = Math.min(left, Math.min(inv.getMaxStackSize(), item.getMaxStackSize()) - slots[i].getAmount());
                if (add > 0) { slots[i].setAmount(slots[i].getAmount() + add); left -= add; }
            }
            for (int i = 0; i < slots.length && left > 0; i++) {
                if (slots[i] != null && !slots[i].isEmpty()) continue;
                int add = Math.min(left, Math.min(inv.getMaxStackSize(), item.getMaxStackSize()));
                slots[i] = item.asQuantity(add);
                left -= add;
            }
            if (left > 0) return false;
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> orchardYields(Block block) {
        var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (jarvis == null || !jarvis.isEnabled()) return null;
        try {
            return (List<ItemStack>) jarvis.getClass().getMethod("orchardYields", Block.class).invoke(jarvis, block);
        } catch (ReflectiveOperationException unavailable) {
            var single = orchardYield(block);
            return single == null ? null : List.of(single);
        }
    }

    private static ItemStack orchardYield(Block block) {
        var jarvis = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (jarvis == null || !jarvis.isEnabled()) return null;
        try {
            return (ItemStack) jarvis.getClass().getMethod("orchardYield", Block.class).invoke(jarvis, block);
        } catch (ReflectiveOperationException unavailable) {
            return null;
        }
    }

    // Reserve slots across the entire loot roll before clearing a leaf.
    static final class Slots {
        final Inventory inventory;
        final java.util.Map<Integer,ItemStack> changes = new LinkedHashMap<>();
        Slots(Inventory inventory) { this.inventory = inventory; }

        int offer(ItemStack item, int left) {
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int i = 0; i < inventory.getSize() && left > 0; i++) {
                    var current = changes.getOrDefault(i, inventory.getItem(i));
                    boolean empty = current == null || current.isEmpty();
                    if (empty != (pass == 1) || !empty && !current.isSimilar(item)) continue;
                    int count = empty ? 0 : current.getAmount();
                    int add = Math.min(left, Math.min(item.getMaxStackSize(), inventory.getMaxStackSize()) - count);
                    if (add <= 0) continue;
                    changes.put(i, item.asQuantity(count + add));
                    left -= add;
                }
            }
            return left;
        }
        void commit() { changes.forEach(inventory::setItem); }
    }

    static boolean routeLeafDrop(Slots stock, Slots cargo, ItemStack item) {
        if (item.getType() == Material.STICK) return true;
        if (ChopblockGrowth.planting(item.getType())) {
            stock.offer(item, item.getAmount()); // discard excess planting stock only
            return true;
        }
        return cargo.offer(item, item.getAmount()) == 0;
    }

    private void stripLeaves(Barrel dock, Player owner, List<Timber> queue) {
        var world = dock.getWorld();
        var input = MachineDock.inventory(dock, true);
        var output = MachineDock.inventory(dock, false);
        if (input == null || output == null) return;
        var data = dock.getPersistentDataContainer();
        boolean rolled = false;
        int done = 0;
        var hoe = new ItemStack(Material.DIAMOND_HOE);
        for (; done < Math.min(8, queue.size()); done++) {
            var next = queue.get(done);
            if (!next.leaf() || !world.isChunkLoaded(next.x() >> 4, next.z() >> 4)) break;
            var block = world.getBlockAt(next.x(), next.y(), next.z());
            if (!(block.getBlockData() instanceof Leaves leaves) || leaves.isPersistent()
                || !next.blockData().startsWith(block.getType().getKey().toString() + "[")) continue;
            var permission = new BlockBreakEvent(block, owner);
            permission.setDropItems(false);
            permission.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(permission);
            if (permission.isCancelled() || !leaves.equals(block.getBlockData())) break;

            // Keep the same random drops while waiting on power, output space or a reload.
            ItemStack[] loot;
            if (next.encode().equals(data.get(ROLL_AT, PersistentDataType.STRING)) && data.has(ROLL, PersistentDataType.BYTE_ARRAY)) {
                loot = ItemStack.deserializeItemsFromBytes(data.get(ROLL, PersistentDataType.BYTE_ARRAY));
            } else {
                boolean custom="leaves".equals(Mooshroom.part(block));
                var drops = custom?new ArrayList<ItemStack>():new ArrayList<>(block.getDrops(hoe, owner));
                if(custom && java.util.concurrent.ThreadLocalRandom.current().nextInt(10)==0)drops.add(Mooshroom.item("sapling"));
                // Mangrove leaves normally rely on hanging propagules, absent on this spruce canopy.
                if (block.getType() == Material.MANGROVE_LEAVES
                    && data.getOrDefault(GIANT, PersistentDataType.BYTE, (byte) 0) != 0
                    && java.util.concurrent.ThreadLocalRandom.current().nextInt(20) == 0)
                    drops.add(new ItemStack(Material.MANGROVE_PROPAGULE));
                loot = drops.toArray(ItemStack[]::new);
                for (var item : loot) if (Mooshroom.part(item)==null && !MachineOutput.mark(item, world)) {
                    if (done > 0) save(dock, queue.subList(done, queue.size()));
                    return;
                }
                rolled = true;
                data.set(ROLL_AT, PersistentDataType.STRING, next.encode());
                data.set(ROLL, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(loot));
            }
            var stock = new Slots(input);
            var cargo = input.equals(output) || input.getLocation() != null && input.getLocation().equals(output.getLocation())
                ? stock : new Slots(output);
            boolean fits = true;
            for (var item : loot) {
                if (!routeLeafDrop(stock, cargo, item)) { fits = false; break; }
            }
            if (!fits || !power.draw(dock.getBlock(), 1)) break;
            Mooshroom.clear(block);
            block.setType(leaves.isWaterlogged() ? Material.WATER : Material.AIR, true);
            stock.commit();
            if (cargo != stock) cargo.commit();
            data.remove(ROLL);
            data.remove(ROLL_AT);
        }
        if (done > 0 || rolled) save(dock, List.copyOf(queue.subList(done, queue.size())));
    }

    private void harvest(Barrel dock, Player owner, List<Timber> wood) {
        var world = dock.getWorld();
        if (wood.getFirst().leaf()) {
            stripLeaves(dock, owner, wood);
            return;
        }
        for (int i = 0; i < wood.size(); ++i) {
            var log = wood.get(i);
            if (!world.isChunkLoaded(log.x() >> 4, log.z() >> 4)) continue;
            var block = world.getBlockAt(log.x(), log.y(), log.z());
            // Cap face flags can change after a neighbouring block is removed.
            var type = block.getType();
            boolean sameMushroom = ChopblockGrowth.mushroom(seed(dock))
                && (type == Material.MUSHROOM_STEM || ChopblockGrowth.yieldType(type) == seed(dock))
                && log.blockData().split("\\[", 2)[0].equals(type.getKey().toString());
            if (sameMushroom || block.getBlockData().getAsString().equals(log.blockData())) {
                var inv = MachineDock.inventory(dock,false);
                if (inv == null) return;
                var result = "log".equals(Mooshroom.part(block))?Mooshroom.item("log"):new ItemStack(ChopblockGrowth.yieldType(type));
                if (ChopblockGrowth.mushroom(result.getType())) {
                    var stock = MachineDock.inventory(dock, true);
                    if (stock == null) return;
                    if (stockSlot(stock, result.getType()) < 0) inv = stock;
                }
                if (Mooshroom.part(result)==null && !MachineOutput.mark(result, block.getWorld())) return;
                int output = room(inv, result);
                if (output < 0) return;
                var permission = new BlockBreakEvent(block, owner);
                permission.setDropItems(false);
                permission.setExpToDrop(0);
                Bukkit.getPluginManager().callEvent(permission);
                if (permission.isCancelled() || !power.draw(dock.getBlock(), TIME_PER_LOG)) return;
                boolean wet = block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged();
                Mooshroom.clear(block);
                block.setType(wet ? Material.WATER : Material.AIR, true);
                var existing = inv.getItem(output);
                inv.setItem(output, existing == null || existing.isEmpty() ? result : existing.asQuantity(existing.getAmount() + 1));
            }
            var remainder = new ArrayList<>(wood);
            remainder.remove(i);
            save(dock, remainder);
            return;
        }
    }

    // Reserve all output space before touching the ripe pod or drawing power.
    private static int planDeposit(Inventory inv, ItemStack result, int left, List<Runnable> deposits) {
        for (int pass=0; pass<2 && left>0; pass++) {
            for (int i=0; i<inv.getSize() && left>0; i++) {
                var old=inv.getItem(i);
                boolean empty=old==null || old.isEmpty();
                if (empty != (pass==1) || !empty && !old.isSimilar(result)) continue;
                int count=empty ? 0 : old.getAmount();
                int add=Math.min(left, Math.min(inv.getMaxStackSize(),result.getMaxStackSize())-count);
                if (add<=0) continue;
                int slot=i;
                deposits.add(()->inv.setItem(slot,result.asQuantity(count+add)));
                left-=add;
            }
        }
        return left;
    }

    private static int room(Inventory inventory, ItemStack result) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack != null && stack.isSimilar(result) && stack.getAmount() + result.getAmount() <= stack.getMaxStackSize()) return slot;
        }
        return inventory.firstEmpty();
    }

    static int stockSlot(Inventory inventory, Material seed) {
        for (int i = 0; i < inventory.getSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack == null || stack.getType() != seed) continue;
            if (stack.hasItemMeta()) {
                var tags = stack.getItemMeta().getPersistentDataContainer();
                if (tags.has(REGIONAL_ITEM) || tags.has(new NamespacedKey("executableitems","ei-id"))
                    || tags.has(new NamespacedKey("dunerealms","preview_only"))) continue;
            }
            return i;
        }
        return -1;
    }

    private void fertilize(Barrel dock, Block center) {
        var stock = MachineDock.inventory(dock, true);
        if (stock == null || MachineDock.inventory(dock, false) == null) return;
        int slot = stockSlot(stock, Material.BONE_MEAL);
        if (slot < 0 || center.getY() + 5 >= center.getWorld().getMaxHeight()) return;
        // Don't keep spending meal against a low ceiling.
        for (int height = 1; height <= 5; height++)
            if (!center.getRelative(BlockFace.UP, height).getType().isAir()) return;
        if (!power.draw(dock.getBlock(), TIME_PER_LOG)) return;
        var meal = stock.getItem(slot);
        stock.setItem(slot, meal.getAmount() == 1 ? null : meal.asQuantity(meal.getAmount() - 1));
        center.applyBoneMeal(BlockFace.UP);
    }

    private void plant(Barrel dock, Player owner) {
        var seed = seed(dock);
        if (seed == null) return;
        var center = pad(dock);
        var ahead = front(dock);
        var right = right(ahead);
        boolean giant = dock.getPersistentDataContainer().getOrDefault(GIANT, PersistentDataType.BYTE, (byte) 0) != 0;
        var footprint = giant ? List.of(center, center.getRelative(ahead), center.getRelative(right),
            center.getRelative(ahead).getRelative(right)) : List.of(center);
        var positions = new ArrayList<Block>();
        for (var target : footprint) {
            if (!target.getWorld().isChunkLoaded(target.getX() >> 4, target.getZ() >> 4)) return;
            if (target.getType() == seed) {
                if (ChopblockGrowth.mushroom(seed)) {
                    fertilize(dock, target);
                    return;
                }
                continue;
            }
            if (!ChopblockGrowth.vacant(seed, target.getType())) return;
            positions.add(target);
        }
        if (positions.isEmpty()) return;
        var inventory = MachineDock.inventory(dock,true);
        if (inventory == null) return;
        boolean custom=seed==Material.BIRCH_SAPLING && dock.getPersistentDataContainer().has(Mooshroom.ID);
        int needed = positions.size();
        var reserved = new java.util.LinkedHashMap<Integer,ItemStack>();
        for (int i = 0; i < inventory.getSize() && needed > 0; i++) {
            var stack = inventory.getItem(i);
            if (stack == null || stack.getType() != seed) continue;
            if(custom!="sapling".equals(Mooshroom.part(stack)))continue;
            if (stack.hasItemMeta()) {
                var tags = stack.getItemMeta().getPersistentDataContainer();
                if (tags.has(REGIONAL_ITEM) || tags.has(new NamespacedKey("executableitems","ei-id"))
                    || tags.has(new NamespacedKey("dunerealms","preview_only"))) continue;
            }
            reserved.put(i,stack.clone());
            needed -= stack.getAmount();
        }
        if (needed > 0) return;
        var before = new ArrayList<org.bukkit.block.BlockState>();
        for (var target : positions) {
            if (!target.getWorld().isChunkLoaded(target.getX() >> 4, target.getZ() >> 4)) return;
            if (!ChopblockGrowth.vacant(seed, target.getType())) return;
            var soil = target.getRelative(BlockFace.DOWN).getType();
            if (!ChopblockGrowth.soil(seed, soil)) return;
            if (ChopblockGrowth.mushroom(seed) && !target.canPlace(seed.createBlockData())) return;
            before.add(target.getState());
        }
        for (int i = 0; i < positions.size(); i++) {
            var target = positions.get(i);
            var sapling = seed.createBlockData();
            if (sapling instanceof Waterlogged waterlogged) waterlogged.setWaterlogged(target.getType() == Material.WATER);
            target.setBlockData(sapling, false);
            var place = new BlockPlaceEvent(target, before.get(i), target.getRelative(BlockFace.DOWN),
                custom?Mooshroom.item("sapling"):new ItemStack(seed), owner, true, EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(place);
            if (place.isCancelled() || !place.canBuild() || target.getType() != seed) {
                for (int done = i; done >= 0; done--) before.get(done).update(true, false);
                return;
            }
        }
        if (reserved.entrySet().stream().anyMatch(e -> !e.getValue().equals(inventory.getItem(e.getKey())))) {
            for (var state : before) state.update(true,false);
            return;
        }
        if(custom)for(var b:positions)Mooshroom.mark(b,"sapling");
        int remaining = positions.size();
        for (var entry : reserved.entrySet()) {
            var stock = entry.getValue();
            int take = Math.min(remaining, stock.getAmount());
            inventory.setItem(entry.getKey(),take == stock.getAmount() ? null : stock.asQuantity(stock.getAmount()-take));
            remaining -= take;
        }
    }
}
