package com.example.dunechest;

import java.util.*;
import java.util.function.Predicate;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** The three custom items, their recipes, and how to recognise them. */
public final class StorageItems {
    public static final String ENDER = "ender_chest", HOPPER = "speed_hopper", CRAFTER = "auto_crafter", WRENCH = "wrench", BEACON = "dune_beacon";
    static final String SPLITTER = "splitter";
    static final String PAINTBRUSH = "frequency_paintbrush";
    static final String POWERCORE_NAME = "Ixian Powercore MK XIV";
    static final String REPLICATOR_NAME = "Ixian Replicator MK XIV";

    static String hopperName(int tier) {
        return "Ixian sorting devices MK " + (StorageRules.Tier.of(tier).ordinal() + 1);
    }

    private final Plugin plugin; final NamespacedKey type, tier, colors, filter, whitelist, primary, secondary;

    StorageItems(Plugin plugin) {
        this.plugin = plugin;
        type = new NamespacedKey("dunechest", "storage_type"); tier = new NamespacedKey("dunechest", "storage_tier"); colors = new NamespacedKey("dunechest", "storage_colors");
        primary = new NamespacedKey("dunechest", "beacon_primary"); secondary = new NamespacedKey("dunechest", "beacon_secondary");
        filter = new NamespacedKey("dunechest", "storage_filter"); whitelist = new NamespacedKey("dunechest", "storage_whitelist");
    }

    public ItemStack create(String id, int tierNumber) {
        if (SPLITTER.equals(id)) {
            var splitter = create(HOPPER, 3);
            splitter.editMeta(meta -> {
                meta.getPersistentDataContainer().set(type, PersistentDataType.STRING, SPLITTER);
                meta.setItemModel(new NamespacedKey("dunerealms", "splitter_mk3"));
                meta.displayName(name("Ixian Splitter MK 3", NamedTextColor.GREEN));
                meta.lore(List.of(gray("Input above. Outputs left and right."),
                    gray("Right-click to set counts. Sneak to filter.")));
            });
            return splitter;
        }
        Material base = switch (id) { case PAINTBRUSH -> Material.BRUSH; case ENDER -> Material.ENDER_CHEST; case HOPPER -> Material.HOPPER; case WRENCH -> Material.KNOWLEDGE_BOOK; case BEACON -> Material.SEA_LANTERN; default -> Material.CRAFTING_TABLE; };
        ItemStack item = new ItemStack(base);
        ItemMeta m = item.getItemMeta();
        var pdc = m.getPersistentDataContainer(); pdc.set(type, PersistentDataType.STRING, id);
        List<Component> lore = new ArrayList<>();
        switch (id) {
            case ENDER -> { m.displayName(name("Ender Chest", NamedTextColor.LIGHT_PURPLE)); pdc.set(colors, PersistentDataType.STRING, "0,0,0");
                lore.add(gray("Chests with the same three colours share one inventory."));
                lore.add(gray("Right-click a dye on a pad, or use the colour menu.")); lore.add(gray("Your colours link your chests. Invite guests with /dunetekkit chest add.")); lore.add(gray("Sneak + empty hand: colour menu.")); m.setItemModel(new NamespacedKey("dunerealms", "ender_chest")); }
            case HOPPER -> { int t = Math.max(1, Math.min(3, tierNumber)); var tr = StorageRules.Tier.of(t); pdc.set(tier, PersistentDataType.INTEGER, t);
                m.displayName(name(hopperName(t), hopperColour(t)));
                lore.add(gray(String.format(Locale.ROOT, "%.0f items/s (vanilla 2.5)", tr.itemsPerSecond()))); lore.add(gray("Sneak + empty hand: item filter.")); lore.add(gray("Or left-click with a Wrench.")); m.setItemModel(new NamespacedKey("dunerealms", "speed_hopper_" + t)); }
            case BEACON -> { m.displayName(name(POWERCORE_NAME, NamedTextColor.AQUA));
                lore.add(gray("Works like a vanilla beacon, but with no beam")); lore.add(gray("and no need for open sky.")); lore.add(gray("Right-click to choose its effects."));
                m.setItemModel(new NamespacedKey("dunerealms", "dune_beacon")); }
            case PAINTBRUSH -> {
                m.setItemModel(brushModel(false));
                m.displayName(name("Clear Brush", NamedTextColor.WHITE));
                lore.add(gray("Sneak + right-click to copy chest colours or hopper filters."));
                lore.add(gray("Right-click to paste. Sneak + use in air to clear."));
            }
            case WRENCH -> { m.displayName(name("Wrench", NamedTextColor.GOLD)); lore.add(gray("Left-click a DuneChest device to open its panel.")); lore.add(gray("Works on Bedrock too.")); m.setItemModel(new NamespacedKey("dunerealms", "wrench")); m.setMaxStackSize(1); }
            default -> { m.displayName(name(REPLICATOR_NAME, NamedTextColor.GREEN)); lore.add(gray("Crafts from the container above into the container below.")); lore.add(gray("Right-click to set the recipe.")); }
        }
        m.lore(lore); m.setEnchantmentGlintOverride(!PAINTBRUSH.equals(id));
        item.setItemMeta(m); return item;
    }

    /** Item used by the overlay display on a placed Speed Hopper: custom model, spout down or sideways. */
    ItemStack hopperDisplayItem(int tierNumber, boolean side) {
        ItemStack it = new ItemStack(Material.HOPPER); ItemMeta m = it.getItemMeta();
        m.setItemModel(new NamespacedKey("dunerealms", "speed_hopper_" + Math.max(1, Math.min(3, tierNumber)) + (side ? "_side" : "")));
        it.setItemMeta(m); return it;
    }

    private static NamedTextColor hopperColour(int tier) {
        return tier == 1 ? NamedTextColor.GOLD : tier == 2 ? NamedTextColor.AQUA : NamedTextColor.LIGHT_PURPLE;
    }

    private static Component legacyHopperName(int tier) {
        return name("Speed Hopper Mk " + "I".repeat(tier), hopperColour(tier));
    }

    private static ItemStack withDisplayName(ItemStack original, Component label) {
        ItemStack copy = original.asOne();
        ItemMeta meta = copy.getItemMeta();
        meta.displayName(label);
        copy.setItemMeta(meta);
        return copy;
    }

    private static final NamespacedKey JARVIS_HEADER = new NamespacedKey("dunerealms", "metadata_lore_header");
    private static final NamespacedKey JARVIS_ORIGIN = new NamespacedKey("dunerealms", "origin_world");
    private static final List<NamespacedKey> JARVIS_GRADE_FIELDS = List.of(
            "quality", "equipment_mark", "item_class", "metadata_policy").stream()
            .map(key -> new NamespacedKey("dunerealms", key)).toList();

    private RecipeChoice hopperChoice(ItemStack current, int tier) {
        try {
            var factory = RecipeChoice.class.getMethod("predicateChoice", Predicate.class, ItemStack.class);
            Predicate<ItemStack> exactDevice = item -> item != null && !item.isEmpty()
                    && matchesCraftingIngredient(current, item);
            return (RecipeChoice) factory.invoke(null, exactDevice, current);
        } catch (NoSuchMethodException unavailable) {
            return new RecipeChoice.ExactChoice(current, withDisplayName(current, legacyHopperName(tier)));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot register the exact hopper upgrade ingredient", failure);
        }
    }

    boolean matchesCraftingIngredient(ItemStack template, ItemStack source) {
        if (template.isSimilar(source)) return true;
        if (template.getType() != source.getType()) return false;
        ItemStack comparableTemplate = withoutJarvisDecoration(template);
        ItemStack comparableSource = withoutJarvisDecoration(source);
        if (comparableTemplate.isSimilar(comparableSource)) return true;
        if (template.getType() != Material.HOPPER
                || !HOPPER.equals(typeOf(template)) || !HOPPER.equals(typeOf(source))) return false;
        int tier = tierOf(template);
        if (tier < 1 || tier > 3 || tierOf(source) != tier) return false;
        Component oldName = legacyHopperName(tier);
        Component currentName = name(hopperName(tier), hopperColour(tier));
        Component templateName = comparableTemplate.getItemMeta().displayName();
        Component sourceName = comparableSource.getItemMeta().displayName();
        boolean sameTierRename = oldName.equals(templateName) && currentName.equals(sourceName)
                || currentName.equals(templateName) && oldName.equals(sourceName);
        return sameTierRename && withDisplayName(comparableTemplate, sourceName).isSimilar(comparableSource);
    }

    /** Compare without JARVIS grading and origin display fields. The supplied item is never modified. */
    private static ItemStack withoutJarvisDecoration(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        if (!data.has(JARVIS_HEADER) && !data.has(JARVIS_ORIGIN)
                && JARVIS_GRADE_FIELDS.stream().noneMatch(data::has)) return item;
        var lore = new ArrayList<>(meta.hasLore() ? meta.lore() : List.<Component>of());
        var plain = PlainTextComponentSerializer.plainText();
        String header = data.get(JARVIS_HEADER, PersistentDataType.STRING);
        if (header != null && !lore.isEmpty() && header.equals(plain.serialize(lore.getFirst()))) {
            lore.removeFirst();
            if (!lore.isEmpty() && plain.serialize(lore.getFirst()).isBlank()) lore.removeFirst();
        }
        if (data.has(JARVIS_ORIGIN, PersistentDataType.STRING) && !lore.isEmpty()
                && plain.serialize(lore.getLast()).startsWith("Origin world: ")) lore.removeLast();
        data.remove(JARVIS_HEADER);
        data.remove(JARVIS_ORIGIN);
        JARVIS_GRADE_FIELDS.forEach(data::remove);
        meta.lore(lore.isEmpty() ? null : lore);
        ItemStack copy = item.asOne();
        copy.setItemMeta(meta);
        return copy;
    }

    private static Component name(String s, NamedTextColor c) { return Component.text(s, c).decoration(TextDecoration.ITALIC, false); }
    private static Component gray(String s) { return Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false); }

    public String typeOf(ItemStack item) { return item == null || !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(type, PersistentDataType.STRING); }
    int tierOf(ItemStack item) { Integer t = item.getItemMeta().getPersistentDataContainer().get(tier, PersistentDataType.INTEGER); return t == null ? 1 : t; }

    /** Only beacon settings travel with the device. */
    ItemStack fromPlaced(StorageData.Placed p) {
        String id = switch (p.kind) { case ENDER_CHEST -> ENDER; case SPEED_HOPPER -> HOPPER; case AUTO_CRAFTER -> CRAFTER; case BEACON -> BEACON; };
        ItemStack item = create(id, p.tier); ItemMeta m = item.getItemMeta(); var pdc = m.getPersistentDataContainer();
        if (p.kind == StorageData.Kind.BEACON) {
            if (p.primary != null) pdc.set(primary, PersistentDataType.STRING, p.primary);
            if (p.secondary != null) pdc.set(secondary, PersistentDataType.STRING, p.secondary);
        }
        item.setItemMeta(m); return item;
    }

    /** Settings stored on the item being placed. */
    StorageData.Placed toPlaced(ItemStack item, UUID placer) {
        String id = typeOf(item); var pdc = item.getItemMeta().getPersistentDataContainer(); var p = new StorageData.Placed();
        switch (id == null ? "" : id) {
            case ENDER -> {
                // Older drops also carry a frequency and owner. Treat them like a fresh chest.
                p.kind = StorageData.Kind.ENDER_CHEST;
                p.colors = new int[3];
                p.awaitingCode = true;
                p.owner = placer;
            }
            case HOPPER, SPLITTER -> { p.splitter = SPLITTER.equals(id); p.kind = StorageData.Kind.SPEED_HOPPER; p.tier = tierOf(item); String f = pdc.get(filter, PersistentDataType.STRING);
                if (f != null && !f.isEmpty()) for (String s : f.split(",")) { HopperFilter.restore(p.filter, s, p.tier); }
                Byte w = pdc.get(whitelist, PersistentDataType.BYTE); p.whitelist = w != null && w == 1; }
            case BEACON -> { p.kind = StorageData.Kind.BEACON; p.primary = pdc.get(primary, PersistentDataType.STRING); p.secondary = pdc.get(secondary, PersistentDataType.STRING); }
            default -> p.kind = StorageData.Kind.AUTO_CRAFTER;
        }
        return p;
    }

    static NamespacedKey brushModel(boolean charged) {
        return new NamespacedKey("dunerealms",charged?"frequency_brush_charged":"frequency_brush");
    }

    boolean refreshSplitter(ItemStack stack) {
        if (stack == null || stack.getType() != Material.HOPPER || !stack.hasItemMeta()) return false;
        var meta = stack.getItemMeta();
        if (!SPLITTER.equals(meta.getPersistentDataContainer().get(type, PersistentDataType.STRING))) return false;
        var model = new NamespacedKey("dunerealms", "splitter_mk3");
        if (model.equals(meta.getItemModel())) return false;
        meta.setItemModel(model);
        if (name("Ixian Splitter MK 3", NamedTextColor.LIGHT_PURPLE).equals(meta.displayName()))
            meta.displayName(name("Ixian Splitter MK 3", NamedTextColor.GREEN));
        return stack.setItemMeta(meta);
    }

    boolean refreshBrush(ItemStack stack) {
        if(stack==null || stack.getType()!=Material.BRUSH || !stack.hasItemMeta()
                || !PAINTBRUSH.equals(stack.getItemMeta().getPersistentDataContainer().get(type,PersistentDataType.STRING))) return false;
        var model=brushModel(brushCode(stack)!=null || brushFilter(stack)!=null);
        if(model.equals(stack.getItemMeta().getItemModel()))return false;
        stack.editMeta(meta->meta.setItemModel(model));
        return true;
    }

    private static final NamespacedKey BRUSH_FILTER = new NamespacedKey("dunechest", "brush_filter");

    HopperFilter.Snapshot brushFilter(ItemStack brush) {
        return HopperFilter.Snapshot.decode(brush.getItemMeta().getPersistentDataContainer()
            .get(BRUSH_FILTER, PersistentDataType.STRING));
    }

    void setBrush(ItemStack brush, int[] code, String label) {
        setBrush(brush, code, label, null);
    }

    void setBrush(ItemStack brush, int[] code, String label, HopperFilter.Snapshot snapshot) {
        brush.editMeta(meta -> {
            boolean charged = code != null || snapshot != null;
            var tags = meta.getPersistentDataContainer();
            if (snapshot == null) tags.remove(BRUSH_FILTER);
            else tags.set(BRUSH_FILTER, PersistentDataType.STRING, snapshot.encode());
            meta.setItemModel(brushModel(charged));
            if (code != null) meta.getPersistentDataContainer().set(colors, PersistentDataType.INTEGER_ARRAY, code.clone());
            else meta.getPersistentDataContainer().remove(colors);
            meta.displayName(name(charged ? "Charged Brush — " + label : "Clear Brush",
                charged ? NamedTextColor.AQUA : NamedTextColor.WHITE));
            meta.setEnchantmentGlintOverride(charged);
        });
    }

    int[] brushCode(ItemStack brush) {
        var code = brush.getItemMeta().getPersistentDataContainer().get(colors, PersistentDataType.INTEGER_ARRAY);
        return code != null && code.length == 3 && Arrays.stream(code).allMatch(c -> c >= 0 && c < 16) ? code : null;
    }

    void registerRecipes() {
        var paint = new NamespacedKey("dunechest", PAINTBRUSH);
        Bukkit.removeRecipe(paint);
        var brush = new ShapelessRecipe(paint, create(PAINTBRUSH, 1));
        brush.addIngredient(Material.BRUSH).addIngredient(Material.ENDER_PEARL).addIngredient(Material.REDSTONE);
        Bukkit.addRecipe(brush);
        ItemStack ender = create(ENDER, 1), mk1 = create(HOPPER, 1), mk2 = create(HOPPER, 2), mk3 = create(HOPPER, 3), crafter = create(CRAFTER, 1);
        shaped("ender_chest", ender, new String[]{"OEO", "OBO", "OOO"}, 'O', Material.OBSIDIAN, 'E', Material.ENDER_EYE, 'B', Material.BARREL);
        shaped("speed_hopper_1", mk1, new String[]{"GRG", "RHR", "GRG"}, 'G', Material.GOLD_INGOT, 'R', Material.REDSTONE, 'H', Material.HOPPER);
        shaped("speed_hopper_2", mk2, new String[]{"DRD", "RIR", "DRD"}, 'D', Material.DIAMOND, 'R', Material.REDSTONE_BLOCK, 'I', hopperChoice(mk1, 1));
        shaped("speed_hopper_3", mk3, new String[]{"NRN", "RIR", "NRN"}, 'N', Material.NETHERITE_INGOT, 'R', Material.REDSTONE_BLOCK, 'I', hopperChoice(mk2, 2));
        shaped("splitter_mk3", create(SPLITTER, 3), new String[]{"CHC"}, 'C', Material.COMPARATOR, 'H', hopperChoice(mk3, 3));
        var bk = new NamespacedKey("dunechest", "dune_beacon"); Bukkit.removeRecipe(bk);
        var br = new org.bukkit.inventory.ShapelessRecipe(bk, create(BEACON, 1)); br.addIngredient(Material.BEACON); br.addIngredient(Material.ENDER_EYE); Bukkit.addRecipe(br);
        shaped("wrench", create(WRENCH, 1), new String[]{"I I", " I ", " S "}, 'I', Material.IRON_INGOT, 'S', Material.STICK);
        shaped("auto_crafter", crafter, new String[]{"IRI", "RTR", "IDI"}, 'I', Material.IRON_INGOT, 'R', Material.REDSTONE, 'T', Material.CRAFTING_TABLE, 'D', Material.DROPPER);
    }

    private void shaped(String key, ItemStack result, String[] shape, Object... ingredients) {
        var nk = new NamespacedKey("dunechest", key); Bukkit.removeRecipe(nk);
        var r = new ShapedRecipe(nk, result); r.shape(shape);
        for (int i = 0; i < ingredients.length; i += 2) {
            char c = (Character) ingredients[i];
            if (ingredients[i + 1] instanceof Material mat) r.setIngredient(c, mat); else r.setIngredient(c, (RecipeChoice) ingredients[i + 1]);
        }
        Bukkit.addRecipe(r);
    }
}
