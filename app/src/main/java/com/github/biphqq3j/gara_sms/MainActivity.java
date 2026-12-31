package com.github.biphqq3j.gara_sms;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.biphqq3j.gara_sms.core.Ledger;
import com.github.biphqq3j.gara_sms.core.Letter;

public final class MainActivity extends HistoryActivity {
    private final Threads adapter = new Threads();
    private ListView list;
    private Ledger ledger;
    private boolean initial = true;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        header(R.layout.main, R.string.title);
        list = findViewById(R.id.list);
        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.empty));
        list.setOnItemClickListener((v, row, index, id) ->
                startActivity(new Intent(this, ChatActivity.class)
                        .putExtra(Desk.ADDRESS, adapter.getItem(index).last.key())));
        button(R.id.cost, this::showLedger);
        button(R.id.write, () -> { if (Radio.ready(this)) compose(""); else requireSetup(); });
        button(R.id.nextUnread, this::nextUnread);
        button(R.id.bill, this::showLedger);
        corners(R.id.write, R.id.settings, R.id.nextUnread, R.id.bill);
        button(R.id.settings, () -> startActivity(new Intent(this, SettingsActivity.class)));
        empty(R.string.loading, R.string.blank, 0, null);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        int id;
        switch (keyCode) {
            case KeyEvent.KEYCODE_1: case KeyEvent.KEYCODE_NUMPAD_1: id = R.id.write; break;
            case KeyEvent.KEYCODE_2: case KeyEvent.KEYCODE_NUMPAD_2: id = R.id.nextUnread; break;
            case KeyEvent.KEYCODE_3: case KeyEvent.KEYCODE_NUMPAD_3: case KeyEvent.KEYCODE_MENU: id = R.id.settings; break;
            case KeyEvent.KEYCODE_0: case KeyEvent.KEYCODE_NUMPAD_0: id = R.id.cost; break;
            default: return super.onKeyDown(keyCode, event);
        }
        if (event.getRepeatCount() == 0) findViewById(id).performClick();
        return true;
    }
    private void nextUnread() {
        if (!Radio.ready(this)) { requireSetup(); return; }
        for (ThreadRow thread : adapter.threads) {
            if (thread.unread) {
                startActivity(new Intent(this, ChatActivity.class).putExtra(Desk.ADDRESS, thread.last.key()));
                return;
            }
        }
        Desk.toast(this, R.string.no_unread);
    }

    private void empty(int title, int hint, int action, Runnable listener) {
        ((TextView) findViewById(R.id.emptyTitle)).setText(title);
        ((TextView) findViewById(R.id.emptyHint)).setText(hint);
        Button setup = findViewById(R.id.setup);
        setup.setVisibility(action == 0 ? View.GONE : View.VISIBLE);
        if (action != 0) {
            setup.setText(action);
            button(R.id.setup, listener);
            setup.post(setup::requestFocus);
        }
    }

    @Override void unavailable(boolean error) {
        ledger = null;
        findViewById(R.id.cost).setFocusable(false);
        adapter.threads.clear();
        adapter.notifyDataSetChanged();
        ((TextView) findViewById(R.id.volume)).setText("");
        ((TextView) findViewById(R.id.total)).setText(R.string.dash);
        ((TextView) findViewById(R.id.unread)).setText("");
        if (error) empty(R.string.read_error, R.string.permission_hint, R.string.refresh, this::load);
        else empty(R.string.setup_title, R.string.setup_note, Radio.chosen(this)
                ? R.string.allow_sms : R.string.setup_action, () -> Radio.choose(this));
    }

    @Override Runnable prepare(List<Letter> history) {
        Ledger month = new Ledger(System.currentTimeMillis(), history,
                Desk.tariff(this, false), Desk.tariff(this, true), Desk::length);
        Map<String, ThreadRow> threads = new LinkedHashMap<>();
        int count = 0;
        for (int i = history.size() - 1; i >= 0; i--) {
            Letter m = history.get(i);
            String k = m.key();
            ThreadRow row = threads.get(k);
            if (row == null) threads.put(k, row = new ThreadRow(m));
            if (m.unread) { row.unread = true; count++; }
        }
        int unread = count;
        return () -> {
            ledger = month;
            findViewById(R.id.cost).setFocusable(true);
            ((TextView) findViewById(R.id.volume)).setText(getString(R.string.volume, ledger.count()));
            ((TextView) findViewById(R.id.total)).setText(Desk.money(this, ledger.total()));
            ((TextView) findViewById(R.id.unread)).setText(getString(R.string.unread, unread));
            adapter.threads = new ArrayList<>(threads.values());
            adapter.notifyDataSetChanged();
            empty(R.string.empty_title, R.string.empty_hint, 0, null);
            if (initial) {
                initial = false;
                View write = findViewById(R.id.write);
                if (threads.isEmpty()) (write.isShown() ? write : findViewById(R.id.cost)).requestFocus();
                else list.requestFocus();
            }
            if (!Radio.PREVIEW && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    && !Desk.prefs(this).getBoolean("asked", false)) {
                Desk.prefs(this).edit().putBoolean("asked", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 103);
            }
        };
    }

    private void showLedger() {
        if (ledger == null) {
            if (!Radio.ready(this)) requireSetup(); else load();
            return;
        }
        show(R.string.ledger, getString(R.string.statement, Desk.date(this, R.string.month, ledger.start),
                ledger.domestic, Desk.money(this, ledger.domesticCost), ledger.overseas,
                Desk.money(this, ledger.overseasCost), Desk.money(this, ledger.total()),
                ledger.estimated, ledger.missing));
    }

    static final class ThreadRow {
        final Letter last;
        boolean unread;
        ThreadRow(Letter last) { this.last = last; }
    }
    private final class Threads extends BaseAdapter {
        List<ThreadRow> threads = new ArrayList<>();
        public int getCount() { return threads.size(); }
        public ThreadRow getItem(int i) { return threads.get(i); }
        public long getItemId(int i) { return getItem(i).last.id; }
        public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = getLayoutInflater().inflate(R.layout.thread, parent, false);
            ThreadRow t = getItem(i);
            Letter m = t.last;
            TextView mark = v.findViewById(R.id.mark);
            int tint = color(t.unread || m.type == Letter.FAILED ? R.color.stamp : R.color.ink);
            GradientDrawable badge = new GradientDrawable();
            badge.setShape(GradientDrawable.OVAL);
            badge.setStroke(dp(1), tint);
            badge.setColor(t.unread ? tint : 0);
            mark.setBackground(badge);
            mark.setTextColor(t.unread ? color(R.color.sheet) : tint);
            mark.setText(t.unread ? R.string.new_stamp : m.type == Letter.FAILED ? R.string.fail_stamp
                    : m.incoming() ? R.string.receive_stamp : R.string.send_stamp);
            ((TextView) v.findViewById(R.id.number)).setText(address(m.key()));
            boolean today = Desk.date(MainActivity.this, R.string.day, m.time).equals(
                    Desk.date(MainActivity.this, R.string.day, System.currentTimeMillis()));
            ((TextView) v.findViewById(R.id.date)).setText(Desk.date(MainActivity.this,
                    today ? R.string.time : R.string.short_day, m.time));
            ((TextView) v.findViewById(R.id.summary)).setText(m.body.replace('\n',' '));
            return v;
        }
    }
}
