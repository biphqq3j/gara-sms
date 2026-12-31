package com.github.biphqq3j.gara_sms;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony.Sms;
import android.telephony.SmsMessage;

public final class InboxReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Sms.Intents.SMS_DELIVER_ACTION.equals(i.getAction())) return;
        SmsMessage[] messages = Sms.Intents.getMessagesFromIntent(i);
        if (messages == null || messages.length == 0 || messages[0] == null) return;
        SmsMessage first = messages[0];
        StringBuilder body = new StringBuilder();
        for (SmsMessage part : messages) {
            if (part != null && part.getMessageBody() != null) body.append(part.getMessageBody());
        }
        String sender = first.getOriginatingAddress() == null ? "" : first.getOriginatingAddress();
        PendingResult pending = goAsync();
        Desk.IO.execute(() -> {
            try {
                boolean saved = Archive.get(c).receive(sender, body.toString(), first.getTimestampMillis(),
                        first.getServiceCenterAddress());
                Alerts.incoming(c, sender, saved);
            } catch (RuntimeException e) {
                Alerts.notice(c, R.string.storage_error);
            } finally { pending.finish(); }
        });
    }
}
