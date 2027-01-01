package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmithingTransformRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** One EMC unit is one DuneRealms power. Recipes may lower, but never multiply, reference values. */
final class IncineratorEmc {
    private static final int FALLBACK = 1;
    private static final NamespacedKey CORE_ITEM = new NamespacedKey("dunerealms", "item");
    private static final Map<String,Integer> ANCHORS = Map.ofEntries(
        Map.entry("dunerealms:spice", 32768), Map.entry("dunerealms:light_spice", 8192),
        Map.entry("minecraft:stone", 1), Map.entry("minecraft:cobblestone", 1),
        Map.entry("minecraft:dirt", 1), Map.entry("minecraft:sand", 1),
        Map.entry("minecraft:coal", 128), Map.entry("minecraft:charcoal", 128),
        Map.entry("minecraft:redstone", 64), Map.entry("minecraft:iron_ingot", 256),
        Map.entry("minecraft:gold_ingot", 2048), Map.entry("minecraft:diamond", 8192),
        Map.entry("minecraft:emerald", 16384), Map.entry("minecraft:raw_iron", 256),
        Map.entry("minecraft:raw_gold", 2048), Map.entry("minecraft:coal_block", 1152),
        Map.entry("minecraft:copper_ingot", 128), Map.entry("minecraft:raw_copper", 128),
        Map.entry("minecraft:copper_ore", 256), Map.entry("minecraft:deepslate_copper_ore", 384),
        Map.entry("minecraft:iron_ore", 512), Map.entry("minecraft:deepslate_iron_ore", 768),
        Map.entry("minecraft:gold_ore", 4096), Map.entry("minecraft:deepslate_gold_ore", 6144),
        Map.entry("minecraft:oak_log", 32), Map.entry("minecraft:spruce_log", 32),
        Map.entry("minecraft:birch_log", 32), Map.entry("minecraft:jungle_log", 32),
        Map.entry("minecraft:acacia_log", 32), Map.entry("minecraft:dark_oak_log", 32),
        Map.entry("minecraft:mangrove_log", 32), Map.entry("minecraft:cherry_log", 32),
        Map.entry("minecraft:pale_oak_log", 32),
        Map.entry("minecraft:redstone_block", 576), Map.entry("minecraft:iron_block", 2304),
        Map.entry("minecraft:gold_block", 18432), Map.entry("minecraft:diamond_block", 73728),
        Map.entry("minecraft:emerald_block", 147456));
    private static volatile Map<String,Integer> values = ANCHORS;

    record Option(String key, String remainder) {}
    record Ingredient(List<Option> options, int amount) {}
    record Conversion(List<Ingredient> inputs, Map<String,Integer> outputs) {}

    private IncineratorEmc() {}

    static void start(Plugin plugin) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            var conversions = new ArrayList<Conversion>();
            var recipes = Bukkit.recipeIterator();
            while (recipes.hasNext()) {
                var conversion = nativeRecipe(recipes.next());
                if (conversion != null) conversions.add(conversion);
            }
            try (var stream = plugin.getResource("regional-cooking.json")) {
                if (stream != null) {
                    var data = JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
                    appendCatalogue(conversions,data);
                }
            } catch (java.io.IOException | RuntimeException failure) {
                plugin.getLogger().warning("Incinerator EMC could not read the regional cookbook: " + failure.getMessage());
            }
            values = calculate(ANCHORS,conversions);
        });
    }

    static int value(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        return values.getOrDefault(identity(stack), FALLBACK);
    }

    static String identity(ItemStack stack) {
        if (stack.hasItemMeta()) {
            var meta = stack.getItemMeta();
            var data = meta.getPersistentDataContainer();
            for (var key : List.of(RegionalFoodItem.FOOD_ID, RegionalFoodItem.ENGINE_ID, CORE_ITEM)) {
                String id = data.get(key,PersistentDataType.STRING);
                if (id == null || id.isBlank()) continue;
                String identity = id.contains(":") ? id : "dunerealms:" + id;
                if (identity.equals("dunerealms:spice") && !ExchangeInventory.rawSpice(stack)
                    || identity.equals("dunerealms:light_spice") && !ExchangeInventory.saleSpice(stack,"light")) {
                    return nativeKey(stack.getType());
                }
                return identity;
            }
            var model = meta.getItemModel();
            if (model != null) return model.toString();
        }
        return nativeKey(stack.getType());
    }

    private static String nativeKey(Material material) { return material.getKey().toString(); }

    private static Conversion nativeRecipe(Recipe recipe) {
        var result = recipe.getResult();
        if (result.isEmpty()) return null;
        var choices = new ArrayList<RecipeChoice>();
        boolean returnsRemainders = false;
        if (recipe instanceof ShapedRecipe shaped) {
            var map = shaped.getChoiceMap();
            for (String line : shaped.getShape()) {
                for (int i = 0; i < line.length(); i++) {
                    var ingredient = map.get(line.charAt(i));
                    if (ingredient != null) choices.add(ingredient);
                }
            }
            returnsRemainders = true;
        } else if (recipe instanceof ShapelessRecipe shapeless) {
            choices.addAll(shapeless.getChoiceList());
            returnsRemainders = true;
        } else if (recipe instanceof CookingRecipe<?> cooking) {
            choices.add(cooking.getInputChoice());
        } else if (recipe instanceof StonecuttingRecipe stonecutting) {
            choices.add(stonecutting.getInputChoice());
        } else if (recipe instanceof SmithingTransformRecipe smithing) {
            choices.add(smithing.getTemplate());
            choices.add(smithing.getBase());
            choices.add(smithing.getAddition());
        }
        if (choices.isEmpty()) return null;
        var inputs = new ArrayList<Ingredient>();
        for (var choice : choices) {
            var options = new LinkedHashSet<Option>();
            if (choice instanceof RecipeChoice.MaterialChoice match) {
                for (var material : match.getChoices()) options.add(new Option(nativeKey(material),remainder(material,returnsRemainders)));
            } else if (choice instanceof RecipeChoice.ExactChoice match) {
                for (var item : match.getChoices()) options.add(new Option(identity(item),remainder(item.getType(),returnsRemainders)));
            }
            if (options.isEmpty()) return null;
            inputs.add(new Ingredient(List.copyOf(options),1));
        }
        return new Conversion(inputs,Map.of(identity(result),result.getAmount()));
    }

    private static String remainder(Material material, boolean crafting) {
        var remainder = crafting ? material.getCraftingRemainingItem() : null;
        return remainder == null ? null : nativeKey(remainder);
    }

    private static void appendCatalogue(List<Conversion> conversions, JsonObject data) {
        appendRecipes(conversions,data,"items","id");
        appendRecipes(conversions,data,"additionalRecipes","output");
    }

    private static void appendRecipes(List<Conversion> conversions, JsonObject data, String section, String outputField) {
        if (!data.has(section)) return;
        for (var element : data.getAsJsonArray(section)) {
            var row = element.getAsJsonObject();
            var inputs = new ArrayList<Ingredient>();
            for (var ingredient : row.getAsJsonArray("inputs")) {
                var spec = ingredient.getAsJsonObject();
                String key = resolve(spec.get("id").getAsString());
                inputs.add(new Ingredient(List.of(new Option(key,null)),spec.get("amount").getAsInt()));
            }
            if (inputs.isEmpty()) continue;
            var outputs = new HashMap<String,Integer>();
            outputs.put(resolve(row.get(outputField).getAsString()),row.get("amount").getAsInt());
            if (row.has("byproduct")) outputs.merge(resolve(row.get("byproduct").getAsString()),1,Integer::sum);
            conversions.add(new Conversion(inputs,outputs));
        }
    }

    private static String resolve(String key) { return key.contains(":") ? key : "dunerealms:" + key; }

    static Map<String,Integer> calculate(Map<String,Integer> anchors, List<Conversion> conversions) {
        var calculated = new HashMap<>(anchors);
        Set<String> all = new HashSet<>();
        Set<String> outputKeys = new HashSet<>();
        for (var conversion : conversions) {
            outputKeys.addAll(conversion.outputs().keySet());
            for (var input : conversion.inputs()) for (var option : input.options()) {
                all.add(option.key());
                if (option.remainder() != null) all.add(option.remainder());
            }
        }
        all.addAll(outputKeys);
        for (String key : all) if (!outputKeys.contains(key)) calculated.putIfAbsent(key,FALLBACK);
        relax(calculated,conversions);
        // Ingredients in an unanchored cycle are burnable at fallback and cannot
        // inherit an arbitrarily high value from that cycle.
        for (String key : all) calculated.putIfAbsent(key,FALLBACK);
        relax(calculated,conversions);
        return Map.copyOf(calculated);
    }

    private static void relax(Map<String,Integer> values, List<Conversion> conversions) {
        boolean changed;
        do {
            changed = false;
            for (var conversion : conversions) {
                long cost = cost(values,conversion);
                if (cost < 0) continue;
                int quantity = conversion.outputs().values().stream().mapToInt(Integer::intValue).sum();
                if (quantity < 1) continue;
                int each = (int) Math.clamp(cost / quantity,FALLBACK,Integer.MAX_VALUE);
                for (var output : conversion.outputs().keySet()) {
                    int old = values.getOrDefault(output,Integer.MAX_VALUE);
                    if (each < old) {
                        values.put(output,each);
                        changed = true;
                    }
                }
            }
        } while (changed);
    }

    private static long cost(Map<String,Integer> values, Conversion conversion) {
        long total = 0;
        for (var ingredient : conversion.inputs()) {
            int best = Integer.MAX_VALUE;
            for (var option : ingredient.options()) {
                var input = values.get(option.key());
                if (input == null) continue;
                int remainder = option.remainder() == null ? 0 : values.getOrDefault(option.remainder(),FALLBACK);
                best = Math.min(best,Math.max(FALLBACK,input-remainder));
            }
            if (best == Integer.MAX_VALUE) return -1;
            total += (long) best * ingredient.amount();
        }
        return total;
    }
}
