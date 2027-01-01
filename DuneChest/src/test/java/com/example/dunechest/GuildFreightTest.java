package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class GuildFreightTest {
    @org.junit.jupiter.api.Test void boxRequiresBothStaffChecks() {
        var p = org.mockito.Mockito.mock(org.bukkit.entity.Player.class);
        var plugin = org.mockito.Mockito.mock(DuneChest.class,org.mockito.Mockito.CALLS_REAL_METHODS);
        org.junit.jupiter.api.Assertions.assertFalse(plugin.canBox(p));
        org.mockito.Mockito.when(p.hasPermission("dune.admin")).thenReturn(true);
        org.junit.jupiter.api.Assertions.assertFalse(plugin.canBox(p));
        org.mockito.Mockito.when(p.hasPermission("group.dr_access_staff")).thenReturn(true);
        org.junit.jupiter.api.Assertions.assertTrue(plugin.canBox(p));
    }
    private final Map<ItemStack,String> signatures = new IdentityHashMap<>();

    private ItemStack stack(String signature, int amount, int limit) {
        ItemStack item = mock(ItemStack.class);
        signatures.put(item, signature);
        when(item.getAmount()).thenReturn(amount);
        when(item.getMaxStackSize()).thenReturn(limit);
        when(item.isSimilar(any(ItemStack.class))).thenAnswer(call ->
            signature.equals(signatures.get(call.getArgument(0))));
        when(item.asQuantity(anyInt())).thenAnswer(call -> stack(signature, call.getArgument(0), limit));
        return item;
    }

    @Test void tinAcceptsOnlyDecoratedCopiesOfTheRecipeBlock() {
        var actual = mock(ItemStack.class);
        var expected = mock(ItemStack.class);
        var copy = mock(ItemStack.class);
        var meta = mock(org.bukkit.inventory.meta.ItemMeta.class);
        var tags = mock(org.bukkit.persistence.PersistentDataContainer.class);
        var origin = new org.bukkit.NamespacedKey("dunerealms","origin_world");
        var quality = new org.bukkit.NamespacedKey("dunerealms","quality");
        when(actual.hasItemMeta()).thenReturn(true);
        when(actual.getItemMeta()).thenReturn(meta);
        when(actual.clone()).thenReturn(copy);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        when(tags.getKeys()).thenReturn(java.util.Set.of(origin,quality));
        when(copy.setItemMeta(meta)).thenReturn(true);
        when(expected.isSimilar(copy)).thenReturn(true);
        assertTrue(GuildFreight.matchesTin(expected,actual));
        verify(tags).remove(origin);
        verify(tags).remove(quality);
        verify(actual,never()).setItemMeta(any());
        when(expected.isSimilar(copy)).thenReturn(false);
        assertFalse(GuildFreight.matchesTin(expected,actual));
        when(expected.isSimilar(copy)).thenReturn(true);
        when(tags.getKeys()).thenReturn(java.util.Set.of(origin,new org.bukkit.NamespacedKey("dunerealms","preview_only")));
        assertFalse(GuildFreight.matchesTin(expected,actual));
        assertEquals(16,GuildFreight.capacity("item:tin_block"));
        assertEquals(16,GuildFreight.capacity("item:raw_tin_block"));
    }

    @Test void onlyStaffRanksCanRunInventoryCommands() {
        for (String rank : java.util.List.of("user","vip","staff","corestaff","owners")) {
            var player = mock(org.bukkit.entity.Player.class);
            when(player.hasPermission("group.dr_access_" + rank)).thenReturn(true);
            assertEquals(!rank.equals("vip") && !rank.equals("user"), GuildFreight.staff(player));
        }
    }

    @Test void bulkAcrossSlotsKeepsOriginsAndUnrelatedItemsSeparate() {
        var fruit = stack("berry/Caladan", 30, 64);
        var other = stack("berry/Kaitain", 14, 64);
        var tool = stack("tool", 1, 1);
        var slots = new ItemStack[]{fruit, other, tool, stack("berry/Caladan", 5, 64),
            stack("apple", 64, 64), stack("box/berry/Caladan", 4, 64)};
        var result = GuildFreight.consolidate(slots, item -> stack("box/" + signatures.get(item), 1, 64));
        assertEquals(6, result.boxes());
        assertEquals(3, result.slots()[0].getAmount());
        assertSame(other, result.slots()[1]);
        assertSame(tool, result.slots()[2]);
        assertEquals(4, result.slots()[4].getAmount());
        assertEquals(6, result.slots()[5].getAmount());
        assertEquals(30, fruit.getAmount());
    }

    @Test void fullInventoryAndBuckets() {
        var apples = stack("apple", 17, 64);
        var blocked = GuildFreight.consolidate(new ItemStack[]{apples}, s -> stack("box",1,64));
        assertEquals(1, blocked.skipped());
        assertSame(apples, blocked.slots()[0]);
        var slots = new ItemStack[18];
        slots[0] = apples;
        for (int i=1;i<18;i++) slots[i]=stack("water",1,1);
        var result = GuildFreight.consolidate(slots, s -> stack("box/" + signatures.get(s),1,64));
        assertEquals(2, result.boxes());
        assertEquals(0, result.skipped());
        assertEquals(4, Arrays.stream(result.slots()).filter(java.util.Objects::nonNull).count());
    }

    @Test void combineOnlyExactOriginAndGradeAndDoNotChangeInput() {
        var a = stack("berry/Caladan/I", 7, 64);
        var b = stack("berry/Kaitain/I", 12, 64);
        var c = stack("berry/Caladan/II", 20, 64);
        var d = stack("berry/Caladan/I", 10, 64);
        var box = stack("box", 1, 64);
        assertNull(GuildFreight.plan(new ItemStack[]{a,b,c}, 0, 16, box));
        ItemStack[] next = GuildFreight.plan(new ItemStack[]{a,b,c,d}, 0, 16, box);
        assertNotNull(next);
        assertTrue(box.isSimilar(next[0]));
        assertSame(b,next[1]);
        assertSame(c,next[2]);
        assertEquals(1,next[3].getAmount());
        assertEquals(10,d.getAmount());
    }

    @Test void splitBucketsOnlyWithEnoughSpace() {
        ItemStack[] slots = new ItemStack[16];
        var water = stack("water", 16, 1);
        slots[4] = stack("water box", 2, 64);
        assertNull(GuildFreight.plan(slots,4,1,water));
        assertEquals(2,slots[4].getAmount());
        slots[4] = stack("water box", 1, 64);
        ItemStack[] next = GuildFreight.plan(slots,4,1,water);
        assertNotNull(next);
        assertTrue(Arrays.stream(next).allMatch(s -> water.isSimilar(s) && s.getAmount() == 1));
    }

    @Test void noRoomLeavesFullInventoryAloneUnlessExistingBoxCanStack() {
        var full = stack("melon",64,64);
        var box = stack("melon box",1,64);
        assertNull(GuildFreight.plan(new ItemStack[]{full},0,16,box));
        ItemStack[] next = GuildFreight.plan(new ItemStack[]{box,full},1,16,box);
        assertNotNull(next);
        assertEquals(48,next[1].getAmount());
        assertEquals(2,next[0].getAmount());
        assertEquals(64,full.getAmount());
        assertEquals(1,box.getAmount());
    }

    @Test void rawCatalogueIncludesVinesAndEndiveButNotMeals() throws IOException {
        try(var stream = getClass().getResourceAsStream("/guild-freight.tsv")) {
            var entries = GuildFreight.catalog(new BufferedReader(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)));
            assertEquals(342, entries.size());
            assertEquals(252, entries.keySet().stream().filter(key -> GuildFreight.capacity(key)==64).count());
            for (String material : java.util.List.of("gravel", "clay_ball", "bricks", "sand", "red_sand", "smooth_red_sandstone", "blue_wool",
                    "white_concrete", "lime_concrete_powder", "terracotta", "orange_glazed_terracotta",
                    "glass", "tinted_glass", "glass_pane", "cyan_stained_glass", "red_stained_glass_pane")) {
                String key = "minecraft:" + material;
                assertTrue(entries.containsKey(key), key);
                assertEquals(64, GuildFreight.capacity(key), key);
            }
            assertFalse(entries.containsKey("minecraft:iron_ingot"));
            assertFalse(entries.containsKey("minecraft:diamond"));
            for (String id : java.util.List.of("regional:red_grapes","regional:white_grapes","regional:witloof","regional:strawberries","item:spice","item:light_spice","minecraft:water_bucket","minecraft:lava_bucket"))
                assertTrue(entries.containsKey(id),id);
            for (String id : java.util.List.of("regional:witloof_soup","minecraft:bread","minecraft:cooked_beef","regional:flour"))
                assertFalse(entries.containsKey(id),id);
        }
    }

    @Test void identifiersAreNamespacedAndCannotShadowOneAnother() throws IOException {
        String row = "regional:hazelnuts\tHazelnuts\twood\n";
        var entries = GuildFreight.catalog(new BufferedReader(new StringReader(row + "item:spice\tSpice\twood\n")));
        assertEquals("Hazelnuts", entries.get("regional:hazelnuts"));
        assertThrows(IOException.class, () -> GuildFreight.catalog(new BufferedReader(new StringReader(row + row))));
    }
}
