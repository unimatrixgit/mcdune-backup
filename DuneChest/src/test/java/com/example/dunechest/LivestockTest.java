package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.NamespacedKey;
import java.util.Set;

class LivestockTest {
    @Test void onlySneakingWithOrdinaryBottlesCapturesXp() {
        var held = mock(ItemStack.class);
        when(held.getType()).thenReturn(Material.GLASS_BOTTLE);
        assertFalse(Livestock.canBottleXp(false, held));
        assertTrue(Livestock.canBottleXp(true, held));
        var meta = mock(ItemMeta.class);
        var tags = mock(PersistentDataContainer.class);
        when(held.hasItemMeta()).thenReturn(true);
        when(held.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        var keys = new java.util.HashSet<NamespacedKey>();
        for (String key : Set.of("metadata_policy","equipment_mark","item_class","metadata_lore_header","quality","origin_world"))
            keys.add(new NamespacedKey("dunerealms", key));
        when(tags.getKeys()).thenReturn(keys);
        assertTrue(Livestock.canBottleXp(true, held));
        assertFalse(Livestock.canBottleXp(false, held));
        keys.add(new NamespacedKey("dunerealms","custom_product"));
        assertFalse(Livestock.canBottleXp(true, held));
        when(held.getType()).thenReturn(Material.BUCKET);
        when(held.hasItemMeta()).thenReturn(false);
        assertFalse(Livestock.canBottleXp(true, held));
    }

    @Test void onlyWholeBottlesAreCollected() {
        for (int xp=0; xp<=28; xp++) {
            int bottles = Livestock.bottleCount(xp);
            assertEquals(xp % 7, xp - bottles * 7);
        }
        assertEquals(64, Livestock.bottleCount(Integer.MAX_VALUE));
    }
    @Test void gravelAcceptsCaladanResourceAndVanillaFlintButRejectsCustomProducts() {
        var plain = mock(ItemStack.class);
        var tagged = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        var tags = mock(PersistentDataContainer.class);
        when(plain.getType()).thenReturn(Material.FLINT);
        when(tagged.getType()).thenReturn(Material.FLINT);
        when(tagged.hasItemMeta()).thenReturn(true);
        when(tagged.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        var keys = new java.util.HashSet<NamespacedKey>();
        for (String key : Set.of("origin_world","metadata_policy","equipment_mark","item_class","metadata_lore_header","quality"))
            keys.add(new NamespacedKey("dunerealms",key));
        when(tags.getKeys()).thenReturn(keys);
        assertTrue(Livestock.gravelInputs(new ItemStack[]{plain,plain,plain,plain}));
        assertTrue(Livestock.gravelInputs(new ItemStack[]{tagged,tagged,null,tagged,tagged,null,null,null,null}));
        assertFalse(Livestock.gravelInputs(new ItemStack[]{plain,plain,tagged,null}));
        keys.add(new NamespacedKey("executableitems","ei-id"));
        assertFalse(Livestock.gravelInputs(new ItemStack[]{plain,plain,plain,tagged}));
    }

    @Test void goatDropsSurviveButcherCaptureWithoutDuplicates() {
        var drops = new java.util.ArrayList<ItemStack>();
        java.util.function.BiFunction<Material,Integer,ItemStack> factory = (type, count) -> {
            var item = mock(ItemStack.class);
            when(item.getType()).thenReturn(type);
            when(item.getAmount()).thenReturn(count);
            return item;
        };
        drops.add(factory.apply(Material.WHITE_WOOL, 1));
        drops.add(factory.apply(Material.MUTTON, 2));
        Livestock.addGoatLoot(drops, factory);
        Livestock.addGoatLoot(drops, factory);
        assertEquals(2, drops.size());
        assertEquals(Material.WHITE_WOOL, drops.getFirst().getType());
        assertEquals(2, drops.getFirst().getAmount());
        assertEquals(Material.MUTTON, drops.getLast().getType());
        assertEquals(1, drops.getLast().getAmount());
    }
    @Test void milkAcceptsPlainAndGradedGlassButRejectsCustomBottles() {
        var stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(Material.GLASS_BOTTLE);
        assertTrue(Livestock.milkInput(stack, Material.GLASS_BOTTLE));
        var meta = mock(ItemMeta.class);
        var data = mock(PersistentDataContainer.class);
        when(stack.hasItemMeta()).thenReturn(true);
        when(stack.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        var policy = new NamespacedKey("dunerealms","metadata_policy");
        when(data.getKeys()).thenReturn(Set.of(policy, new NamespacedKey("dunerealms","quality"),
            new NamespacedKey("dunerealms","equipment_mark"), new NamespacedKey("dunerealms","item_class"),
            new NamespacedKey("dunerealms","metadata_lore_header")));
        assertTrue(Livestock.milkInput(stack, Material.GLASS_BOTTLE));
        when(meta.hasItemModel()).thenReturn(true);
        assertFalse(Livestock.milkInput(stack, Material.GLASS_BOTTLE));
        when(meta.hasItemModel()).thenReturn(false);
        when(data.getKeys()).thenReturn(Set.of(policy,new NamespacedKey("executableitems","ei-id")));
        assertFalse(Livestock.milkInput(stack, Material.GLASS_BOTTLE));
        when(stack.getType()).thenReturn(Material.HONEY_BOTTLE);
        assertFalse(Livestock.milkInput(stack, Material.GLASS_BOTTLE));
    }
    @Test void bucketPriorityAndOutputCapacity() {
        assertEquals(Material.BUCKET, Livestock.milkContainer(1, 16));
        assertEquals(Material.GLASS_BOTTLE, Livestock.milkContainer(0, 16));
        assertNull(Livestock.milkContainer(0, 0));
        assertEquals(4, Livestock.milkBatch(10, 10, 0, 5));
        assertEquals(1, Livestock.milkBatch(10, 1, 8, 5));
        assertEquals(2, Livestock.milkBatch(10, 8, 8, 3));
        assertEquals(0, Livestock.milkBatch(10, 8, 8, 1));
        assertEquals(4, Livestock.milkBatch(10, 0, 8, 2));
        assertEquals(1, Livestock.milkBatch(1, 8, 0, 9));
        var bucket = mock(ItemStack.class);
        when(bucket.getType()).thenReturn(Material.BUCKET);
        assertTrue(Livestock.milkInput(bucket, Material.BUCKET));
        assertFalse(Livestock.milkInput(bucket, Material.GLASS_BOTTLE));
        when(bucket.getType()).thenReturn(Material.MILK_BUCKET);
        assertFalse(Livestock.milkInput(bucket, Material.BUCKET));
    }
    @Test void onlyBreedersTakeFeedChests() {
        assertTrue(Livestock.feedOnly(Livestock.Kind.BREEDER));
        assertTrue(Livestock.feedOnly(Livestock.Kind.TROUT));
        assertFalse(Livestock.feedOnly(Livestock.Kind.BUTCHER));
        assertFalse(Livestock.feedOnly(Livestock.Kind.MILK));
        assertFalse(Livestock.feedOnly(null));
    }
    @Test void breederStopsAtFiftyFourCountingPairsAlreadyInLove() {
        assertTrue(Livestock.breedAllowed(0, 0));
        assertTrue(Livestock.breedAllowed(53, 0));
        assertFalse(Livestock.breedAllowed(54, 0));
        assertFalse(Livestock.breedAllowed(55, 0));
        assertFalse(Livestock.breedAllowed(52, 4), "two pairs in love will add two babies");
        assertTrue(Livestock.breedAllowed(51, 4));
    }

    @Test void butcherKeepsTwentyTotalAndSixteenAdultsPerSpecies() {
        assertFalse(Livestock.butcherAllowed(54, 0));
        assertFalse(Livestock.butcherAllowed(54, 16));
        assertFalse(Livestock.butcherAllowed(20, 20));
        assertTrue(Livestock.butcherAllowed(21, 17));
        assertTrue(Livestock.butcherAllowed(54, 17));
        for (int total = 0; total <= 54; total++) {
            for (int adults = 0; adults <= total; adults++) {
                assertEquals(total - 1 >= 20 && adults - 1 >= 16,
                    Livestock.butcherAllowed(total, adults));
            }
        }
    }

    @Test void sandtroutBreederIsRestrictedToWormPlanets() {
        assertTrue(Livestock.wormPlanet("arrakis"));
        assertFalse(Livestock.wormPlanet("salusa_secundus"));
        assertFalse(Livestock.wormPlanet("caladan"));
        assertFalse(Livestock.wormPlanet("world"));
    }

    @Test void vanillaFoodIsAskedOfTheAnimalAndPlainOnly() {
        assertTrue(Livestock.acceptsFood("cow", Material.WHEAT, null, () -> true));
        assertFalse(Livestock.acceptsFood("cow", Material.CARROT, null, () -> false));
        assertFalse(Livestock.acceptsFood("cow", Material.WHEAT, "enchanted_wheat", () -> true), "custom items are not plain food");
    }

    @Test void customAnimalsTakeOnlyTheirOwnFood() {
        assertTrue(Livestock.acceptsFood("desert_lion", Material.RABBIT, "jerboa_raw_meat", () -> false));
        assertFalse(Livestock.acceptsFood("desert_lion", Material.RABBIT, null, () -> true));
        assertFalse(Livestock.acceptsFood("desert_lion", Material.COD, null, () -> true));
        assertFalse(Livestock.acceptsFood("jerboa", Material.CARROT, null, () -> true), "jerboa need refined spice, not carrots");
        assertTrue(Livestock.acceptsFood("jerboa", Material.SLIME_BALL, "refined_spice", () -> false));
        assertTrue(Livestock.acceptsFood("ordos_deer", Material.SWEET_BERRIES, null, () -> false));
        assertFalse(Livestock.acceptsFood("ordos_deer", Material.GOLDEN_CARROT, null, () -> true));
        assertTrue(Livestock.acceptsFood("tiny_worm", Material.MUSHROOM_STEW, "jerboa_stew", () -> false));
        assertFalse(Livestock.acceptsFood("tiny_worm", Material.BONE, null, () -> true));
    }

    @Test void everyMachineHasItsOwnModelAndIdentity() {
        var ids = new java.util.HashSet<String>();
        for (var kind : Livestock.Kind.values()) {
            assertTrue(ids.add(kind.id));
            assertEquals("tekkit/" + kind.id, kind.model().getKey());
            assertSame(kind, Livestock.Kind.of(kind.id));
        }
        assertEquals(4, ids.size());
        assertTrue(Livestock.Kind.TROUT.power > Livestock.Kind.BREEDER.power, "the trout breeder is the expensive one to run");
    }
}
