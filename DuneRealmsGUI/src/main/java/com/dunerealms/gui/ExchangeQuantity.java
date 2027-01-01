package com.dunerealms.gui;
import java.util.*;
final class ExchangeQuantity {
 record Selection(int available,int amount,long unit) {
  Selection {
   if(available<1||available>64||amount<1||amount>available||unit<1)throw new IllegalArgumentException();
  }
  long total(){return Math.multiplyExact(unit,amount);}
  boolean canAdd(){return amount<available;}
  boolean canRemove(){return amount>1;}
 }
 static List<Integer> presets(int available){return List.of(16,32,64).stream().filter(n->n<=available).toList();}
}
