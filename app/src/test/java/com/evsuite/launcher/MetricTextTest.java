package com.evsuite.launcher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MetricTextTest {
    @Test public void aNumberAndItsUnitSplit() {
        assertEquals(3, MetricText.unitStart("85 %"));
        assertEquals(4, MetricText.unitStart("312 km"));
        assertEquals(5, MetricText.unitStart("12.3 kWh"));
        assertEquals(10, MetricText.unitStart("1.2 / 3.8 GB"));
    }

    @Test public void wordsAndBareNumbersStayWhole() {
        assertEquals(-1, MetricText.unitStart("14:32"));
        assertEquals(-1, MetricText.unitStart("3 / 7"));
        assertEquals(-1, MetricText.unitStart("Plugged in"));
        assertEquals(-1, MetricText.unitStart("1d 3h 12m"));
        assertEquals(-1, MetricText.unitStart("—"));
    }
}
