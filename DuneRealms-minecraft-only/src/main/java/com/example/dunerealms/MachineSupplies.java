package com.example.dunerealms;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;

/** Machine crates are identified by their tagged specification rather than the carrier material or display name. */
final class MachineSupplies {
    private static final NamespacedKey ID = new NamespacedKey("dunerealms", "machine_supply");
    private static final String WAND = "wand";
    private final List<NamespacedKey> recipes = new ArrayList<>();

    record Crate(MachineLedger.Kind kind, MachineRules.Type type) {}

    ItemStack crate(MachineLedger.Kind kind, MachineRules.Type type) {
        Material material = material(kind);
        String kindName = kind == MachineLedger.Kind.HARVESTER ? "Harvester" : "Refinery";
        return supply(material, kind.name() + ":" + type.name(), type.label() + " " + kindName,
            kind == MachineLedger.Kind.HARVESTER ? "Set a mining area and home with a Harvester Wand." : "Requires a clear 15 × 30 yard.");
    }

    ItemStack wand() {
        return supply(Material.BLAZE_ROD, WAND, "Harvester Wand", "Mark a mining area and a home.");
    }

    boolean isWand(ItemStack stack) {
        return stack != null && stack.getType() == Material.BLAZE_ROD && WAND.equals(id(stack));
    }

    boolean isWrench(ItemStack stack) {
        return stack != null && stack.getType() == Material.SHEARS && "wrench".equals(id(stack));
    }

    boolean isLandmark(ItemStack stack) {
        return stack != null && stack.getType() == Material.REDSTONE_TORCH && "landmark".equals(id(stack));
    }

    Crate parse(ItemStack stack) {
        String tag = id(stack);
        if (tag == null || !tag.contains(":")) return null;
        String[] parts = tag.split(":", -1);
        if (parts.length != 2) return null;
        try {
            var kind = MachineLedger.Kind.valueOf(parts[0]);
            var type = MachineRules.Type.valueOf(parts[1]);
            return stack.getType() == material(kind) ? new Crate(kind, type) : null;
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    void registerRecipes() {
        recipe("harvester_fremen", crate(MachineLedger.Kind.HARVESTER, MachineRules.Type.FREMEN),
            new String[] {" H ", "CPC", "SSS"},
            Map.of('H', Material.HOPPER, 'C', Material.COPPER_INGOT, 'P', Material.PISTON, 'S', Material.SANDSTONE));
        recipe("harvester_house", crate(MachineLedger.Kind.HARVESTER, MachineRules.Type.HOUSE),
            new String[] {"IHI", "DPD", "BBB"},
            Map.of('I', Material.IRON_INGOT, 'H', Material.HOPPER, 'D', Material.DIAMOND, 'P', Material.PISTON, 'B', Material.IRON_BLOCK));
        recipe("refinery_fremen", crate(MachineLedger.Kind.REFINERY, MachineRules.Type.FREMEN),
            new String[] {"SBS", "CFC", "SSS"},
            Map.of('S', Material.SANDSTONE, 'B', Material.CAULDRON, 'C', Material.COPPER_INGOT, 'F', Material.BLAST_FURNACE));
        recipe("refinery_house", crate(MachineLedger.Kind.REFINERY, MachineRules.Type.HOUSE),
            new String[] {"III", "DFD", "BBB"},
            Map.of('I', Material.IRON_INGOT, 'D', Material.DIAMOND, 'F', Material.BLAST_FURNACE, 'B', Material.IRON_BLOCK));
        recipe("harvester_wand", wand(), new String[] {" C ", " S ", " S "}, Map.of('C', Material.COMPASS, 'S', Material.STICK));
        registerLandmarkRecipes();
    }

    void registerLandmarkRecipes() {
        if (Bukkit.getRecipe(new NamespacedKey("dunerealms","machine_wrench"))==null)
            recipe("machine_wrench", supply(Material.SHEARS, "wrench", "Machine Wrench", "Link Landmark Torches to a machine."),
                new String[] {"I I", " C ", " I "}, Map.of('I', Material.IRON_INGOT, 'C', Material.COPPER_INGOT));
        if (Bukkit.getRecipe(new NamespacedKey("dunerealms","landmark_torch"))==null)
            recipe("landmark_torch", supply(Material.REDSTONE_TORCH, "landmark", "Landmark Torch", "Marks one corner of a work area.").asQuantity(2),
                new String[] {"T", "C", "Q"}, Map.of('T', Material.REDSTONE_TORCH, 'C', Material.COPPER_INGOT, 'Q', Material.QUARTZ));
    }

    void close() {
        recipes.forEach(Bukkit::removeRecipe);
        recipes.clear();
    }

    private void recipe(String id, ItemStack result, String[] shape, Map<Character, Material> ingredients) {
        var key = new NamespacedKey("dunerealms", id);
        var recipe = new ShapedRecipe(key, result).shape(shape);
        ingredients.forEach(recipe::setIngredient);
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Machine recipe conflicts: " + key);
        recipes.add(key);
    }

    private static Material material(MachineLedger.Kind kind) {
        return kind == MachineLedger.Kind.HARVESTER ? Material.MINECART : Material.BLAST_FURNACE;
    }

    private static ItemStack supply(Material material, String id, String label, String description) {
        var stack = new ItemStack(material);
        stack.editMeta(meta -> {
            meta.displayName(Component.text(label));
            meta.lore(List.of(Component.text(description)));
            meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, id);
        });
        return stack;
    }

    private static String id(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        return stack.getItemMeta().getPersistentDataContainer().get(ID, PersistentDataType.STRING);
    }
}
