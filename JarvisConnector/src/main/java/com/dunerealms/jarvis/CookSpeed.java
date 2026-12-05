package com.dunerealms.jarvis;

/** Cook-time arithmetic for spice-infused cookers (kept free of Bukkit types so it can be unit tested). */
final class CookSpeed {
 private CookSpeed(){}
 /** Vanilla total cook time -> the time at double speed; never below one tick. */
 /** Burn ticks that smelt exactly {@code items} items, given the vanilla cook time of the cooker and whether it is infused (double speed). */
 static int burnTicks(int vanillaCook,boolean infused,int items){return Math.min(32767,Math.max(1,(infused?doubled(vanillaCook):vanillaCook)*items));}
 static int doubled(int vanillaTotal){return Math.max(1,vanillaTotal/2);}
}
