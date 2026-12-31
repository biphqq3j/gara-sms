package com.github.biphqq3j.gara_sms;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.provider.Telephony;
import android.telephony.SmsManager;

import java.util.List;
import java.util.ArrayList;

import com.github.biphqq3j.gara_sms.core.Letter;
import com.github.biphqq3j.gara_sms.core.Plan;

final class Radio {
    static final boolean PREVIEW = false;
    private static final String[] PERMISSIONS = {Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS};

    static boolean chosen(Context c) {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = c.getSystemService(RoleManager.class);
            return roles != null && roles.isRoleHeld(RoleManager.ROLE_SMS);
        }
        return c.getPackageName().equals(Telephony.Sms.getDefaultSmsPackage(c));
    }
    static boolean ready(Context c) {
        if (!chosen(c)) return false;
        for (String p : PERMISSIONS) {
            if (c.checkCallingOrSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    static void choose(Activity activity) {
        try {
            if (!chosen(activity)) {
                Intent chooser;
                if (Build.VERSION.SDK_INT >= 29) {
                    chooser = activity.getSystemService(RoleManager.class).createRequestRoleIntent(RoleManager.ROLE_SMS);
                } else {
                    chooser = new Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                            .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, activity.getPackageName());
                }
                activity.startActivityForResult(chooser, 101);
            } else if (!ready(activity) && Build.VERSION.SDK_INT >= 23) {
                activity.requestPermissions(PERMISSIONS, 102);
            } else {
                activity.startActivity(new Intent(Build.VERSION.SDK_INT >= 24
                        ? Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS : Settings.ACTION_WIRELESS_SETTINGS));
            }
        } catch (RuntimeException e) { Desk.toast(activity, R.string.manual_default); }
    }

    static List<Letter> read(Context c) { return Archive.get(c).read(); }
    static void markRead(Context c, List<Letter> rows) { Archive.get(c).markRead(rows); }

    /** Only ComposeActivity's final positive button calls this. No retry, queue worker or boot receiver. */
    static boolean dispatch(Context c, Plan plan) {
        if (!ready(c) || plan.address == null || plan.parts.isEmpty()) return false;
        SmsManager manager = SmsManager.getDefault();
        Archive archive = Archive.get(c);
        if (plan.joined) return dispatchJoined(c, plan, manager, archive);
        for (String part : plan.parts) {
            if (Desk.divide(part).size() != 1) return false;
        }
        long when = System.currentTimeMillis();
        for (int i = 0; i < plan.parts.size(); i++) {
            if (!ready(c)) return false;
            long id = archive.queue(plan, i, when);
            try {
                manager.sendTextMessage(plan.address, null, plan.parts.get(i),
                        callback(c, id, when, false), callback(c, id, when, true));
            } catch (RuntimeException e) {
                archive.sent(id, when, false);
                return false;
            }
        }
        return true;
    }

    private static boolean dispatchJoined(Context c, Plan plan, SmsManager manager, Archive archive) {
        StringBuilder original = new StringBuilder();
        for (String part : plan.parts) original.append(part);
        ArrayList<String> pieces = Desk.divide(original.toString());
        // Do not silently change cost or retry via a different transport after confirmation.
        if (!plan.parts.equals(pieces)) return false;
        ArrayList<PendingIntent> sent = new ArrayList<>(), delivered = new ArrayList<>();
        ArrayList<Long> ids = new ArrayList<>();
        long when = System.currentTimeMillis();
        try {
            for (int i = 0; i < pieces.size(); i++) {
                long id = archive.queue(plan, i, when);
                ids.add(id);
                sent.add(callback(c, id, when, false));
                delivered.add(callback(c, id, when, true));
            }
            if (!ready(c)) throw new IllegalStateException();
            manager.sendMultipartTextMessage(plan.address, null, pieces, sent, delivered);
            return true;
        } catch (RuntimeException error) {
            for (long id : ids) {
                try { archive.sent(id, when, false); }
                catch (RuntimeException lostAccess) { /* Role may have been revoked. */ }
            }
            return false;
        }
    }

    private static PendingIntent callback(Context c, long id, long time, boolean delivery) {
        Intent intent = new Intent(c, ReportReceiver.class)
                .setAction(delivery ? ReportReceiver.DELIVERY : ReportReceiver.SENT)
                .setData(Uri.parse("tsubame://report/" + id + "/" + time));
        // The framework adds the delivery PDU to this explicit intent.
        int flags = 0;
        if (delivery && Build.VERSION.SDK_INT >= 31) flags = PendingIntent.FLAG_MUTABLE;
        if (!delivery && Build.VERSION.SDK_INT >= 23) flags = PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, 0, intent, flags);
    }
}
