package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpiceConsumptionTest {
    @Test void sixthDoseIsTimedAndDoesNotStackAnotherHeart(){
        var dose=new SpiceConsumption.Dose(0,0);
        for(int i=1;i<=5;i++){
            dose=dose.eat(i*1000L);
            assertEquals(2*i,dose.extraHealth());
            assertFalse(dose.overdose());
        }
        dose=dose.eat(304999);
        assertTrue(dose.overdose());
        assertEquals(0,dose.extraHealth());
        assertFalse(dose.expired(334998));
        assertTrue(dose.expired(334999));
        assertEquals(1,dose.eat(334999).count());
        assertEquals(dose,dose.eat(305000));
    }
    @Test void timerRefreshesAndExpiryMakesNextDoseSafe(){
        var dose=new SpiceConsumption.Dose(4,300000).eat(299999);
        assertEquals(599999,dose.until());
        assertTrue(dose.eat(599998).overdose());
        assertEquals(1,dose.eat(599999).count());
    }

    @Test void onlyRealRawMelangeQualifies(){
        ItemStack item=mock(ItemStack.class);
        ItemMeta meta=mock(ItemMeta.class);
        PersistentDataContainer tags=mock(PersistentDataContainer.class);
        when(item.getType()).thenReturn(Material.ORANGE_DYE);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        assertFalse(SpiceConsumption.makeEdible(item));
        var key=new NamespacedKey("dunerealms","item");
        when(tags.get(key,PersistentDataType.STRING)).thenReturn("refined_spice","spice");
        assertFalse(SpiceConsumption.makeEdible(item));
        assertTrue(ExchangeInventory.rawSpice(item));
        when(tags.has(new NamespacedKey("dunerealms","preview_only"))).thenReturn(true);
        assertFalse(SpiceConsumption.makeEdible(item));
    }
}
