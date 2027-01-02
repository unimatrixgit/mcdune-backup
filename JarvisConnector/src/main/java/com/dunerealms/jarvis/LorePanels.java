package com.dunerealms.jarvis;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
/** Native bitmap panels with vanilla-font text. Presentation only. */
final class LorePanels {
 static final int WIDTH=176;
 static final Key FONT=Key.key("dunerealms:lore_panels");
 static final LegacyComponentSerializer LEGACY=LegacyComponentSerializer.legacyAmpersand();
 // Vanilla 1.21.8 ASCII advances, space through tilde.
 static final String ADVANCES="42466662444626266666666666225656766666666466666666666666666464663666665662653666666646666664247";
 static int width(String legacy){int width=0;boolean bold=false;for(int i=0;i<legacy.length();i++){char c=legacy.charAt(i);if((c=='&'||c=='§')&&i+1<legacy.length()){char code=Character.toLowerCase(legacy.charAt(++i));if(code=='l')bold=true;else if("0123456789abcdefrx".indexOf(code)>=0)bold=false;continue;}width+=(c>=32&&c<127?ADVANCES.charAt(c-32)-'0':6)+(bold&&c!=' '?1:0);}return width;}
 static Component glyph(int code){return Component.text(Character.toString(code)).font(FONT).color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD,false).decoration(TextDecoration.ITALIC,false);}
 static Component row(int quality,int kind,String legacy){
  Component text=Component.empty().decoration(TextDecoration.ITALIC,false).append(LEGACY.deserialize(legacy).font(Key.key("minecraft:default")));
  int size=width(legacy);if(size>WIDTH-8)return text;
  return Component.empty().append(glyph(0xe900+quality*8+kind)).append(glyph(0xe9ff)).append(glyph(0xea04)).append(text).append(glyph(0xea00+WIDTH-4-size));
 }
 private LorePanels(){}
}
