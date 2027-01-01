package com.dunerealms.gui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SmugglerDestinationsTest {
    @Test void pagesContainEveryOwnedOrganisationWithoutUsingTheFrameOrNavigationRow() {
        var destinations = IntStream.range(0, 30)
            .mapToObj(i -> new SmugglerDestinations.Destination(Integer.toString(i),
                SmugglerDestinations.Kind.COMPANY, "Company " + i, "Caladan", null))
            .toList();
        var first = SmugglerDestinations.page(destinations, 0);
        var last = SmugglerDestinations.page(destinations, 1);
        assertEquals(destinations.subList(0, 28), first.destinations());
        assertEquals(destinations.subList(28, 30), last.destinations());
        assertFalse(first.hasPrevious());
        assertTrue(first.hasNext());
        assertTrue(last.hasPrevious());
        assertFalse(last.hasNext());
        var slots = IntStream.range(0, 28).map(SmugglerDestinations::slot).boxed().toList();
        assertEquals(28, slots.stream().distinct().count());
        assertTrue(slots.stream().allMatch(slot -> slot >= 9 && slot < 45 && slot % 9 != 0 && slot % 9 != 8));
    }

    @Test void unavailableOwnedDestinationsStayVisibleAndTheQuoteKeepsTheExactFare() {
        var unavailable = new SmugglerDestinations.Destination("1", SmugglerDestinations.Kind.CLAN,
            "Clan", null, "No registered Home Block");
        assertEquals(List.of(unavailable), SmugglerDestinations.page(List.of(unavailable), 0).destinations());
        assertFalse(unavailable.available());
        var quote = new SmugglerDestinations.Quote(unavailable, 12507, "Destination unavailable");
        assertEquals("125.07 DM", quote.fare());
        assertFalse(quote.canBoard());
    }
}
