package com.evsuite.launcher;

import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;

/** Value typography for the metric cards: the number carries the size, the unit steps back. */
final class MetricText {
    /** Longest trailing word still treated as a unit ("kWh", "Mbps", "dBm", "kB/s"). */
    private static final int MAX_UNIT = 5;

    private MetricText() {
    }

    /**
     * Where the unit starts in {@code value} — the word after the last space, when a digit
     * precedes that space and the word holds no digit — or -1. Pure, for the JVM tests.
     */
    static int unitStart(String value) {
        int space = value.lastIndexOf(' ');
        if (space <= 0 || space == value.length() - 1) {
            return -1;
        }
        String unit = value.substring(space + 1);
        if (unit.length() > MAX_UNIT || !Character.isDigit(value.charAt(space - 1))) {
            return -1;
        }
        for (int i = 0; i < unit.length(); i++) {
            if (Character.isDigit(unit.charAt(i))) {
                return -1;
            }
        }
        return space + 1;
    }

    static CharSequence withSmallUnit(String value, int unitColour) {
        int start = unitStart(value);
        if (start < 0) {
            return value;
        }
        SpannableString text = new SpannableString(value);
        text.setSpan(new RelativeSizeSpan(0.5f), start, value.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(unitColour), start, value.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }
}
