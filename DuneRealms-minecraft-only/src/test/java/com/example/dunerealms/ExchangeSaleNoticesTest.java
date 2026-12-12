package com.example.dunerealms;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExchangeSaleNoticesTest {
    @Test void partialSaleShowsGrossAndListing() {
        var sale = new ExchangeSaleNotices.Sale("order", UUID.randomUUID(), 403, "Truffle", 3, 125);
        assertEquals("[Exchange] Sold 3 × Truffle for 3.75 DM before tax (listing #403).", sale.message());
    }
    @Test void itemTitleCannotAddChatLinesOrColours() {
        var sale = new ExchangeSaleNotices.Sale("order", UUID.randomUUID(), 1, "§aSweet\n Berries", 1, 5);
        assertEquals("[Exchange] Sold 1 × Sweet Berries for 0.05 DM before tax (listing #1).", sale.message());
    }
}
