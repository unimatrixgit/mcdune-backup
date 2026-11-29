package com.dunerealms.menus;
import java.util.Locale;
final class ServiceSection {
 static String of(String title){String t=title.toLowerCase(Locale.ROOT);if(t.contains("war")||t.contains("muster"))return "war";if(t.contains("quest")||t.contains("mission"))return "missions";if(t.contains("exchange"))return "exchange";if(t.contains("spice"))return "spice";if(t.contains("guild")||t.contains("travel")||t.contains("navigator"))return "travel";if(t.contains("clan")||t.contains("company")||t.contains("house"))return "house";return "hub";}
}
