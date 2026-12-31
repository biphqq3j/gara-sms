package com.github.biphqq3j.gara_sms;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import com.github.biphqq3j.gara_sms.core.HistoryCsv;
import com.github.biphqq3j.gara_sms.core.Letter;

final class Exporter {
    static final int CREATE = 201;
    private final Screen screen;
    boolean safe = true;

    Exporter(Screen screen) { this.screen = screen; }
    void choose() {
        new AlertDialog.Builder(screen).setTitle(R.string.export_title)
                .setMessage(R.string.export_note)
                .setPositiveButton(R.string.safe, (d, b) -> pick(true))
                .setNeutralButton(R.string.raw, (d, b) -> pick(false))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private String filename() {
        return "tsubame-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".csv";
    }
    private void pick(boolean protect) {
        safe = protect;
        try {
            screen.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv")
                    .putExtra(Intent.EXTRA_TITLE, filename()), CREATE);
        } catch (ActivityNotFoundException unavailable) {
            new AlertDialog.Builder(screen).setTitle(R.string.export_title).setMessage(R.string.fallback_note)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.save, (d, b) -> save(null)).show();
        }
    }
    void save(Uri uri) {
        final Context app = screen.getApplicationContext();
        final boolean protect = safe;
        Desk.IO.execute(() -> {
            try {
                if (!Radio.ready(app)) throw new IOException();
                List<Letter> messages = Radio.read(app);
                File fallback = null;
                if (uri == null) {
                    File dir = app.getExternalFilesDir(null);
                    if (dir == null) throw new IOException();
                    fallback = new File(dir, filename());
                    if (!fallback.createNewFile()) throw new IOException();
                }
                try (OutputStream stream = fallback != null ? new FileOutputStream(fallback)
                            : app.getContentResolver().openOutputStream(uri, "wt");
                     Writer out = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8))) {
                    HistoryCsv.write(out, messages, app.getResources().getStringArray(R.array.headings),
                            app.getString(R.string.incoming), app.getString(R.string.sent), protect);
                }
                if (fallback == null) Desk.toast(app, R.string.export_ok);
                else {
                    String path = fallback.toString();
                    Desk.UI.post(() -> {
                        if (!screen.isDestroyed() && !screen.isFinishing()) screen.show(R.string.export_ok, path);
                        else Desk.toast(app, path);
                    });
                }
            } catch (IOException | RuntimeException e) { Desk.toast(app, R.string.export_error); }
        });
    }
}
