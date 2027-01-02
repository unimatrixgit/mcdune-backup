package com.example.dunechest;

import java.util.*;
import java.util.function.BiPredicate;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;

/** Pure rules for the custom storage blocks: hopper tiers, filters, ender-chest colour frequencies and pad geometry. */
public final class StorageRules {
    private StorageRules() {}

    /** Speed hopper tier: moves {@code amount} items every {@code interval} ticks (vanilla: 1 item every 8 ticks). */
    public enum Tier {
        MK1(4, 1), MK2(4, 2), MK3(2, 4);
        public final int interval, amount;
        Tier(int interval, int amount) { this.interval = interval; this.amount = amount; }
        public static Tier of(int n) { return values()[Math.max(1, Math.min(3, n)) - 1]; }
        public double itemsPerSecond() { return 20.0 * amount / interval; }
    }

    static int split(int left, int right, int phase, int budget, java.util.function.IntBinaryOperator send) {
        while (budget > 0) {
            boolean first = phase < left;
            int request = Math.min(budget, (first ? left : left + right) - phase);
            int sent = send.applyAsInt(first ? 0 : 1, request);
            phase = (phase + sent) % (left + right);
            if (sent < request) break;
            budget -= sent;
        }
        return phase;
    }

    public static final int COLORS = 16;
    public static int wrap(int color) { return Math.floorMod(color, COLORS); }
    public static int cycle(int color, boolean forward) { return wrap(color + (forward ? 1 : -1)); }

    /** Frequency key: shared "a-b-c", or private "p:<owner>:a-b-c". */
    public static String frequency(int[] c, UUID privateOwner) {
        String f = wrap(c[0]) + "-" + wrap(c[1]) + "-" + wrap(c[2]);
        return privateOwner == null ? f : "p:" + privateOwner + ":" + f;
    }
    public static int[] parseColors(String s) {
        String[] p = s == null ? new String[0] : s.split(",");
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) try { c[i] = wrap(Integer.parseInt(p[i].trim())); } catch (RuntimeException e) { c[i] = 0; }
        return c;
    }
    public static String colorsToString(int[] c) { return wrap(c[0]) + "," + wrap(c[1]) + "," + wrap(c[2]); }

    /** Empty filter accepts everything; otherwise whitelist accepts listed types, blacklist rejects them. */
    public static boolean accepts(boolean whitelist, Collection<Material> filter, Material m) {
        if (filter.isEmpty()) return true;
        return whitelist == filter.contains(m);
    }

    /** Direction the viewer's right hand points when standing in front of a block whose front faces {@code front}. */
    public static int[] rightVector(BlockFace front) {
        return switch (front) { case SOUTH -> new int[]{1, 0}; case NORTH -> new int[]{-1, 0}; case EAST -> new int[]{0, -1}; case WEST -> new int[]{0, 1}; default -> new int[]{1, 0}; };
    }
    /** Local (0..1) x/z centre of pad i (0 = viewer's left) on the top of a block fronting {@code front}. */
    public static double[] padCentre(BlockFace front, int i) {
        double u = (i + 0.5) / 3.0; int[] r = rightVector(front);
        double x = r[0] == 0 ? 0.5 : (r[0] > 0 ? u : 1 - u), z = r[1] == 0 ? 0.5 : (r[1] > 0 ? u : 1 - u);
        return new double[]{x, z};
    }
    /** Which pad (0..2) a click at local x/z hit on the top face. */
    public static int padAt(BlockFace front, double lx, double lz) {
        int[] r = rightVector(front);
        double u = r[0] != 0 ? (r[0] > 0 ? lx : 1 - lx) : (r[1] > 0 ? lz : 1 - lz);
        return Math.max(0, Math.min(2, (int) Math.floor(u * 3)));
    }

    /** Most common material among stacks (ties by first seen), or null when empty. */
    public static Material mostCommon(Iterable<org.bukkit.inventory.ItemStack> stacks) {
        Map<Material, Integer> counts = new LinkedHashMap<>();
        for (var s : stacks) if (s != null && !s.getType().isAir()) counts.merge(s.getType(), s.getAmount(), Integer::sum);
        return pick(counts);
    }

    /** Material with the largest total (first seen wins ties), or null when empty. */
    public static Material pick(Map<Material, Integer> counts) {
        Material best = null; int max = 0;
        for (var e : counts.entrySet()) if (e.getValue() > max) { max = e.getValue(); best = e.getKey(); }
        return best;
    }

    /** Build a grid of real inputs and reserve their source slots without changing the inventory. */
    static int[] matchIngredients(ItemStack[] template, ItemStack[] source, ItemStack[] actualGrid,
                                  BiPredicate<ItemStack, ItemStack> matches) {
        int[] consumption = new int[source.length];
        for (int gridSlot = 0; gridSlot < template.length; gridSlot++) {
            ItemStack ingredient = template[gridSlot];
            if (ingredient == null || ingredient.isEmpty()) continue;
            int slot = 0;
            while (slot < source.length) {
                ItemStack stack = source[slot];
                if (stack != null && stack.getAmount() > consumption[slot] && matches.test(ingredient, stack)) break;
                slot++;
            }
            if (slot == source.length) return null;
            consumption[slot]++;
            actualGrid[gridSlot] = source[slot].asOne();
        }
        return consumption;
    }

    /** Only ordinary cursor moves below the preview may be handled by the server. */
    static boolean canUseRecipeCursor(ClickType click, InventoryAction action) {
        if (click != ClickType.LEFT && click != ClickType.RIGHT) return false;
        return switch (action) {
            case PICKUP_ALL, PICKUP_SOME, PICKUP_HALF, PICKUP_ONE,
                 PLACE_ALL, PLACE_SOME, PLACE_ONE, SWAP_WITH_CURSOR -> true;
            default -> false;
        };
    }

    static final Set<String> BLOCKED_TARGETS = Set.of("BREWING", "CRAFTER", "JUKEBOX", "LECTERN", "COMPOSTER", "DECORATED_POT", "CHISELED_BOOKSHELF", "BEACON", "ENCHANTING", "ANVIL", "SMITHING");
    public static boolean transferable(String inventoryType) { return !BLOCKED_TARGETS.contains(inventoryType); }
}
