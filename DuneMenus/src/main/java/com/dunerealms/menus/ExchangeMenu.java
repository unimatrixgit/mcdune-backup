package com.dunerealms.menus;
import org.bukkit.entity.Player;
/** Every public menu entry uses the already working native Exchange flow. */
final class ExchangeMenu extends Menu {
 ExchangeMenu(DuneMenusPlugin plugin,Player player,Menu parent){super(plugin,player,parent);}
 @Override boolean launchNative(){plugin.openNativeExchange(player);return true;}
 String id(){return "exchange";}Skin skin(){return Skin.MARKET;}String title(){return "Exchange";}int rows(){return 6;}
 void draw(){throw new IllegalStateException("Exchange must use the native service");}
}
