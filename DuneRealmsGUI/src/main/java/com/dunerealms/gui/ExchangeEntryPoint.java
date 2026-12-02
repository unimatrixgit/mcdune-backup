package com.dunerealms.gui;
/** Route command aliases to the same native Exchange service as the GUI button. */
final class ExchangeEntryPoint {
 private ExchangeEntryPoint(){}
 static boolean matches(String command,String[] args){String label=command.replaceFirst("^[^:]+:","");return label.equalsIgnoreCase("exchange")||label.equalsIgnoreCase("drgui")&&args.length==1&&args[0].equalsIgnoreCase("exchange");}
}
