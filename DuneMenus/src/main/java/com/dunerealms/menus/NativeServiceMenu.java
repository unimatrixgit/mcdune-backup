package com.dunerealms.menus;
import java.util.Set;import org.bukkit.entity.Player;
/** Only the presentation changes; original JARVIS/native service callbacks own behaviour. */
final class NativeServiceMenu extends Menu {
 static final Set<String> IDS=Set.of("hub","travel","exchange","clan","company","missions","spice","war","politics","lore","cookbook","mentat","house","equipment");
 private final String target;
 NativeServiceMenu(DuneMenusPlugin plugin,Player player,Menu parent,String target){super(plugin,player,parent);this.target=target;}
 @Override boolean launchNative(){plugin.openNativeService(player,target);return true;}
 String id(){return target;}Skin skin(){return Skin.GOLD;}String title(){return "Imperial services";}int rows(){return 6;}
 void draw(){throw new IllegalStateException("Native service presentation required");}
}
