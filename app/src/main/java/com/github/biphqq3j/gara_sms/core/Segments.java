package com.github.biphqq3j.gara_sms.core;

import java.util.ArrayList;

/** Fallback for Android 5.1 devices whose EMS check requires READ_PHONE_STATE.
 * The device can still measure short text without accessing subscription details.
 * The 6-byte concatenation header leaves 153 septets or 67 UTF-16 code units. */
public final class Segments {
    private Segments() {}

    /** Return encoded septets, or -1 for text requiring Unicode. Inputs are at most 70 units. */
    public interface Meter { int septets(String text); }

    public static ArrayList<String> divide(String text, Meter meter) {
        ArrayList<String> result = new ArrayList<>();
        if (text.isEmpty()) return result;
        int septets = 0;
        for (int start = 0; start < text.length();) {
            int end = boundary(text, start, 70);
            int measured = meter.septets(text.substring(start, end));
            if (measured < 0) { septets = -1; break; }
            septets += measured;
            start = end;
        }
        if (septets < 0) {
            int limit = text.length() <= 70 ? 70 : 67;
            for (int start = 0; start < text.length();) {
                int end = boundary(text, start, limit);
                result.add(text.substring(start, end));
                start = end;
            }
        } else if (septets <= 160) {
            result.add(text);
        } else {
            int start = 0, used = 0;
            for (int i = 0; i < text.length();) {
                int next = text.offsetByCodePoints(i, 1);
                int cost = meter.septets(text.substring(i, next));
                if (cost <= 0 || cost > 2) throw new IllegalArgumentException("Invalid GSM symbol");
                if (used + cost > 153) {
                    result.add(text.substring(start, i));
                    start = i;
                    used = 0;
                }
                used += cost;
                i = next;
            }
            result.add(text.substring(start));
        }
        return result;
    }

    private static int boundary(String text, int start, int width) {
        int end = Math.min(start + width, text.length());
        if (end < text.length() && Character.isHighSurrogate(text.charAt(end-1))
                && Character.isLowSurrogate(text.charAt(end))) end--;
        return end;
    }
}
