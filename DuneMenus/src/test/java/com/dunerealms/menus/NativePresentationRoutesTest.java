package com.dunerealms.menus;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class NativePresentationRoutesTest {
 @Test void oldNpcAndLobbyTravelEntryOpensNewPresentation(){assertEquals("travel",NativePresentationRoutes.route("duneess",new String[]{"travel"}));assertEquals("travel",NativePresentationRoutes.route("server",new String[]{}));assertEquals("hub",NativePresentationRoutes.route("dune",new String[]{"menu"}));assertEquals("hub",NativePresentationRoutes.route("duneess",new String[]{"menu"}));assertEquals("exchange",NativePresentationRoutes.route("duneess",new String[]{"exchange"}));assertEquals("exchange",NativePresentationRoutes.route("exchange",new String[]{}));}
 @Test void targetedTravelAndFinancialAdministrationStayWithWorkingBackend(){for(String[] args:new String[][]{{"travel","arrakis"},{"pay","somebody","100"},{"sell"},{"balance"},{"admin","solari","set"},{"menu","reload"}})assertNull(NativePresentationRoutes.route("duneess",args));assertNull(NativePresentationRoutes.route("server",new String[]{"arrakis"}));assertNull(NativePresentationRoutes.route("dune",new String[]{"admin"}));}
}
