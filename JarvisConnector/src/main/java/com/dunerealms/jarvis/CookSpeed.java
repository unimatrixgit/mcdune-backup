package com.dunerealms.jarvis;

/** Cook-time arithmetic for spice-infused cookers (kept free of Bukkit types so it can be unit tested). */
final class CookSpeed {
 private CookSpeed(){}
 /** Vanilla total cook time -> the time at double speed; never below one tick. */
 static int doubled(int vanillaTotal){return Math.max(1,vanillaTotal/2);}
}
