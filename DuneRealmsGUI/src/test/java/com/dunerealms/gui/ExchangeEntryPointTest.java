package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ExchangeEntryPointTest {
 @Test void publicAndNamespacedExchangeAliasesUseTheNativeService(){for(String command:new String[]{"exchange","dunerealmsgui:exchange","duneess:exchange","EXCHANGE"})assertTrue(ExchangeEntryPoint.matches(command,new String[0]));assertTrue(ExchangeEntryPoint.matches("drgui",new String[]{"exchange"}));}
 @Test void otherMenusAndMalformedArgumentsKeepTheirOwnRoutes(){assertFalse(ExchangeEntryPoint.matches("spice",new String[0]));assertFalse(ExchangeEntryPoint.matches("drgui",new String[0]));assertFalse(ExchangeEntryPoint.matches("drgui",new String[]{"exchange","buy"}));}
}
