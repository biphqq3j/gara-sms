package com.github.biphqq3j.gara_sms;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import com.github.biphqq3j.gara_sms.core.Plan;

final class Alerts {
    static void incoming(Context c, String address, boolean saved) {
        String key = Plan.key(address);
        Intent chat = new Intent(c, ChatActivity.class).putExtra(Desk.ADDRESS, key)
                .setData(new Uri.Builder().scheme("tsubame").authority("chat").appendPath(key).build());
        post(c, key, saved ? R.string.new_mail : R.string.backup_mail, chat);
    }

    static void notice(Context c, int text) { post(c, null, text, new Intent(c, MainActivity.class)); }
    static void draft(Context c, Intent draft) { post(c, "draft", R.string.draft_notice, draft); }

    private static void post(Context c, String tag, int text, Intent target) {
        SharedPreferences prefs = Desk.prefs(c);
        if (!prefs.getBoolean(Desk.NOTIFY, true) && text == R.string.new_mail) return;
        NotificationManager manager = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        boolean vibrate = prefs.getBoolean(Desk.VIBRATE, true);
        String tone = Tones.current(c);
        Uri sound = tone.isEmpty() ? null : Uri.parse(tone);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open = PendingIntent.getActivity(c, text, target, flags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            String id = "mail_" + tone.hashCode() + "_" + vibrate;
            NotificationChannel channel = new NotificationChannel(id, c.getString(R.string.notifications),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.enableLights(true);
            channel.enableVibration(vibrate);
            channel.setSound(sound, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
            manager.createNotificationChannel(channel);
            b = new Notification.Builder(c, id);
        } else {
            b = new Notification.Builder(c).setDefaults(Notification.DEFAULT_LIGHTS |
                    (vibrate ? Notification.DEFAULT_VIBRATE : 0));
            if (sound != null) b.setSound(sound);
        }
        Notification n = b.setSmallIcon(R.drawable.envelope).setColor(0xff174646)
                .setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentTitle(c.getString(R.string.app_name)).setContentText(c.getString(text))
                .setTicker(c.getString(text)).setContentIntent(open).setAutoCancel(true).build();
        try { manager.notify(tag, text, n); }
        catch (SecurityException denied) { Desk.toast(c, text); }
    }
}
