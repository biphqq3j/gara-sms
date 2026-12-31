package com.github.biphqq3j.gara_sms;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import com.github.biphqq3j.gara_sms.core.Plan;
import com.github.biphqq3j.gara_sms.core.Tariff;

/** Edit the total printed next to a character range, just as in a carrier price list. */
final class TariffEditor extends BaseAdapter {
    private final Screen screen;
    private final boolean abroad;
    private Tariff table;

    TariffEditor(Screen screen, boolean abroad) {
        this.screen = screen;
        this.abroad = abroad;
        table = Desk.tariff(screen, abroad);
    }

    void open() {
        View view = screen.getLayoutInflater().inflate(R.layout.tariff, null);
        ListView list = view.findViewById(R.id.tiers);
        list.setAdapter(this);
        list.setOnItemClickListener((parent, v, position, id) -> edit(position + 1));
        new AlertDialog.Builder(screen).setTitle(abroad ? R.string.foreign_table : R.string.domestic_table)
                .setView(view).setPositiveButton(R.string.done, null).show();
        list.requestFocus();
    }

    @Override public int getCount() { return Tariff.ROWS; }
    @Override public Integer getItem(int pos) { return table.price(pos + 1); }
    @Override public long getItemId(int pos) { return pos + 1; }
    @Override public View getView(int pos, View row, ViewGroup parent) {
        if (row == null) row = screen.getLayoutInflater().inflate(R.layout.price_row, parent, false);
        ((TextView)row.findViewById(R.id.range)).setText(range(pos + 1));
        ((TextView)row.findViewById(R.id.amount)).setText(Desk.money(screen, getItem(pos)));
        return row;
    }
    private String range(int n) {
        return screen.getString(R.string.charge_range, Tariff.limit(n-1, false) + 1, Tariff.limit(n,false),
                Tariff.limit(n-1,true) + 1, Tariff.limit(n,true));
    }
    private void edit(int n) {
        View form = screen.getLayoutInflater().inflate(R.layout.edit_price, null);
        ((TextView)form.findViewById(R.id.range)).setText(range(n));
        EditText input = form.findViewById(R.id.price);
        input.setText(Plan.yen(table.price(n)));
        input.selectAll();
        input.setOnKeyListener((v, key, event) -> {
            if (key != KeyEvent.KEYCODE_STAR) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                int a = input.getSelectionStart(), b = input.getSelectionEnd();
                input.getText().replace(Math.min(a,b), Math.max(a,b), ".");
            }
            return true;
        });
        String key = Desk.priceKey(abroad, n);
        int example = (abroad ? Plan.OVERSEAS : Plan.DOMESTIC) * n;
        ((TextView)form.findViewById(R.id.example)).setText(screen.getString(R.string.rate_hint, Plan.yen(example)));
        AlertDialog d = new AlertDialog.Builder(screen)
                .setTitle(abroad ? R.string.foreign_price : R.string.local_price)
                .setView(form).setPositiveButton(R.string.save,null)
                .setNeutralButton(R.string.default_price,(dialog,b)->save(key,null))
                .setNegativeButton(android.R.string.cancel,null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                save(key, Plan.price(input.getText().toString().trim()));
                d.dismiss();
            } catch (IllegalArgumentException invalid) { input.setError(screen.getString(R.string.bad_price)); }
        });
        input.requestFocus();
    }

    private void save(String key, Integer price) {
        SharedPreferences.Editor editor = Desk.prefs(screen).edit();
        if (price == null) editor.remove(key); else editor.putInt(key, price);
        editor.apply();
        table = Desk.tariff(screen,abroad);
        notifyDataSetChanged();
    }
}
