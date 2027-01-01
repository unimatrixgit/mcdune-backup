package com.example.dunechest;

import java.util.HashMap;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TinPressTest {
    @Test void paperAndOriginalKeysAcceptOnlyMatchingTin() {
        var item = mock(ItemStack.class);
        var choice = mock(RecipeChoice.class);
        when(choice.test(item)).thenReturn(true);
        var recipe = mock(ShapedRecipe.class);
        for (String grid : new String[]{"abcdefghi", "IIIIIIIII", "RRRRRRRRR"}) {
            var map = new HashMap<Character,RecipeChoice>();
            for (char c : grid.toCharArray()) map.put(c,choice);
            when(recipe.getShape()).thenReturn(new String[]{grid.substring(0,3),grid.substring(3,6),grid.substring(6)});
            when(recipe.getChoiceMap()).thenReturn(map);
            assertTrue(IngotPress.matchesTinGrid(recipe,item));
            assertFalse(IngotPress.matchesTinGrid(recipe,mock(ItemStack.class)));
            map.remove(grid.charAt(8));
            assertFalse(IngotPress.matchesTinGrid(recipe,item));
        }
    }
}
