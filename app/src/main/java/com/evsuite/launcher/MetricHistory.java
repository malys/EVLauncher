package com.evsuite.launcher;

import java.util.EnumMap;
import java.util.Map;

/**
 * The last {@link #CAPACITY} readings of each charted metric, in memory only.
 *
 * <p>Samples are taken on the page's own refresh ticks, so nothing is read while the page is
 * not on screen and nothing is written to disk: the chart shows the minutes the driver has
 * been looking, which is what a live chart is for. Static so a rebuilt grid (a card moved, a
 * style changed) keeps its curve. Main thread only, like the ticker that feeds it.
 */
final class MetricHistory {
    /** Six minutes at the page's 3 s refresh. */
    static final int CAPACITY = 120;
    static final long MIN_GAP_MS = 2_000;

    private static final Map<Metric, MetricHistory> ALL = new EnumMap<>(Metric.class);

    private final float[] ring = new float[CAPACITY];
    private int next;
    private int size;
    private long lastMs;

    static MetricHistory of(Metric metric) {
        MetricHistory history = ALL.get(metric);
        if (history == null) {
            history = new MetricHistory();
            ALL.put(metric, history);
        }
        return history;
    }

    /** Grid rebuilds re-render at once; a sample closer than {@link #MIN_GAP_MS} is dropped. */
    void add(float value, long nowMs) {
        if (size > 0 && nowMs - lastMs < MIN_GAP_MS) {
            return;
        }
        lastMs = nowMs;
        ring[next] = value;
        next = (next + 1) % CAPACITY;
        if (size < CAPACITY) {
            size++;
        }
    }

    /** Oldest first, into {@code out}; returns how many values were written. */
    int copyTo(float[] out) {
        int start = (next - size + CAPACITY) % CAPACITY;
        for (int i = 0; i < size; i++) {
            out[i] = ring[(start + i) % CAPACITY];
        }
        return size;
    }
}
