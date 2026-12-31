package com.github.biphqq3j.gara_sms;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;

/** KYF33 maps the four buttons around the D-pad to Android F1–F4.
 * The bottom customizable keys are separate and remain under system control. */
final class CornerKeys {
    static final int LEFT_TOP = 0, RIGHT_TOP = 1, LEFT_BOTTOM = 2, RIGHT_BOTTOM = 3;
    private static final String SLOT = "corner_";
    private static final int[] DEFAULTS = {
            KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4
    };

    static int position(Context context, int code) {
        if (code == KeyEvent.KEYCODE_SOFT_LEFT) return LEFT_TOP;
        if (code == KeyEvent.KEYCODE_SOFT_RIGHT) return RIGHT_TOP;
        if (code < KeyEvent.KEYCODE_F1 || code > KeyEvent.KEYCODE_F4) return -1;
        SharedPreferences prefs = Desk.prefs(context);
        for (int i = 0; i < DEFAULTS.length; i++)
            if (prefs.getInt(SLOT + i, DEFAULTS[i]) == code) return i;
        return -1;
    }

    static void calibrate(Screen screen) {
        String[] positions = screen.getResources().getStringArray(R.array.corners);
        int[] codes = new int[DEFAULTS.length];
        AlertDialog dialog = new AlertDialog.Builder(screen).setTitle(R.string.calibrate)
                .setMessage(screen.getString(R.string.press_corner, positions[0]))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.reset_keys, (d, b) -> {
                    SharedPreferences.Editor editor = Desk.prefs(screen).edit();
                    for (int i = 0; i < DEFAULTS.length; i++) editor.remove(SLOT + i);
                    editor.apply();
                    Desk.toast(screen, R.string.keys_done);
                }).create();
        dialog.setOnKeyListener((d, code, event) -> {
            if (code < KeyEvent.KEYCODE_F1 || code > KeyEvent.KEYCODE_F4) return false;
            if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0) return true;
            int next = 0;
            while (next < codes.length && codes[next] != 0) {
                if (code == codes[next]) { Desk.toast(screen, R.string.keys_duplicate); return true; }
                next++;
            }
            if (next == codes.length) return true;
            codes[next++] = code;
            if (next < codes.length) {
                dialog.setMessage(screen.getString(R.string.press_corner, positions[next]));
            } else {
                SharedPreferences.Editor editor = Desk.prefs(screen).edit();
                for (int i = 0; i < codes.length; i++) editor.putInt(SLOT + i, codes[i]);
                editor.apply();
                dialog.dismiss();
                Desk.toast(screen, R.string.keys_done);
            }
            return true;
        });
        dialog.show();
    }
}
