package com.example.dunechest;

import java.util.function.Function;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

final class FreighterStacks {
    static ItemStack normalize(ItemStack item, boolean minor, String world) {
        if (!GuildOrigin.LABELS.containsKey(world)) return null;
        if (!minor && GuildFreight.isBox(item)) {
            var content = GuildFreight.unpack(item);
            if (content == null) return null;
            var clean = material(content, false, world);
            if (clean == null) return null;
            var result = GuildFreight.pack(clean);
            if (result == null) return null;
            result.setAmount(item.getAmount());
            return GuildOrigin.stamp(result, world);
        }
        return material(item, minor, world);
    }

    private static ItemStack material(ItemStack item, boolean minor, String world) {
        String key = GuildFreight.identity(item);
        // Salusa provenance is part of light spice validation.
        if (key == null || key.endsWith(":light_spice")) return null;
        boolean input = minor && IngotPress.input(item) != null;
        if (minor ? !input && !IngotPress.output(item) : GuildFreight.freightKey(item) == null) return null;
        var clean = item.clone();
        if (key.startsWith("minecraft:")) clean = new ItemStack(item.getType(), item.getAmount());
        else clean.editMeta(meta -> {
            meta.getEnchants().keySet().forEach(meta::removeEnchant);
            if (meta instanceof Damageable damage) damage.setDamage(0);
            if (meta.hasDisplayName() && !key.startsWith("item:")) meta.displayName(null);
        });
        var result = GuildOrigin.stamp(clean, world);
        if (result == null || !key.equals(GuildFreight.identity(result)) ||
            result.getAmount() > result.getMaxStackSize() || (input && IngotPress.input(result) == null)) return null;
        return result;
    }

    static boolean merge(ItemStack[] slots, Function<ItemStack, ItemStack> normalize) {
        boolean changed = false;
        boolean[] valid = new boolean[slots.length];
        for (int i = 0; i < slots.length; i++) {
            var original = slots[i];
            if (original == null || original.isEmpty()) continue;
            var next = normalize.apply(original);
            if (next == null) continue;
            valid[i] = true;
            changed |= !next.isSimilar(original);
            for (int j = 0; j < i; j++) {
                if (!valid[j] || slots[j] == null || !slots[j].isSimilar(next)) continue;
                int move = Math.min(next.getAmount(), slots[j].getMaxStackSize() - slots[j].getAmount());
                if (move <= 0) continue;
                changed = true;
                slots[j] = slots[j].asQuantity(slots[j].getAmount() + move);
                if (move == next.getAmount()) { next = null; break; }
                next = next.asQuantity(next.getAmount() - move);
            }
            slots[i] = next;
        }
        return changed;
    }
}
