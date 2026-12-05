package com.dunerealms.gui;
import java.util.*;
final class ExchangeQuantity {
 static List<Integer> presets(int available){return List.of(16,32,64).stream().filter(n->n<=available).toList();}
}
