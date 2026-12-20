package com.dunerealms.jarvis;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Tin ore is the pack's reskin of gilded blackstone, which these worlds only generate as deepslate tin ore.
 * Mining it with a suitable tool yields Raw Tin (fortune applies like other ores); silk touch keeps the block.
 */
final class TinOre implements Listener {
    static final Material CARRIER = Material.GILDED_BLACKSTONE;
    private final RegionalCooking cooking;

    TinOre(Plugin plugin, RegionalCooking cooking) {
        this.cooking = cooking;
        org.bukkit.Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    /** Raw tin dropped for a given fortune level and draw in [0,1): 1, or up to 1+fortune like iron. */
    static int amount(int fortune, double draw) {
        if (fortune <= 0) return 1;
        double bonus = Math.max(0, (int) Math.floor(draw * (fortune + 2)) - 1);
        return 1 + (int) bonus;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void mined(BlockBreakEvent event) {
        var block = event.getBlock();
        if (block.getType() != CARRIER) return;
        var tool = event.getPlayer().getInventory().getItemInMainHand();
        if (tool.containsEnchantment(Enchantment.SILK_TOUCH)) return;
        event.setDropItems(false);
        if (!block.isPreferredTool(tool) || event.getPlayer().getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        ItemStack raw = cooking.item("raw_tin", block.getWorld().getName());
        raw.setAmount(amount(tool.getEnchantmentLevel(Enchantment.FORTUNE), ThreadLocalRandom.current().nextDouble()));
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), raw);
    }
}
