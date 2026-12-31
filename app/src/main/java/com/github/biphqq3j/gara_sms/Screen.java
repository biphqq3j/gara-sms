package com.github.biphqq3j.gara_sms;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.widget.TextView;
import android.view.KeyEvent;
import android.view.View;
import com.github.biphqq3j.gara_sms.core.Letter;

abstract class Screen extends Activity {
    private int[] cornerActions;

    void corners(int leftTop, int rightTop, int leftBottom, int rightBottom) {
        cornerActions = new int[]{leftTop, rightTop, leftBottom, rightBottom};
        int[] icons = {R.drawable.telegraph_key, R.drawable.message_form, R.drawable.courier, R.drawable.wires};
        for (int i = 0; i < cornerActions.length; i++) {
            TextView key = findViewById(cornerActions[i]);
            GradientDrawable paper = new GradientDrawable();
            paper.setColor(color(R.color.paper));
            paper.setCornerRadius(dp(3));
            Drawable icon = new LayerDrawable(new Drawable[]{paper,
                    new InsetDrawable(getDrawable(icons[i]), dp(1))});
            icon.setBounds(0, 0, dp(25), dp(25));
            key.setCompoundDrawables(icon, null, null, null);
            key.setPadding(dp(14), dp(4), dp(30), dp(4));
        }
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (cornerActions != null) {
            int slot = CornerKeys.position(this, code);
            if (slot != -1) {
                if (event.getRepeatCount() == 0) findViewById(cornerActions[slot]).performClick();
                return true;
            }
        }
        return super.onKeyDown(code, event);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) return;
        refreshGuide();
    }

    void refreshGuide() {
        String[] labels = {"", "", "", ""};
        if (cornerActions != null) {
            for (int i = 0; i < labels.length; i++) {
                TextView key = findViewById(cornerActions[i]);
                labels[i] = key.getText().toString();
            }
        } else if (this instanceof ComposeActivity) {
            labels = new String[]{getString(R.string.key_contacts), getString(R.string.key_review),
                    getString(R.string.address), getString(R.string.body)};
        }
        boolean integrated = NativeKeys.show(getWindow(), getString(R.string.select), labels);
        if (cornerActions != null) {
            if (integrated && getCurrentFocus() != null && isCorner(getCurrentFocus().getId())) {
                View list = findViewById(R.id.list);
                if (list.isShown()) list.requestFocus();
            }
            // Keep the button actions callable by F1–F4 while reclaiming both rows.
            for (int i : new int[]{0, 2}) {
                View row = (View) findViewById(cornerActions[i]).getParent();
                row.setVisibility(integrated ? View.GONE : View.VISIBLE);
            }
        }
    }

    private boolean isCorner(int id) {
        for (int item : cornerActions) if (item == id) return true;
        return false;
    }

    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    int color(int id) { return getResources().getColor(id); }
    void header(int layout, int title) {
        setContentView(layout);
        ((TextView) findViewById(R.id.title)).setText(title);
        if (Radio.PREVIEW) ((TextView) findViewById(R.id.seal)).setText(R.string.sample);
    }
    void button(int id, Runnable action) {
        findViewById(id).setOnClickListener(v -> action.run());
    }
    void show(int title, String info) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(info)
                .setPositiveButton(android.R.string.ok, null).show();
    }
    void requireSetup() {
        new AlertDialog.Builder(this).setTitle(R.string.setup_title).setMessage(R.string.setup_note)
                .setPositiveButton(R.string.setup_action, (d, b) -> Radio.choose(this))
                .setNegativeButton(android.R.string.cancel, null).show();
    }
    void compose(String address) {
        startActivity(new Intent(this, ComposeActivity.class).putExtra(Desk.ADDRESS, address));
    }
    String address(String key) { return key.isEmpty() ? getString(R.string.unknown) : key; }
    int status(Letter m) {
        if (m.incoming()) return R.string.incoming;
        if (m.type == Letter.FAILED) return R.string.failed;
        if (m.type != Letter.SENT) return R.string.pending;
        if (m.report == Letter.DELIVERED) return R.string.delivered;
        if (m.report == Letter.UNDELIVERED) return R.string.not_delivered;
        if (m.report == Letter.WAITING) return R.string.waiting;
        return R.string.sent;
    }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        if (Build.VERSION.SDK_INT >= 23) super.onRequestPermissionsResult(code, permissions, grants);
        if (code == 102 && !Radio.ready(this)) Desk.toast(this, R.string.permission_hint);
    }
}
