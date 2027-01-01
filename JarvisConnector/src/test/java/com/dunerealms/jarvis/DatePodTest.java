package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
class DatePodTest {
    @Test void immatureDatesReturnOnlyThePlantedSeed() {
        assertEquals(1,HazelnutPods.dateSeedCount(false));
        assertEquals(2,HazelnutPods.dateSeedCount(true));
    }
}
