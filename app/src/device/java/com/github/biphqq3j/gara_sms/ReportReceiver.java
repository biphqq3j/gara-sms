package com.github.biphqq3j.gara_sms;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.telephony.SmsMessage;
import android.telephony.TelephonyManager;

import java.util.List;
import com.github.biphqq3j.gara_sms.core.Letter;

public final class ReportReceiver extends BroadcastReceiver {
    static final String SENT = "com.github.biphqq3j.gara_sms.SENT";
    static final String DELIVERY = "com.github.biphqq3j.gara_sms.DELIVERY";

    @Override public void onReceive(Context c, Intent i) {
        if (i.getData() == null || (!DELIVERY.equals(i.getAction()) && !SENT.equals(i.getAction()))) return;
        List<String> path = i.getData().getPathSegments();
        long id = Long.parseLong(path.get(0)), time = Long.parseLong(path.get(1));
        boolean ok = getResultCode() == Activity.RESULT_OK;
        PendingResult pending = goAsync();
        Desk.IO.execute(() -> {
            try {
                Archive store = Archive.get(c);
                if (SENT.equals(i.getAction())) {
                    store.sent(id, time, ok);
                    if (!ok) Alerts.notice(c, R.string.failed_notice);
                } else {
                    // The status report PDU carries delivery status. The sent result is independent.
                    int result = decode(c, i);
                    store.delivered(id, time, result);
                    if (result == Letter.UNDELIVERED) Alerts.notice(c, R.string.not_delivered);
                }
            } catch (RuntimeException e) { Desk.toast(c, R.string.report_error); }
            finally { pending.finish(); }
        });
    }

    private static int decode(Context c, Intent i) {
        byte[] pdu = i.getByteArrayExtra("pdu");
        if (pdu == null) return Letter.NONE;
        String format = i.getStringExtra("format");
        SmsMessage report = Build.VERSION.SDK_INT >= 23 && format != null
                ? SmsMessage.createFromPdu(pdu, format) : SmsMessage.createFromPdu(pdu);
        if (report == null || !report.isStatusReportMessage()) return Letter.NONE;
        boolean cdma = "3gpp2".equals(format);
        if (format == null) {
            TelephonyManager tm = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            cdma = tm != null && tm.getPhoneType() == TelephonyManager.PHONE_TYPE_CDMA;
        }
        return Letter.receipt(report.getStatus(), cdma);
    }
}
