package com.github.biphqq3j.gara_sms;

import android.app.AlertDialog;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.KeyEvent;
import android.widget.ListView;

import java.io.IOException;
import java.util.List;

/** The checked row is committed only when the user saves it. */
final class TonePicker {
    private final Screen screen;
    private final Runnable onSaved;
    private MediaPlayer player;
    private AlertDialog dialog;

    TonePicker(Screen screen, Runnable onSaved) {
        this.screen = screen;
        this.onSaved = onSaved;
    }

    void open() {
        if (dialog != null && dialog.isShowing()) return;
        List<Tones.Tone> tones = Tones.choices(screen);
        String[] names = new String[tones.size()];
        String saved = Tones.current(screen);
        int selected = -1;
        for (int i = 0; i < tones.size(); i++) {
            names[i] = tones.get(i).name;
            if (tones.get(i).uri.equals(saved)) selected = i;
        }
        AlertDialog picker = new AlertDialog.Builder(screen).setTitle(R.string.choose_tone)
                .setSingleChoiceItems(names, selected, (d, pos) -> stop())
                .setNeutralButton(R.string.audition, null)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null).create();
        dialog = picker;
        picker.setOnDismissListener(d -> { stop(); dialog = null; });
        picker.show();
        NativeKeys.show(picker.getWindow(), screen.getString(R.string.select),
                new String[]{screen.getString(R.string.audition),screen.getString(R.string.save),"",""});
        ListView list = picker.getListView();
        list.requestFocus();
        list.setSelection(Math.max(selected, 0));
        picker.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            int i = list.getCheckedItemPosition();
            if (i >= 0) preview(tones.get(i));
            else Desk.toast(screen, R.string.select_sound);
        });
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int i = list.getCheckedItemPosition();
            if (i < 0) { Desk.toast(screen, R.string.select_sound); return; }
            Tones.Tone tone = tones.get(i);
            Desk.prefs(screen).edit().putString(Desk.SOUND, tone.uri)
                    .putString("soundName", tone.name).apply();
            onSaved.run();
            picker.dismiss();
        });
        picker.setOnKeyListener((d, code, event) -> {
            int key = CornerKeys.position(screen, code);
            if (key != CornerKeys.LEFT_TOP && key != CornerKeys.RIGHT_TOP) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                int i = list.getSelectedItemPosition();
                if (list.hasFocus() && i >= 0) list.setItemChecked(i, true);
                picker.getButton(key == CornerKeys.LEFT_TOP ? AlertDialog.BUTTON_NEUTRAL
                        : AlertDialog.BUTTON_POSITIVE).performClick();
            }
            return true;
        });
    }

    private void preview(Tones.Tone tone) {
        stop();
        if (tone.uri.isEmpty()) { Desk.toast(screen, R.string.silent); return; }
        MediaPlayer sound = new MediaPlayer();
        player = sound;
        try {
            sound.setAudioStreamType(AudioManager.STREAM_NOTIFICATION);
            sound.setDataSource(screen, Uri.parse(tone.uri));
            sound.setOnCompletionListener(p -> { if (player == p) stop(); });
            sound.setOnErrorListener((p, what, extra) -> {
                if (player == p) error();
                return true;
            });
            sound.setOnPreparedListener(p -> {
                if (player != p) return;
                try { p.start(); } catch (IllegalStateException e) { error(); }
            });
            sound.prepareAsync();
        } catch (IOException | RuntimeException e) { error(); }
    }

    private void error() {
        stop();
        Desk.toast(screen, R.string.tone_error);
    }

    void stop() {
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
