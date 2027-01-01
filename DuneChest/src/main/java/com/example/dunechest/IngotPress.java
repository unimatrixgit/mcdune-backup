package com.example.dunechest;

import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;

/** Minor Guild Freighter: a single, atomic single-material press cycle. */
final class IngotPress {
    private static final NamespacedKey TIN = new NamespacedKey("dunetekkit", "tin_block");

    private static final NamespacedKey RAW_TIN = new NamespacedKey("dunetekkit", "raw_tin_block");
    private static final java.util.Map<Material, Material> BLOCKS = java.util.Map.ofEntries(
        java.util.Map.entry(Material.IRON_INGOT, Material.IRON_BLOCK),
        java.util.Map.entry(Material.COPPER_INGOT, Material.COPPER_BLOCK),
        java.util.Map.entry(Material.GOLD_INGOT, Material.GOLD_BLOCK),
        java.util.Map.entry(Material.NETHERITE_INGOT, Material.NETHERITE_BLOCK),
        java.util.Map.entry(Material.RAW_IRON, Material.RAW_IRON_BLOCK),
        java.util.Map.entry(Material.RAW_COPPER, Material.RAW_COPPER_BLOCK),
        java.util.Map.entry(Material.RAW_GOLD, Material.RAW_GOLD_BLOCK),
        java.util.Map.entry(Material.REDSTONE, Material.REDSTONE_BLOCK),
        java.util.Map.entry(Material.LAPIS_LAZULI, Material.LAPIS_BLOCK),
        java.util.Map.entry(Material.DIAMOND, Material.DIAMOND_BLOCK),
        java.util.Map.entry(Material.EMERALD, Material.EMERALD_BLOCK),
        java.util.Map.entry(Material.COAL, Material.COAL_BLOCK),
        java.util.Map.entry(Material.RESIN_CLUMP, Material.RESIN_BLOCK),
        java.util.Map.entry(Material.WHEAT, Material.HAY_BLOCK),
        java.util.Map.entry(Material.DRIED_KELP, Material.DRIED_KELP_BLOCK),
        java.util.Map.entry(Material.BONE_MEAL, Material.BONE_BLOCK),
        java.util.Map.entry(Material.SLIME_BALL, Material.SLIME_BLOCK),
        java.util.Map.entry(Material.MELON_SLICE, Material.MELON),
        java.util.Map.entry(Material.BAMBOO, Material.BAMBOO_BLOCK),
        java.util.Map.entry(Material.NETHER_WART, Material.NETHER_WART_BLOCK),
        java.util.Map.entry(Material.BRICK, Material.BRICKS),
        java.util.Map.entry(Material.NETHER_BRICK, Material.NETHER_BRICKS),
        java.util.Map.entry(Material.RESIN_BRICK, Material.RESIN_BRICKS),
        java.util.Map.entry(Material.QUARTZ, Material.QUARTZ_BLOCK),
        java.util.Map.entry(Material.AMETHYST_SHARD, Material.AMETHYST_BLOCK),
        java.util.Map.entry(Material.CLAY_BALL, Material.CLAY),
        java.util.Map.entry(Material.SAND, Material.SANDSTONE),
        java.util.Map.entry(Material.RED_SAND, Material.RED_SANDSTONE),
        java.util.Map.entry(Material.SNOWBALL, Material.SNOW_BLOCK),
        java.util.Map.entry(Material.GLOWSTONE_DUST, Material.GLOWSTONE),
        java.util.Map.entry(Material.PRISMARINE_SHARD, Material.PRISMARINE),
        java.util.Map.entry(Material.MAGMA_CREAM, Material.MAGMA_BLOCK),
        java.util.Map.entry(Material.STRING, Material.WHITE_WOOL),
        java.util.Map.entry(Material.FLINT, Material.GRAVEL),
        java.util.Map.entry(Material.HONEYCOMB, Material.HONEYCOMB_BLOCK),
        java.util.Map.entry(Material.ICE, Material.PACKED_ICE),
        java.util.Map.entry(Material.PACKED_ICE, Material.BLUE_ICE),
        java.util.Map.entry(Material.POINTED_DRIPSTONE, Material.DRIPSTONE_BLOCK),
        java.util.Map.entry(Material.POPPED_CHORUS_FRUIT, Material.PURPUR_BLOCK),
        java.util.Map.entry(Material.HONEY_BOTTLE, Material.HONEY_BLOCK));

    static int cost(Material block) {
        if (block.name().equals("SULFUR")) return 4;
        return switch (block) {
            case BRICKS, NETHER_BRICKS, RESIN_BRICKS, QUARTZ_BLOCK, AMETHYST_BLOCK, CLAY, SANDSTONE, RED_SANDSTONE, SNOW_BLOCK, GLOWSTONE, PRISMARINE, MAGMA_BLOCK, WHITE_WOOL, GRAVEL, HONEYCOMB_BLOCK, DRIPSTONE_BLOCK, PURPUR_BLOCK, HONEY_BLOCK -> 4;
            default -> 9;
        };
    }

    static Material input(ItemStack item) {
        if (item == null || item.isEmpty()) return null;
        Material block = BLOCKS.get(item.getType());
        if (item.getType().name().equals("SULFUR_SPIKE")) block = Material.getMaterial("SULFUR");
        if (item.getType().name().equals("SULFUR")) block = Material.getMaterial("POTENT_SULFUR");
        if (block != null)
            return item.getType().getKey().toString().equals(GuildFreight.identity(item)) ? block : null;
        if (item.getType() == Material.BARREL) return null;
        boolean raw = "regional:raw_tin".equals(GuildFreight.identity(item));
        if (!raw && !"regional:tin_ingot".equals(GuildFreight.identity(item))) return null;
        if (!(Bukkit.getRecipe(raw ? RAW_TIN : TIN) instanceof ShapedRecipe recipe)) return null;
        return matchesTinGrid(recipe, item) ? (raw ? Material.POLISHED_BASALT : Material.PETRIFIED_OAK_SLAB) : null;
    }

    // Paper rebuilds the registered recipe with positional symbols a through i.
    static boolean matchesTinGrid(ShapedRecipe recipe, ItemStack sample) {
        String[] rows = recipe.getShape();
        if (rows.length != 3) return false;
        var choices = recipe.getChoiceMap();
        for (String row : rows) {
            if (row.length() != 3) return false;
            for (int col = 0; col < 3; col++) {
                char symbol = row.charAt(col);
                var choice = choices.get(symbol);
                if (symbol == ' ' || choice == null || !choice.test(sample)) return false;
            }
        }
        return true;
    }

    static boolean output(ItemStack item) {
        if (item == null || item.isEmpty()) return false;
        if (item.getType() == Material.PETRIFIED_OAK_SLAB) return "item:tin_block".equals(GuildFreight.identity(item));
        if (item.getType() == Material.POLISHED_BASALT) return "item:raw_tin_block".equals(GuildFreight.identity(item));
        return (item.getType().name().equals("SULFUR") || item.getType().name().equals("POTENT_SULFUR") || BLOCKS.containsValue(item.getType()) || item.getType() == Material.PRISMARINE_BRICKS || item.getType() == Material.GLASS_BOTTLE) && item.getType().getKey().toString().equals(GuildFreight.identity(item));
    }

    static Material selectedInput(ItemStack sample, String key) {
        Material block = input(sample);
        if (block == Material.PRISMARINE && "PRISMARINE_BRICKS".equals(key)) return Material.PRISMARINE_BRICKS;
        return block != null && (key == null || block.name().equals(key)) ? block : null;
    }

    static String key(ItemStack sample) {
        Material material = input(sample);
        return material == null ? null : material.name();
    }

    static java.util.List<Material> recipes() {
        var types = new java.util.ArrayList<>(BLOCKS.values());
        types.add(Material.PRISMARINE_BRICKS);
        for (String id : new String[]{"SULFUR","POTENT_SULFUR"}) {
            Material type = Material.getMaterial(id);
            if (type != null) types.add(type);
        }
        if (Bukkit.getRecipe(TIN)!=null) types.add(Material.PETRIFIED_OAK_SLAB);
        if (Bukkit.getRecipe(RAW_TIN)!=null) types.add(Material.POLISHED_BASALT);
        types.sort(java.util.Comparator.comparing(IngotPress::label));
        return types;
    }

    static String label(Material block) {
        if(block==Material.PETRIFIED_OAK_SLAB) return "Tin Block";
        if(block==Material.POLISHED_BASALT) return "Raw Tin Block";
        String name=block.name().toLowerCase(java.util.Locale.ROOT).replace('_',' ');
        return Character.toUpperCase(name.charAt(0))+name.substring(1);
    }

    static String ingredient(Material block) {
        if(block==Material.PETRIFIED_OAK_SLAB) return "Tin ingot";
        if(block==Material.POLISHED_BASALT) return "Raw tin";
        if(block==Material.PRISMARINE_BRICKS) return "Prismarine shard";
        if(block.name().equals("SULFUR")) return "Sulfur spike";
        if(block.name().equals("POTENT_SULFUR")) return "Sulfur";
        return BLOCKS.entrySet().stream().filter(e -> e.getValue()==block)
            .map(e -> label(e.getKey())).findFirst().orElse("Material");
    }

    static ItemStack product(Material type) {
        if (type == Material.PETRIFIED_OAK_SLAB || type == Material.POLISHED_BASALT) {
            var recipe = Bukkit.getRecipe(type == Material.PETRIFIED_OAK_SLAB ? TIN : RAW_TIN);
            return recipe == null ? null : recipe.getResult().clone();
        }
        return new ItemStack(type);
    }

    static ItemStack[] press(ItemStack[] slots, String key, org.bukkit.World world) {
        return plan(slots, item -> selectedInput(item,key), type -> {
            var result=product(type);
            return result!=null && MachineOutput.mark(result,world) ? result : null;
        }, key == null);
    }

    static ItemStack[] plan(ItemStack[] slots, Function<ItemStack,Material> identify,
                            Function<Material,ItemStack> produce) {
        return plan(slots,identify,produce,true);
    }

    static ItemStack[] plan(ItemStack[] slots, Function<ItemStack,Material> identify,
                            Function<Material,ItemStack> produce, boolean automatic) {
        for (int i = 0; i < slots.length; i++) {
            var sample = slots[i];
            if (sample == null || sample.isEmpty()) continue;
            Material type = identify.apply(sample);
            if (type == null) continue;
            int required = cost(type);
            int units = sample.getAmount();
            for (int j = i + 1; j < slots.length && units < 9; j++)
                if (slots[j] != null && sample.isSimilar(slots[j])) units += slots[j].getAmount();
            if (units < required) continue;
            if (automatic && type == Material.PRISMARINE && units >= 9) {
                type = Material.PRISMARINE_BRICKS;
                required = 9;
            }
            var result = produce.apply(type);
            if(result==null) continue;
            if (type == Material.GRAVEL) result = result.asQuantity(2);
            if (type == Material.PURPUR_BLOCK) result = result.asQuantity(4);
            var next = GuildFreight.plan(slots, i, required, result);
            if (next == null) continue;
            if (type == Material.HONEY_BLOCK) {
                var empty = produce.apply(Material.GLASS_BOTTLE);
                if (empty==null) continue;
                var bottles = empty.asQuantity(4);
                int free = 0;
                while (free < next.length && next[free] != null && !next[free].isEmpty()) free++;
                if (free == next.length) continue;
                next[free] = bottles;
            }
            BoxingMachine.prioritize(next, result::isSimilar);
            return next;
        }
        return null;
    }
}
