package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ExchangePriceTest {
 @Test void decimalInputIsExactAndBoundedWithoutRounding(){assertEquals(1,ExchangePrice.parse("0.01"));assertEquals(2101,ExchangePrice.parse("21.01"));assertEquals(100000000,ExchangePrice.parse("1000000.00"));for(String value:new String[]{"0","-1","1.001","1,00","1e6","1000000.01","9999999","NaN",""," 1"})assertThrows(IllegalArgumentException.class,()->ExchangePrice.parse(value));}
}
