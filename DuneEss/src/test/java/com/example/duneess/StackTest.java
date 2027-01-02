package com.example.duneess;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class StackTest {
 @Test void stackRespectsLimitsAndIdentity(){
  var a=mock(ItemStack.class);var b=mock(ItemStack.class);var c=mock(ItemStack.class);
  when(a.getMaxStackSize()).thenReturn(16);
  when(a.getAmount()).thenReturn(10);
  when(b.getAmount()).thenReturn(12);
  when(a.isSimilar(b)).thenReturn(true);
  ItemStack[] slots={a,b,c};
  assertEquals(0, StaffItemTools.stack(slots));
  verify(a).setAmount(16);verify(b).setAmount(6);verify(c,never()).setAmount(anyInt());
  when(b.getAmount()).thenReturn(3);
  assertEquals(1, StaffItemTools.stack(slots));assertNull(slots[1]);
 }
}
