package com.dunerealms.jarvis;

import java.io.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QuestResponseTest {
    private static byte[] read(String endpoint,int size)throws IOException {
        String path="/internal/game/"+endpoint;
        return SharedGameApi.readResponse(new ByteArrayInputStream(new byte[size]),path,SharedGameApi.responseLimit(path));
    }
    @Test void acceptsObservedQuestSizeAndKeepsBoundedReads()throws IOException {
        assertEquals(324478,read("quests",324478).length);
        assertEquals(1048576,read("quests",1048576).length);
        assertEquals("Quest view is too large",assertThrows(IOException.class,()->read("quests",1048577)).getMessage());
        assertEquals("Organisation view is too large",assertThrows(IOException.class,()->read("organisations",262145)).getMessage());
        assertThrows(IOException.class,()->read("quest-events",262145));
    }
}
