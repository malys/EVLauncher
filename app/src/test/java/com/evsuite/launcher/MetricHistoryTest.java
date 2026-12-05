package com.evsuite.launcher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MetricHistoryTest {
    @Test public void keepsOrderAndDropsTheOldestOnceFull() {
        MetricHistory h = new MetricHistory();
        for (int i = 0; i < MetricHistory.CAPACITY + 5; i++) {
            h.add(i, i * MetricHistory.MIN_GAP_MS);
        }
        float[] out = new float[MetricHistory.CAPACITY];
        assertEquals(MetricHistory.CAPACITY, h.copyTo(out));
        assertEquals(5f, out[0], 0f);
        assertEquals(MetricHistory.CAPACITY + 4f, out[MetricHistory.CAPACITY - 1], 0f);
    }

    @Test public void aSecondRenderInTheSameTickIsNotASample() {
        MetricHistory h = new MetricHistory();
        h.add(1f, 10_000);
        h.add(2f, 10_500);
        h.add(3f, 12_000);
        float[] out = new float[MetricHistory.CAPACITY];
        assertEquals(2, h.copyTo(out));
        assertEquals(3f, out[1], 0f);
    }
}
