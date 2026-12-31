package com.github.biphqq3j.gara_sms.core;

/** Each row is the total price of ONE message of a given length, in 0.01 yen. */
public final class Tariff {
    public static final int ROWS = 10;
    private final int[] total;

    public Tariff(int[] prices) {
        if (prices.length != ROWS) throw new IllegalArgumentException();
        total = prices.clone();
        for (int price : total) if (price < 0) throw new IllegalArgumentException();
    }
    public static Tariff linear(int first, int step) {
        int[] rates = new int[ROWS];
        for (int i = 0; i < ROWS; i++) rates[i] = first + i * step;
        return new Tariff(rates);
    }
    public int price(int count) {
        if (count < 1 || count > ROWS) throw new IllegalArgumentException();
        return total[count - 1];
    }
    public static int limit(int count, boolean gsm) {
        if (count == 0) return 0;
        if (count == 1) return gsm ? 160 : 70;
        return count * (gsm ? 153 : 67);
    }

    /** Each callback can succeed independently. Allocate the frozen quote across
     * parts, including non-linear discounts, without negative charges or rounding. */
    public int part(int count, int index) {
        int before = 0;
        for (int i = 0; i < index; i++) before = Math.max(before, total[i]);
        int after = Math.max(before, total[index]);
        return Math.min(price(count), after) - Math.min(price(count), before);
    }
}
