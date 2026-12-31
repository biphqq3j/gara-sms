package com.github.biphqq3j.gara_sms;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;

public final class MmsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION.equals(i.getAction()))
            Alerts.notice(c, R.string.mms_warning);
    }
}
