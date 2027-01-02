package com.dunerealms.reload;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LayerTest {
    String hash="a".repeat(40), sha="0".repeat(64);
    String url="https://www.dunerealms.com/downloads/DuneRealms-Test-"+hash+".zip";
    @Test void versioned() { assertEquals(url,DuneReload.checked(url,sha,hash).url()); }
    @Test void rejectBadSources() {
        for(String u:new String[]{url.replace("https","http"),url.replace("www.","fake."),url+"?new",url.replace(hash,"latest")})
            assertThrows(IllegalArgumentException.class,()->DuneReload.checked(u,sha,hash));
    }
    @Test void checkBothHashes(){
        assertThrows(IllegalArgumentException.class,()->DuneReload.checked(url,sha,""));
        assertThrows(IllegalArgumentException.class,()->DuneReload.checked(url,hash,hash));
    }
}
