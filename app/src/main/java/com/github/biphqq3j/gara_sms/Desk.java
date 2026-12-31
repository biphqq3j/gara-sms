package com.github.biphqq3j.gara_sms;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsMessage;
import android.telephony.SmsManager;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.github.biphqq3j.gara_sms.core.Ledger;
import com.github.biphqq3j.gara_sms.core.Plan;
import com.github.biphqq3j.gara_sms.core.Segments;
import com.github.biphqq3j.gara_sms.core.Tariff;

final class Desk {
    // Serialize provider changes and status callbacks even if reports arrive immediately.
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final Handler UI = new Handler(Looper.getMainLooper());
    static final String ADDRESS = "address";
    static final String DOMESTIC = "domestic", OVERSEAS = "overseas";
    static final String NOTIFY = "notify", VIBRATE = "vibrate", SOUND = "sound";

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("desk", Context.MODE_PRIVATE);
    }
    static String priceKey(boolean international, int count) {
        String key = international ? OVERSEAS : DOMESTIC;
        return count == 1 ? key : key + "_" + count;
    }

    static Tariff tariff(Context c, boolean international) {
        SharedPreferences prefs = prefs(c);
        int[] amounts = new int[Tariff.ROWS];
        int base = prefs.getInt(priceKey(international, 1), international ? Plan.OVERSEAS : Plan.DOMESTIC);
        for (int i = 0; i < amounts.length; i++)
            amounts[i] = prefs.getInt(priceKey(international, i+1), base * (i+1));
        return new Tariff(amounts);
    }

    static int length(String body) {
        try {
            int[] size = SmsMessage.calculateLength(body, false);
            return size == null ? 0 : size[0];
        } catch (SecurityException restricted) {
            return Segments.divide(body, Desk::shortLength).size();
        }
    }

    // Binary search in Plan only needs a one-part test. Avoid the protected
    // long-message EMS query for each Japanese prefix on the KYF33.
    private static int singlePartCount(String body) {
        if (body.length() > 70) {
            int end = Character.isHighSurrogate(body.charAt(69)) ? 69 : 70;
            if (shortLength(body.substring(0, end)) < 0) return 2;
        }
        return length(body);
    }

    private static int shortLength(String shortText) {
        int[] size = SmsMessage.calculateLength(shortText, false);
        if (size == null || size.length < 4) throw new IllegalArgumentException();
        return size[3] == SmsMessage.ENCODING_7BIT ? size[1] : -1;
    }

    static ArrayList<String> divide(String body) {
        try {
            return SmsManager.getDefault().divideMessage(body);
        } catch (SecurityException restricted) {
            return Segments.divide(body, Desk::shortLength);
        }
    }
    static Plan plan(Context c, String number, String body) {
        return new Plan(number, body, tariff(c, false), tariff(c, true),
                Desk::singlePartCount, Desk::divide);
    }
    static String money(Context c, long fee) {
        return c.getString(R.string.yen, Plan.yen(fee));
    }
    static String date(Context c, int format, long when) {
        SimpleDateFormat f = new SimpleDateFormat(c.getString(format), Locale.getDefault());
        f.setTimeZone(Ledger.JAPAN);
        return f.format(new Date(when));
    }
    static void toast(Context c, int res) { toast(c, c.getString(res)); }
    static void toast(Context c, String s) {
        UI.post(() -> Toast.makeText(c.getApplicationContext(), s, Toast.LENGTH_LONG).show());
    }
}
