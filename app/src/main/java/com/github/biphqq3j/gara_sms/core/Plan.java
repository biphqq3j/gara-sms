package com.github.biphqq3j.gara_sms.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Japanese-origin prices in hundredths of a yen. Never reprice a confirmed part. */
public final class Plan {
    public static final int DOMESTIC = 330, OVERSEAS = 10000;
    public final String address;
    public final int unit, separateCount, joinedCount;
    private final Tariff tariff;
    public final boolean joined;
    public final List<String> parts;

    public interface Counter { int count(String body); }
    public interface Divider { List<String> divide(String body); }

    public Plan(String raw, String body, int domestic, int overseas, Counter counter) {
        this(raw, body, domestic, overseas, domestic, overseas, counter, null);
    }

    /** Compare actual modem segments, not Java character counts. Prefer a joined message on ties. */
    public Plan(String raw, String body, int domestic, int overseas, int localExtra, int foreignExtra,
                Counter counter, Divider divider) {
        this(raw, body, Tariff.linear(domestic,localExtra), Tariff.linear(overseas,foreignExtra), counter, divider);
    }

    public Plan(String raw, String body, Tariff domestic, Tariff abroad, Counter counter, Divider divider) {
        address = destination(raw);
        tariff = address != null && international(address) ? abroad : domestic;
        unit = address == null ? -1 : tariff.price(1);
        List<String> independent = split(body, counter);
        separateCount = independent.size();
        List<String> grouped = separateCount > 1 ? joinedParts(body, divider) : Collections.emptyList();
        joinedCount = grouped.size();
        joined = address != null && joinedCount > 1 && joinedCost() <= separateCost();
        parts = Collections.unmodifiableList(joined ? grouped : independent);
    }

    private static List<String> joinedParts(String body, Divider divider) {
        if (divider != null) {
            try {
                List<String> blocks = divider.divide(body);
                // au lists at most 10 segments (670 full-width / 1,530 basic GSM characters).
                if (blocks == null || blocks.size() < 2 || blocks.size() > Tariff.ROWS) return Collections.emptyList();
                int start = 0;
                for (String block : blocks) {
                    if (block == null || block.isEmpty() || !body.startsWith(block, start) ||
                            Character.isLowSurrogate(block.charAt(0)) ||
                            Character.isHighSurrogate(block.charAt(block.length() - 1))) return Collections.emptyList();
                    start += block.length();
                }
                if (start == body.length()) return new ArrayList<>(blocks);
            } catch (RuntimeException unavailable) { /* Individual messages still work. */ }
        }
        return Collections.emptyList();
    }

    public long separateCost() { return (long) unit * separateCount; }
    public long joinedCost() { return joinedCount == 0 ? -1 : tariff.price(joinedCount); }
    public int fee(int index) { return joined ? tariff.part(joinedCount, index) : unit; }
    public long total() { return joined ? joinedCost() : separateCost(); }
    public static String yen(long amount) {
        return BigDecimal.valueOf(amount, 2).stripTrailingZeros().toPlainString();
    }
    public static int price(String s) {
        if (!s.matches("[0-9]{1,5}([.][0-9]{1,2})?")) throw new IllegalArgumentException();
        return new BigDecimal(s).movePointRight(2).intValueExact();
    }

    /** Keep opaque sender IDs intact, and never discard unexpected characters to form a number. */
    public static String key(String raw) {
        if (raw == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : raw.toCharArray()) {
            if (ch >= '０' && ch <= '９') ch -= '０' - '0';
            if (ch == '＋') ch = '+';
            if (" -()　ー−－（）".indexOf(ch) >= 0) continue;
            if (ch != '+' && (ch < '0' || ch > '9')) return raw;
            b.append(ch);
        }
        String s = b.toString();
        if (s.startsWith("010")) s = "+" + s.substring(3);
        if (s.startsWith("+81")) s = "0" + s.substring(3);
        return s;
    }

    public static String destination(String raw) {
        String s = key(raw);
        if (s.matches("0[6789]0[0-9]{8}")) return s;
        if (s.matches("[+][1-9][0-9]{6,14}")) return "010" + s.substring(1);
        return null;
    }
    public static boolean international(String destination) { return destination.startsWith("010"); }

    // Each call sends an independent SMS. Ask the modem's encoder, never split a surrogate pair.
    static List<String> split(String text, Counter counter) {
        List<String> parts = new ArrayList<>();
        for (int start = 0; start < text.length();) {
            int end = Math.min(text.length(), start + 160);
            if (end < text.length() && Character.isLowSurrogate(text.charAt(end))) end--;
            int lo = 1, hi = text.codePointCount(start, end), best = 0;
            // Japanese text usually fills 70 units. Check that boundary first,
            // avoiding repeated calls to the handset's expensive length service.
            if (end-start > 70) {
                int edge = start + 70;
                if (Character.isLowSurrogate(text.charAt(edge))) edge--;
                int next = text.offsetByCodePoints(edge, 1);
                if (counter.count(text.substring(start, next)) == 1) {
                    if (next == end || counter.count(text.substring(start, end)) == 1) {
                        best = end;
                        hi = 0;
                    } else {
                        best = next;
                        lo = text.codePointCount(start, next) + 1;
                        hi--;
                    }
                } else if (counter.count(text.substring(start, edge)) == 1) {
                    best = edge;
                    hi = 0;
                } else hi = text.codePointCount(start, edge) - 1;
            } else if (counter.count(text.substring(start, end)) == 1) {
                best = end;
                hi = 0;
            }
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                int cut = text.offsetByCodePoints(start, mid);
                if (counter.count(text.substring(start, cut)) == 1) {
                    best = cut;
                    lo = mid + 1;
                } else hi = mid - 1;
            }
            if (best == 0) throw new IllegalArgumentException("Invalid SMS length");
            if (best < text.length() && best > start + 1 &&
                    text.charAt(best - 1) == '\r' && text.charAt(best) == '\n') best--;
            parts.add(text.substring(start, best));
            start = best;
        }
        return parts;
    }
}
