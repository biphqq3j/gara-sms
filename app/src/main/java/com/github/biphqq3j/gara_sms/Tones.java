package com.github.biphqq3j.gara_sms;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore.Audio.Media;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/** Stable resource names keep sound preferences valid across APK updates. */
final class Tones {
    static final String DEFAULT = Settings.System.DEFAULT_NOTIFICATION_URI.toString();
    static final class Tone {
        final String uri, name;
        Tone(String uri, String name) { this.uri = uri; this.name = name; }
    }

    static String current(Context c) {
        return Desk.prefs(c).getString(Desk.SOUND, DEFAULT);
    }

    private static Tone resource(Context c, int id, int name) {
        String path = "android.resource://" + c.getPackageName() + "/raw/" +
                c.getResources().getResourceEntryName(id);
        return new Tone(path, c.getString(name));
    }

    private static List<Tone> bundled(Context c) {
        List<Tone> list = new ArrayList<>();
        list.add(new Tone(DEFAULT, c.getString(R.string.standard)));
        list.add(new Tone("", c.getString(R.string.silent)));
        list.add(resource(c, R.raw.telegraph, R.string.telegraph));
        list.add(resource(c, R.raw.doorbell, R.string.doorbell));
        list.add(resource(c, R.raw.knock, R.string.knock));
        return list;
    }

    static String selectedName(Context c) {
        String saved = current(c);
        for (Tone tone : bundled(c)) if (tone.uri.equals(saved)) return tone.name;
        return Desk.prefs(c).getString("soundName", c.getString(R.string.standard));
    }

    static List<Tone> choices(Context c) {
        List<Tone> list = bundled(c);
        // Android 5.1 on the KYF33 may reject RingtoneManager's merged internal/external
        // query. Read the internal notification collection independently, by column name.
        try (Cursor rows = c.getContentResolver().query(Media.INTERNAL_CONTENT_URI,
                new String[]{Media._ID, Media.TITLE}, Media.IS_NOTIFICATION + "=1", null,
                Media.TITLE + " ASC")) {
            if (rows == null) return list;
            int id = rows.getColumnIndexOrThrow(Media._ID);
            int title = rows.getColumnIndexOrThrow(Media.TITLE);
            while (rows.moveToNext()) {
                if (rows.isNull(id) || rows.isNull(title)) continue;
                Uri uri = ContentUris.withAppendedId(Media.INTERNAL_CONTENT_URI, rows.getLong(id));
                list.add(new Tone(uri.toString(), rows.getString(title)));
            }
        } catch (RuntimeException unavailable) {
            // System media can be unavailable during startup. Built-ins are always usable.
        }
        return list;
    }
}
