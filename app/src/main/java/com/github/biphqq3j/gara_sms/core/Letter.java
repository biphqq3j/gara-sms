package com.github.biphqq3j.gara_sms.core;

public final class Letter {
    // Matches Telephony.TextBasedSmsColumns, also used by the offline preview.
    public static final int IN = 1, SENT = 2, SENDING = 4, FAILED = 5;
    public static final int NONE = -1, DELIVERED = 0, WAITING = 32, UNDELIVERED = 64;
    public final long id, time;
    public final String address, body;
    public final int type, report;
    public final boolean unread;
    public int fee = -1, part = 1, parts = 1;

    public Letter(long id, long time, String address, String body, int type, int report, boolean unread) {
        this.id = id;
        this.time = time;
        this.address = address == null ? "" : address;
        this.body = body == null ? "" : body;
        this.type = type;
        this.report = report;
        this.unread = unread;
    }

    public String key() { return Plan.key(address); }
    public boolean incoming() { return type == IN; }

    /** Only final successful delivery is shown as delivered. Out-of-order callbacks are possible. */
    public static int receipt(int status, boolean cdma) {
        if (cdma || (status >>> 16) != 0) {
            int error = status >>> 24, code = (status >>> 16) & 255;
            if (error == 0 && code == 2) return DELIVERED;
            if (error == 3 || (error == 0 && code == 3)) return UNDELIVERED;
            if (error == 2 || (error == 0 && code == 0)) return WAITING;
            return NONE;
        }
        if (status == 0) return DELIVERED;
        if (status >= 32 && status < 64) return WAITING;
        if (status >= 64 && status < 128) return UNDELIVERED;
        return NONE;
    }
}
