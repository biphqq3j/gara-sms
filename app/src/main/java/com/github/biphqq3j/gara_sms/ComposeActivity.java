package com.github.biphqq3j.gara_sms;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.github.biphqq3j.gara_sms.core.Plan;

public final class ComposeActivity extends Screen {
    private static final int PICK_CONTACT = 301;
    private EditText number, body;
    private TextView estimate, hint;
    private boolean submitted;
    // Keep telephony queries off both the input thread and the inbox/report queue.
    private static final ExecutorService QUOTES = Executors.newSingleThreadExecutor();
    private final Runnable update = () -> calculate(false);
    private Future<?> task;
    private int revision;
    private Plan quoted;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        header(R.layout.compose, R.string.compose);
        number = findViewById(R.id.number);
        body = findViewById(R.id.body);
        estimate = findViewById(R.id.estimate);
        hint = findViewById(R.id.composeHint);
        if (state == null) {
            number.requestFocus();
            loadDraft(getIntent());
        }
        button(R.id.contact, this::pickContact);
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable e) {
                invalidateQuote();
                estimate.setText(R.string.calculating);
                hint.setText(R.string.blank);
                Desk.UI.postDelayed(update, 150);
            }
        };
        number.addTextChangedListener(watcher);
        body.addTextChangedListener(watcher);
        advanceOnCenter(number, body);
        advanceOnCenter(body, findViewById(R.id.review));
        button(R.id.review, this::review);
        findViewById(R.id.review).setOnFocusChangeListener((view, focused) -> {
            if (focused) {
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(view.getWindowToken(), 0);
                view.post(() -> hint.requestRectangleOnScreen(
                        new android.graphics.Rect(0, 0, hint.getWidth(), hint.getHeight())));
            }
        });
    }
    @Override public boolean onKeyDown(int code, KeyEvent event) {
        // Let the IME handle conversion keys before applying composition shortcuts.
        int slot = CornerKeys.position(this, code);
        if (slot < 0) return super.onKeyDown(code, event);
        if (event.getRepeatCount() == 0) {
            switch (slot) {
                case CornerKeys.LEFT_TOP: pickContact(); break;
                case CornerKeys.RIGHT_TOP: review(); break;
                case CornerKeys.LEFT_BOTTOM: number.requestFocus(); break;
                case CornerKeys.RIGHT_BOTTOM: body.requestFocus(); break;
            }
        }
        return true;
    }
    private void pickContact() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), PICK_CONTACT);
        } catch (RuntimeException unavailable) { Desk.toast(this, R.string.contact_error); }
    }

    // Read only the row selected in the system picker. No address book permission.
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK_CONTACT || result != RESULT_OK || data == null || data.getData() == null) return;
        try (Cursor cursor = getContentResolver().query(data.getData(), new String[]{Phone.NUMBER}, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) { Desk.toast(this, R.string.contact_error); return; }
            String address = Plan.destination(cursor.getString(0));
            if (address == null) { Desk.toast(this, R.string.bad_address); return; }
            number.setText(address);
            body.requestFocus();
        } catch (RuntimeException unavailable) { Desk.toast(this, R.string.contact_error); }
    }
    private void loadDraft(Intent intent) {
        String recipient = intent.getStringExtra(Desk.ADDRESS);
        String text = intent.getStringExtra("sms_body");
        if (text == null) text = intent.getStringExtra(Intent.EXTRA_TEXT);
        Uri uri = intent.getData();
        if (uri != null && Intent.ACTION_SENDTO.equals(intent.getAction())) {
            String[] parts = uri.getEncodedSchemeSpecificPart().split("[?]", 2);
            recipient = Uri.decode(parts[0]);
            if (text == null && parts.length == 2) {
                for (String pair : parts[1].split("&"))
                    if (pair.startsWith("body=")) text = Uri.decode(pair.substring(5));
            }
            if ("mms".equals(uri.getScheme()) || "mmsto".equals(uri.getScheme()))
                Desk.toast(this, R.string.mms_warning);
        }
        if (recipient != null && !recipient.isEmpty()) {
            String normalized = Plan.destination(recipient);
            if (normalized != null) {
                number.setText(normalized);
                body.requestFocus();
            } else Desk.toast(this, R.string.bad_address);
        }
        if (text != null) {
            body.setText(text);
            body.setSelection(body.length());
        }
    }
    private void advanceOnCenter(EditText field, View next) {
        field.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_DPAD_CENTER &&
                    (field != number || code != KeyEvent.KEYCODE_ENTER)) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) next.requestFocus();
            return true;
        });
    }
    @Override protected void onResume() { super.onResume(); calculate(false); }
    @Override protected void onPause() { invalidateQuote(); super.onPause(); }

    private void invalidateQuote() {
        revision++;
        Desk.UI.removeCallbacks(update);
        if (task != null) task.cancel(false);
        quoted = null;
    }
    private void calculate(boolean reviewing) {
        invalidateQuote();
        int version = revision;
        String destination = number.getText().toString(), text = body.getText().toString();
        Context app = getApplicationContext();
        task = QUOTES.submit(() -> {
            try {
                Plan plan = Desk.plan(app, destination, text);
                Desk.UI.post(() -> {
                    if (version != revision || isFinishing()) return;
                    quoted = plan;
                    estimate(plan);
                    if (reviewing) review();
                });
            } catch (RuntimeException e) {
                Desk.UI.post(() -> {
                    if (version != revision || isFinishing()) return;
                    estimate.setText(R.string.encoding_error);
                    hint.setText(R.string.blank);
                    if (reviewing) Desk.toast(this, R.string.encoding_error);
                });
            }
        });
    }
    private void estimate(Plan p) {
        String amount = p.address == null ? getString(R.string.dash) : Desk.money(this, p.total());
        estimate.setText(getString(R.string.estimate, p.parts.size(), amount));
        hint.setText(p.separateCount <= 1 ? getString(R.string.key_hint)
                : p.address == null ? getString(R.string.need_address) : comparison(p));
    }

    private String comparison(Plan plan) {
        if (plan.joinedCount == 0) return getString(R.string.individual_only);
        return getString(R.string.compare_prices,
                getString(plan.joined ? R.string.joined : R.string.individual),
                plan.joinedCount, Desk.money(this, plan.joinedCost()),
                plan.separateCount, Desk.money(this, plan.separateCost()));
    }

    private void review() {
        if (submitted) return;
        if (!Radio.ready(this)) { requireSetup(); return; }
        Plan plan = quoted;
        if (plan == null) { calculate(true); return; }
        if (plan.address == null) {
            number.requestFocus();
            number.setError(getString(R.string.bad_address));
            return;
        }
        if (body.getText().toString().trim().isEmpty()) {
            body.requestFocus();
            body.setError(getString(R.string.empty_body));
            return;
        }

        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(body.getWindowToken(), 0);
        boolean foreign = Plan.international(plan.address);
        StringBuilder details = new StringBuilder(getString(R.string.summary, plan.address,
                getString(foreign ? R.string.overseas : R.string.domestic),
                plan.parts.size(), Desk.money(this, plan.total())));
        if (plan.separateCount > 1) {
            details.append("\n").append(comparison(plan)).append("\n")
                    .append(getString(plan.joined ? R.string.join_note : R.string.split_note));
        }
        if (Radio.PREVIEW) details.append("\n").append(getString(R.string.preview_hint));
        for (int i = 0; i < plan.parts.size(); i++) {
            details.append(getString(R.string.part_preview, i+1, plan.parts.size(), plan.parts.get(i)));
        }

        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(R.string.review)
                .setMessage(details.toString()).setNegativeButton(R.string.edit, null);
        if (!Radio.PREVIEW) dialog.setPositiveButton(R.string.send, (d, b) -> submit(plan));
        AlertDialog shown = dialog.show();
        View back = shown.getButton(AlertDialog.BUTTON_NEGATIVE);
        back.setBackgroundResource(R.drawable.row);
        back.requestFocus();
        back.post(back::requestFocus);
        if (!Radio.PREVIEW) {
            View send = shown.getButton(AlertDialog.BUTTON_POSITIVE);
            send.setFilterTouchesWhenObscured(true);
            send.setBackgroundResource(R.drawable.row);
        }
    }

    private void submit(Plan confirmed) {
        if (submitted || isFinishing() || Radio.PREVIEW) return;
        submitted = true;
        findViewById(R.id.review).setEnabled(false);
        Context app = getApplicationContext();
        Desk.IO.execute(() -> {
            boolean ok;
            try { ok = Radio.dispatch(app, confirmed); }
            catch (RuntimeException e) { ok = false; }
            if (!ok) Desk.toast(app, R.string.send_error);
        });
        startActivity(new Intent(this, ChatActivity.class).putExtra(Desk.ADDRESS, Plan.key(confirmed.address))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }
}
