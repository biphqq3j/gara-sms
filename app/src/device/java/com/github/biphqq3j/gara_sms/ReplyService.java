package com.github.biphqq3j.gara_sms;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.telephony.TelephonyManager;

/** Route call rejection replies to a draft; the phone app cannot bypass tariff confirmation. */
public final class ReplyService extends Service {
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && TelephonyManager.ACTION_RESPOND_VIA_MESSAGE.equals(intent.getAction())) {
            Intent draft = new Intent(this, ComposeActivity.class).setAction(Intent.ACTION_SENDTO)
                    .setData(intent.getData()).putExtra(Intent.EXTRA_TEXT, intent.getStringExtra(Intent.EXTRA_TEXT));
            Alerts.draft(this, draft);
        }
        stopSelf(startId);
        return START_NOT_STICKY;
    }
}
