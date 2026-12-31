package com.github.biphqq3j.gara_sms;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class SettingsActivity extends Screen {
    private SharedPreferences prefs;
    private final Exporter exporter = new Exporter(this);
    private final TonePicker tones = new TonePicker(this, this::render);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        header(R.layout.settings, R.string.settings_title);
        prefs = Desk.prefs(this);
        button(R.id.defaultApp, () -> Radio.choose(this));
        button(R.id.notice, () -> toggle(Desk.NOTIFY));
        button(R.id.vibration, () -> toggle(Desk.VIBRATE));
        button(R.id.tone, tones::open);
        button(R.id.export, () -> { if (Radio.ready(this)) exporter.choose(); else requireSetup(); });
        if (state != null) exporter.safe = state.getBoolean("safe", true);
        button(R.id.keys, () -> CornerKeys.calibrate(this));
        button(R.id.guideMode, () -> {
            prefs.edit().putBoolean(NativeKeys.APP_KEYS, !prefs.getBoolean(NativeKeys.APP_KEYS,false)).apply();
            refreshGuide();
            render();
        });
        button(R.id.alerts, () -> EmergencyHistory.open(this));
        button(R.id.local, () -> new TariffEditor(this, false).open());
        button(R.id.abroad, () -> new TariffEditor(this, true).open());
        button(R.id.about, () -> show(R.string.help, getString(R.string.guide)));
        button(R.id.license, this::showLicense);
        if (state == null) findViewById(R.id.defaultApp).requestFocus();
    }
    @Override protected void onResume() { super.onResume(); render(); }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("safe", exporter.safe);
        super.onSaveInstanceState(out);
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == Exporter.CREATE && result == RESULT_OK && data != null)
            exporter.save(data.getData());
    }

    @Override protected void onPause() { tones.stop(); super.onPause(); }

    private void showLicense() {
        // The build packages the same LICENSE as the source distribution.
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("LICENSE"), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            for (String line; (line = reader.readLine()) != null; ) {
                text.append(line).append('\n');
            }
            show(R.string.license, text.toString());
        } catch (IOException e) {
            Desk.toast(this, R.string.license_error);
        }
    }

    private String switchText(String name) {
        return getString(prefs.getBoolean(name, true) ? R.string.on : R.string.off);
    }
    private void toggle(String key) {
        boolean enabled = !prefs.getBoolean(key, true);
        prefs.edit().putBoolean(key, enabled).apply();
        if (enabled && Desk.NOTIFY.equals(key) && !Radio.PREVIEW && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 103);
        }
        render();
    }
    private void render() {
        ((Button) findViewById(R.id.defaultApp)).setText(Radio.PREVIEW ? R.string.preview_hint :
                Radio.ready(this) ? R.string.default_active : Radio.chosen(this) ? R.string.allow_sms : R.string.setup_action);
        label(R.id.notice, R.string.notifications, switchText(Desk.NOTIFY));
        label(R.id.vibration, R.string.vibration, switchText(Desk.VIBRATE));
        label(R.id.tone, R.string.sound, Tones.selectedName(this));
        label(R.id.guideMode, R.string.key_display, getString(prefs.getBoolean(NativeKeys.APP_KEYS, false)
                ? R.string.app_guide : R.string.auto_guide));
    }
    private void label(int id, int title, String value) {
        ((Button) findViewById(id)).setText(getString(R.string.pair, getString(title), value));
    }
}
