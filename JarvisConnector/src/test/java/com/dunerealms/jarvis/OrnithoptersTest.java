package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class OrnithoptersTest {
    @Test void decrementsTheActualTntStackWithoutMatchingPlainMetadata() {
        var inv = org.mockito.Mockito.mock(org.bukkit.inventory.PlayerInventory.class);
        var tagged = org.mockito.Mockito.mock(org.bukkit.inventory.ItemStack.class);
        var remainder = org.mockito.Mockito.mock(org.bukkit.inventory.ItemStack.class);
        org.mockito.Mockito.when(inv.first(org.bukkit.Material.TNT)).thenReturn(3);
        org.mockito.Mockito.when(inv.getItem(3)).thenReturn(tagged);
        org.mockito.Mockito.when(tagged.getType()).thenReturn(org.bukkit.Material.TNT);
        org.mockito.Mockito.when(tagged.getAmount()).thenReturn(32);
        org.mockito.Mockito.when(tagged.asQuantity(31)).thenReturn(remainder);
        assertTrue(Ornithopters.takeTnt(inv, false));
        org.mockito.Mockito.verify(inv).setItem(3, remainder);
    }
    @Test void fixedDisplayKeepsForwardAxisDuringWingRoll() {
        for (float roll : new float[]{0f, -0.05f, 0.05f}) {
            var transform = Ornithopters.transformation(roll);
            var nose = new org.joml.Vector3f(0, 0, 1)
                .rotate(transform.getRightRotation()).rotate(transform.getLeftRotation());
            assertEquals(1f, nose.z, 0.00001f);
            assertEquals(0f, nose.x, 0.00001f);
            assertEquals(0f, nose.y, 0.00001f);
        }
    }

    @Test void fuelIsSpicePasteOnArrakisAndAlchemicalCoalElsewhere() {
        assertEquals("spice_paste", Ornithopters.fuelId("arrakis"));
        for (String world : new String[]{"caladan", "giedi_prime", "kaitain", "sigma_draconis_iv", "salusa_secundus"})
            assertEquals("alchemical_coal", Ornithopters.fuelId(world));
    }

    @Test void everyHouseHasAJarvisItemTemplateThatMatchesItsGrade() throws Exception {
        try (var in = getClass().getResourceAsStream("/item-templates.json")) {
            var templates = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("templates");
            for (var house : Ornithopters.House.values()) {
                var row = templates.getAsJsonObject(house.template());
                assertNotNull(row, house.template());
                assertEquals(house.quality, row.get("quality").getAsString());
                assertEquals(house.mark, row.get("equipmentMark").getAsInt());
                assertEquals("flight-equipment", row.get("itemClass").getAsString());
                assertDoesNotThrow(() -> new ItemMetadataPolicy.Grade(house.quality, String.valueOf(house.mark), "flight-equipment"));
            }
        }
    }

    @Test void houseDesignsFollowTheirLore() {
        assertEquals(Ornithopters.Weapon.BULLETS, Ornithopters.House.HARKONNEN.weapon);
        assertEquals(Ornithopters.Weapon.LASER, Ornithopters.House.ATREIDES.weapon);
        assertEquals(Ornithopters.Weapon.LASER, Ornithopters.House.CORRINO.weapon);
        assertTrue(Ornithopters.House.ORDOS.seats > Ornithopters.House.ATREIDES.seats);
        assertTrue(Ornithopters.House.CORRINO.damage > Ornithopters.House.ATREIDES.damage);
    }

    @Test void steeringCapsSpeedHoversWithoutInputAndSinksWithoutFuel() {
        Vector v = new Vector();
        for (int i = 0; i < 200; i++) v = Ornithopters.steer(v, 0, true, false, false, false, false, false, 14, true);
        assertTrue(Math.hypot(v.getX(), v.getZ()) <= 14 / 20.0 + 1e-9);
        assertEquals(0, v.getY(), 1e-9);
        var up = Ornithopters.steer(new Vector(), 0, false, false, false, false, true, false, 14, true);
        assertTrue(up.getY() > 0);
        var dead = Ornithopters.steer(new Vector(), 0, true, false, false, false, true, false, 14, false);
        assertTrue(dead.getY() < 0);
        assertEquals(0, Math.hypot(dead.getX(), dead.getZ()), 1e-9);
    }

    @Test void forwardFollowsTheYaw() {
        var south = Ornithopters.steer(new Vector(), 0, true, false, false, false, false, false, 14, true);
        assertTrue(south.getZ() > 0 && Math.abs(south.getX()) < 1e-9);
        var west = Ornithopters.steer(new Vector(), 90, true, false, false, false, false, false, 14, true);
        assertTrue(west.getX() < 0);
    }

    @Test void tinOreDropsAreOneUnlessFortunePlusBonus() {
        assertEquals(1, TinOre.amount(0, .99));
        assertEquals(1, TinOre.amount(3, 0));
        assertTrue(TinOre.amount(3, .99) >= 2 && TinOre.amount(3, .99) <= 4);
    }
}
