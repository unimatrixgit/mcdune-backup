package com.dunerealms.jarvis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FoodHydrationTest {
    @Test void restoresOnceAndKeepsExistingAmounts(){
        assertEquals(4,RegionalCooking.foodHydration("strawberries",0));
        assertEquals(4,RegionalCooking.foodHydration("scottish_turnip",0));
        assertEquals(6,RegionalCooking.foodHydration("house_menu_date_palm_slaw",0));
        assertEquals(14,RegionalCooking.foodHydration("ordos_cullen_skink",0));
        assertEquals(16,RegionalCooking.foodHydration("beef_stock",16));
        assertEquals(0,RegionalCooking.foodHydration("strawberry_shortcake",0));
        assertEquals(0,RegionalCooking.foodHydration("pork_jerky",0));
    }
}
