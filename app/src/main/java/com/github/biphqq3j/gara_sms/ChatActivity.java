package com.github.biphqq3j.gara_sms;

import android.app.NotificationManager;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import com.github.biphqq3j.gara_sms.core.Letter;

public final class ChatActivity extends HistoryActivity {
    private String key;
    private final Messages adapter = new Messages();
    private ListView list;
    private int lastSelection = -1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        header(R.layout.chat, R.string.history);
        key = getIntent().getStringExtra(Desk.ADDRESS);
        if (key == null) key = "";
        TextView title = findViewById(R.id.title);
        title.setText(address(key));
        title.setLetterSpacing(0);
        title.setTextSize(18);
        list = findViewById(R.id.list);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, v, pos, id) -> {
            Letter msg = adapter.getItem(pos);
            String info = getString(R.string.detail, address(msg.address),
                    Desk.date(this, R.string.timestamp, msg.time), label(msg), msg.body);
            if (msg.fee >= 0 && msg.type == Letter.SENT)
                info += getString(R.string.charged, Desk.money(this, msg.fee));
            if (!msg.incoming()) info += getString(R.string.report_note);
            show(R.string.detail_title, info);
        });
        list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                lastSelection = pos;
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        button(R.id.reply, () -> compose(key));
        button(R.id.details, () -> {
            if (adapter.getCount() == 0) return;
            int i = lastSelection >= 0 && lastSelection < adapter.getCount() ? lastSelection : adapter.getCount() - 1;
            list.performItemClick(null, i, adapter.getItemId(i));
        });
        button(R.id.oldest, () -> jump(0));
        button(R.id.newest, () -> jump(adapter.getCount() - 1));
        corners(R.id.reply, R.id.details, R.id.oldest, R.id.newest);
    }
    private void jump(int i) {
        if (i < 0 || i >= adapter.getCount()) return;
        list.requestFocus();
        list.setSelection(i);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_1 || code == KeyEvent.KEYCODE_NUMPAD_1) {
            if (e.getRepeatCount() == 0) compose(key);
            return true;
        }
        return super.onKeyDown(code, e);
    }
    @Override void unavailable(boolean error) {
        Desk.toast(this, error ? R.string.read_error : R.string.setup_title);
        finish();
    }
    @Override Runnable prepare(List<Letter> all) {
        List<Letter> chat = new ArrayList<>();
        for (Letter m : all) if (key.equals(m.key())) chat.add(m);
        return () -> {
            int prev = adapter.getCount();
            boolean atEnd = prev == 0 || list.getLastVisiblePosition() >= prev - 1;
            adapter.rows = chat;
            adapter.notifyDataSetChanged();
            if (atEnd && !chat.isEmpty()) list.setSelection(chat.size() - 1);
            if (prev == 0) {
                View reply = findViewById(R.id.reply);
                (reply.isShown() ? reply : list).requestFocus();
            }
            Context app = getApplicationContext();
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.cancel(key, R.string.new_mail);
            nm.cancel(key, R.string.backup_mail);
            Desk.IO.execute(() -> {
                try { Radio.markRead(app, chat); }
                catch (RuntimeException ignored) { Desk.toast(app, R.string.read_error); }
            });
        };
    }

    private String label(Letter msg) {
        String status = getString(status(msg));
        return msg.parts > 1 ? getString(R.string.part_status, msg.part, msg.parts, status) : status;
    }

    private final class Messages extends BaseAdapter {
        List<Letter> rows = new ArrayList<>();
        public int getCount() { return rows.size(); }
        public Letter getItem(int i) { return rows.get(i); }
        public long getItemId(int i) { return getItem(i).id; }

        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout row = convert == null
                    ? (LinearLayout) getLayoutInflater().inflate(R.layout.letter, parent, false) : (LinearLayout) convert;
            Letter msg = getItem(pos);
            boolean in = msg.incoming();
            row.setGravity(in ? Gravity.START : Gravity.END);
            TextView day = row.findViewById(R.id.date);
            String stamp = Desk.date(ChatActivity.this, R.string.day, msg.time);
            boolean first = pos == 0 || !stamp.equals(Desk.date(ChatActivity.this, R.string.day, getItem(pos-1).time));
            day.setVisibility(first ? View.VISIBLE : View.GONE);
            day.setText(stamp);
            TextView bubble = row.findViewById(R.id.bubble);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(color(in ? R.color.sheet : R.color.jade));
            float r = dp(13), l = in ? 0 : r, h = in ? r : 0;
            shape.setCornerRadii(new float[]{l,l,h,h,r,r,r,r});
            shape.setStroke(dp(1), color(in ? R.color.rule : R.color.ink));
            bubble.setBackground(shape);
            bubble.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels * .82f));
            bubble.setText(msg.body);
            TextView caption = row.findViewById(R.id.status);
            caption.setText(getString(R.string.caption, Desk.date(ChatActivity.this, R.string.time, msg.time), label(msg)));
            caption.setTextColor(color(msg.type == Letter.FAILED || msg.report == Letter.UNDELIVERED
                    ? R.color.stamp : msg.report == Letter.DELIVERED ? R.color.ink : R.color.faded));
            return row;
        }
    }
}
