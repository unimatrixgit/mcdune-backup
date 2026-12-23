package com.dunerealms.jarvis;

import org.bukkit.*;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.BannerMeta;
import net.kyori.adventure.text.Component;
import static org.bukkit.Material.*;

final class GuildRecipes {
    static void register(RegionalCooking cooking) {
        for (var house : Ornithopters.House.values()) {
            var badge = switch (house) {
                case ATREIDES -> LAPIS_BLOCK;
                case HARKONNEN -> REDSTONE_BLOCK;
                case CORRINO -> GOLD_BLOCK;
                case ORDOS -> EMERALD_BLOCK;
            };
            var recipe = new ShapedRecipe(key("ornithopter_" + house.id),
                Ornithopters.item(house, 0, house.hull));
            recipe.shape("TGT", "CBC", "TPT");
            recipe.setIngredient('T', RenewablePower.tinChoice(cooking));
            recipe.setIngredient('G', GLASS);
            recipe.setIngredient('C', COPPER_INGOT);
            recipe.setIngredient('B', badge);
            recipe.setIngredient('P', new RecipeChoice.ExactChoice(PowerCells.item(0)));
            add(recipe);
        }
        festive("Eggnog", HONEY_BOTTLE, MILK_BUCKET, EGG, SUGAR, GLASS_BOTTLE);
        festive("Spiced Cocoa", HONEY_BOTTLE, MILK_BUCKET, COCOA_BEANS, SUGAR, GLASS_BOTTLE, HONEYCOMB);
        festive("Christmas Berry Cookie", COOKIE, WHEAT, SWEET_BERRIES, SUGAR, WHEAT);
        festive("Chocolate Yule Log", PUMPKIN_PIE, WHEAT, EGG, SUGAR, COCOA_BEANS, MILK_BUCKET);
        festive("Holly Wreath Banner", WHITE_BANNER, WHITE_BANNER, SPRUCE_LEAVES, SWEET_BERRIES, GREEN_DYE);
        festive("Christmas Star Banner", RED_BANNER, RED_BANNER, GLOWSTONE_DUST, YELLOW_DYE, WHITE_DYE);
    }

    private static NamespacedKey key(String id) { return new NamespacedKey("dunerealms", id); }

    private static void festive(String name, Material base, Material... inputs) {
        String id = name.toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
        var result = new ItemStack(base);
        result.editMeta(meta -> {
            meta.displayName(Component.text(name));
            if (meta instanceof BannerMeta banner) {
                if (base == WHITE_BANNER) {
                    banner.addPattern(new Pattern(DyeColor.GREEN, PatternType.CIRCLE));
                    banner.addPattern(new Pattern(DyeColor.WHITE, PatternType.RHOMBUS));
                    banner.addPattern(new Pattern(DyeColor.RED, PatternType.FLOWER));
                } else {
                    banner.addPattern(new Pattern(DyeColor.YELLOW, PatternType.CROSS));
                    banner.addPattern(new Pattern(DyeColor.WHITE, PatternType.STRAIGHT_CROSS));
                    banner.addPattern(new Pattern(DyeColor.YELLOW, PatternType.RHOMBUS));
                }
            }
        });
        var recipe = new ShapelessRecipe(key(id), result);
        for (var input : inputs) recipe.addIngredient(input);
        add(recipe);
    }

    private static void add(CraftingRecipe recipe) {
        Bukkit.removeRecipe(recipe.getKey());
        Bukkit.addRecipe(recipe);
    }
}
