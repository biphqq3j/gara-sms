package com.github.biphqq3j.gara_sms;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.provider.Telephony.Sms;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import com.github.biphqq3j.gara_sms.core.Letter;
import com.github.biphqq3j.gara_sms.core.Plan;

/** SMS provider owns normal messages. Keep only tariff/part metadata and emergency inbox rows locally. */
final class Archive extends SQLiteOpenHelper {
    private static Archive instance;
    static synchronized Archive get(Context c) {
        if (instance == null) instance = new Archive(c.getApplicationContext());
        return instance;
    }

    private final Context context;
    private static final String[] COLUMNS = { Sms._ID, Sms.DATE, Sms.ADDRESS, Sms.BODY, Sms.TYPE, Sms.STATUS, Sms.READ };

    private Archive(Context c) {
        super(c, "desk.db", null, 1);
        context = c;
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rates (sms INTEGER PRIMARY KEY, date INTEGER, fee INTEGER, part INTEGER, parts INTEGER)");
        db.execSQL("CREATE TABLE backup (_id INTEGER PRIMARY KEY, date INTEGER, address TEXT, body TEXT, type INTEGER, status INTEGER, read INTEGER)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing database migration");
    }

    private static ContentValues values(String address, String body, long date, int type) {
        ContentValues v = new ContentValues();
        v.put(Sms.ADDRESS, address);
        v.put(Sms.BODY, body);
        v.put(Sms.DATE, date);
        v.put(Sms.TYPE, type);
        v.put(Sms.STATUS, type == Letter.IN ? Letter.NONE : Letter.WAITING);
        v.put(Sms.READ, type == Letter.IN ? 0 : 1);
        return v;
    }

    boolean receive(String address, String body, long sentAt, String serviceCenter) {
        ContentValues v = values(address, body, System.currentTimeMillis(), Letter.IN);
        try {
            ContentValues sms = new ContentValues(v);
            sms.put(Sms.DATE_SENT, sentAt);
            sms.put(Sms.SERVICE_CENTER, serviceCenter);
            sms.put(Sms.SEEN, 0);
            Uri uri = context.getContentResolver().insert(Sms.Inbox.CONTENT_URI, sms);
            if (uri != null && ContentUris.parseId(uri) > 0) return true;
        } catch (RuntimeException ignored) { /* Preserve a readable copy if the OEM provider fails. */ }
        getWritableDatabase().insertOrThrow("backup", null, v);
        context.getContentResolver().notifyChange(Sms.CONTENT_URI, null);
        return false;
    }

    long queue(Plan plan, int index, long time) {
        ContentValues v = values(plan.address, plan.parts.get(index), time, Letter.SENDING);
        v.put(Sms.SEEN, 1);
        Uri uri = context.getContentResolver().insert(Sms.Outbox.CONTENT_URI, v);
        if (uri == null || ContentUris.parseId(uri) <= 0) throw new IllegalStateException();
        long id = ContentUris.parseId(uri);
        ContentValues meta = new ContentValues();
        meta.put("sms", id);
        meta.put("date", time);
        meta.put("fee", plan.fee(index));
        meta.put("part", index + 1);
        meta.put("parts", plan.parts.size());
        try {
            if (getWritableDatabase().replaceOrThrow("rates", null, meta) < 0) throw new IllegalStateException();
        } catch (RuntimeException e) {
            sent(id, time, false);
            throw e;
        }
        return id;
    }

    // Include the timestamp to protect against stale callbacks after a provider reset.
    void sent(long id, long time, boolean ok) {
        ContentValues v = new ContentValues();
        v.put(Sms.TYPE, ok ? Letter.SENT : Letter.FAILED);
        if (!ok) v.put(Sms.STATUS, Letter.UNDELIVERED);
        context.getContentResolver().update(ContentUris.withAppendedId(Sms.CONTENT_URI, id), v,
                "date=? AND type=4", new String[]{Long.toString(time)});
    }

    void delivered(long id, long time, int status) {
        ContentValues v = new ContentValues();
        v.put(Sms.STATUS, status);
        context.getContentResolver().update(ContentUris.withAppendedId(Sms.CONTENT_URI, id), v,
                "date=? AND type IN (2,4) AND status IN (-1,32)", new String[]{Long.toString(time)});
    }

    List<Letter> read() {
        List<Letter> history = new ArrayList<>();
        HashMap<Long, Letter> sent = new HashMap<>();
        try (Cursor rows = context.getContentResolver().query(Sms.CONTENT_URI, COLUMNS,
                "type IN (1,2,4,5,6)", null, "date ASC, _id ASC")) {
            if (rows == null) throw new IllegalStateException();
            while (rows.moveToNext()) {
                Letter msg = from(rows, false);
                history.add(msg);
                if (!msg.incoming()) sent.put(msg.id, msg);
            }
        }
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor meta = db.rawQuery("SELECT sms,date,fee,part,parts FROM rates", null)) {
            while (meta.moveToNext()) {
                Letter msg = sent.get(meta.getLong(0));
                if (msg == null || msg.time != meta.getLong(1)) continue;
                msg.fee = meta.getInt(2);
                msg.part = meta.getInt(3);
                msg.parts = meta.getInt(4);
            }
        }
        try (Cursor rows = db.query("backup", COLUMNS, null, null, null, null, null)) {
            if (rows.getCount() > 0) {
                while (rows.moveToNext()) history.add(from(rows, true));
                Collections.sort(history, (a, b) -> Long.compare(a.time, b.time));
            }
        }
        return history;
    }

    private static Letter from(Cursor row, boolean backup) {
        return new Letter(row.getLong(0) * (backup ? -1 : 1), row.getLong(1),
                row.getString(2), row.getString(3), row.getInt(4), row.isNull(5) ? Letter.NONE : row.getInt(5),
                row.getInt(4) == Letter.IN && row.getInt(6) == 0);
    }

    void markRead(List<Letter> conversation) {
        ContentValues v = new ContentValues();
        v.put(Sms.READ, 1);
        ContentValues system = new ContentValues(v);
        system.put(Sms.SEEN, 1);
        for (Letter msg : conversation) {
            if (!msg.unread) continue;
            if (msg.id < 0) {
                getWritableDatabase().update("backup", v, "_id=?", new String[]{Long.toString(-msg.id)});
            } else {
                context.getContentResolver().update(ContentUris.withAppendedId(Sms.CONTENT_URI, msg.id),
                        system, "read=0 AND type=1", null);
            }
        }
    }
}
