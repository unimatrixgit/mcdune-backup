package com.dunerealms.notices;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SessionsTest {
    @Test void switchesSilentLoginsAndFailedLoginsDoNotAnnounce() {
        var sessions = new Sessions<Object>();
        var user = new Object();
        assertFalse(sessions.leave(user));
        assertTrue(sessions.join(user,true,false));
        assertFalse(sessions.join(user,false,false));
        assertFalse(sessions.join(user,true,false));
        assertTrue(sessions.leave(user));
        assertFalse(sessions.leave(user));
        assertFalse(sessions.join(user,true,true));
        assertFalse(sessions.join(user,false,false));
        assertFalse(sessions.leave(user));
    }
}
