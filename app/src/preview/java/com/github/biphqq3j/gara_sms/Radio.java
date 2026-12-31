package com.github.biphqq3j.gara_sms;

import android.app.Activity;
import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import com.github.biphqq3j.gara_sms.core.Letter;
import com.github.biphqq3j.gara_sms.core.Plan;

/** Separate build with fictional data, no telephony permissions or sender. */
final class Radio {
    static final boolean PREVIEW = true;
    private static final long NOW = System.currentTimeMillis();
    private static boolean opened;
    static boolean chosen(Context c) { return false; }
    static boolean ready(Context c) { return true; }
    static void choose(Activity a) { Desk.toast(a, R.string.preview_hint); }
    static boolean dispatch(Context c, Plan plan) { throw new UnsupportedOperationException(); }
    static void markRead(Context c, List<Letter> rows) {
        for (Letter m : rows) if (m.unread) opened = true;
    }
    static List<Letter> read(Context c) {
        String[] text = c.getResources().getStringArray(R.array.samples);
        String[] people = c.getResources().getStringArray(R.array.people);
        int[] person = {2, 0, 0, 1, 0, 0};
        int[] minutes = {1260, 117, 101, 33, 12, 3};
        List<Letter> result = new ArrayList<>();
        for (int i = 0; i < text.length; i++) {
            boolean sent = i == 2 || i == 3 || i == 4;
            Letter m = new Letter(i + 1, NOW - minutes[i] * 60000L, people[person[i]], text[i],
                    sent ? Letter.SENT : Letter.IN, sent ? Letter.DELIVERED : Letter.NONE, i == 5 && !opened);
            if (sent) m.fee = Plan.DOMESTIC;
            result.add(m);
        }
        return result;
    }
}
