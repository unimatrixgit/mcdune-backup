package com.example.duneess;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.junit.jupiter.api.Test;

class CondenseTinTest {
 @Test void combineOnlyAcceptedStacksAndKeepRemainder() {
  var choice = mock(RecipeChoice.ExactChoice.class);
  var a = mock(ItemStack.class);
  var b = mock(ItemStack.class);
  var other = mock(ItemStack.class);
  when(choice.test(a)).thenReturn(true);
  when(choice.test(b)).thenReturn(true);
  when(other.getAmount()).thenReturn(64);
  when(a.getAmount()).thenReturn(8);
  when(b.getAmount()).thenReturn(12);
  assertArrayEquals(new int[]{0,0}, StaffItemTools.tinDebits(new ItemStack[]{a,other},choice));
  assertArrayEquals(new int[]{8,0,0,10}, StaffItemTools.tinDebits(new ItemStack[]{a,null,other,b},choice));
  when(b.getAmount()).thenReturn(1);
  assertArrayEquals(new int[]{8,1}, StaffItemTools.tinDebits(new ItemStack[]{a,b},choice));
 }
}
