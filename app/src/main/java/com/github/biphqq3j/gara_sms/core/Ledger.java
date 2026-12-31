package com.github.biphqq3j.gara_sms.core;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public final class Ledger {
    public static final TimeZone JAPAN = TimeZone.getTimeZone("Asia/Tokyo");
    public final long start, end;
    public int domestic, overseas, missing, estimated;
    public long domesticCost, overseasCost;

    public Ledger(long now, List<Letter> history, int local, int abroad, Plan.Counter counter) {
        this(now, history, local, abroad, local, abroad, counter);
    }
    public Ledger(long now, List<Letter> history, int local, int abroad,
                  int localExtra, int abroadExtra, Plan.Counter counter) {
        this(now, history, Tariff.linear(local,localExtra), Tariff.linear(abroad,abroadExtra),counter);
    }

    public Ledger(long now, List<Letter> history, Tariff local, Tariff abroad, Plan.Counter counter) {
        Calendar c = Calendar.getInstance(JAPAN);
        c.setTimeInMillis(now);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        start = c.getTimeInMillis();
        c.add(Calendar.MONTH, 1);
        end = c.getTimeInMillis();
        for (Letter msg : history) {
            if (msg.type != Letter.SENT || msg.time < start || msg.time >= end) continue;
            String dest = Plan.destination(msg.address);
            if (dest == null) { missing++; continue; }
            boolean foreign = Plan.international(dest);
            int count = 1;
            long fee = msg.fee;
            if (fee < 0) {
                if (msg.body.isEmpty()) { missing++; continue; }
                count = counter.count(msg.body);
                if (count <= 0 || count > Tariff.ROWS) { missing++; continue; }
                estimated += count;
                fee = (foreign ? abroad : local).price(count);
            }
            if (foreign) { overseas += count; overseasCost += fee; }
            else { domestic += count; domesticCost += fee; }
        }
    }
    public long total() { return domesticCost + overseasCost; }
    public int count() { return domestic + overseas; }
}
