package com.github.biphqq3j.gara_sms;

import android.content.Context;
import android.database.ContentObserver;
import android.provider.Telephony;
import java.util.List;
import com.github.biphqq3j.gara_sms.core.Letter;

/** Observe the shared SMS database only while this screen is active. */
abstract class HistoryActivity extends Screen {
    private final Runnable refresh = this::load;
    private final ContentObserver observer = new ContentObserver(Desk.UI) {
        @Override public void onChange(boolean selfChange) {
            if (!resumed) return;
            Desk.UI.removeCallbacks(refresh);
            Desk.UI.postDelayed(refresh, 120);
        }
    };
    private int version;
    private boolean resumed, watching;

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (!Radio.PREVIEW && Radio.ready(this)) {
            try {
                getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer);
                watching = true;
            } catch (SecurityException ignored) { /* Refresh on the next resume. */ }
        }
        load();
    }
    @Override protected void onPause() {
        resumed = false;
        version++;
        Desk.UI.removeCallbacks(refresh);
        if (watching) getContentResolver().unregisterContentObserver(observer);
        watching = false;
        super.onPause();
    }

    void load() {
        int task = ++version;
        if (!Radio.ready(this)) { unavailable(false); return; }
        Context app = getApplicationContext();
        Desk.IO.execute(() -> {
            try {
                List<Letter> rows = Radio.read(app);
                Runnable render = prepare(rows);
                Desk.UI.post(() -> {
                    if (resumed && task == version && !isFinishing()) render.run();
                });
            } catch (RuntimeException ex) {
                Desk.UI.post(() -> { if (resumed && task == version) unavailable(true); });
            }
        });
    }

    abstract Runnable prepare(List<Letter> rows);
    abstract void unavailable(boolean error);
}
