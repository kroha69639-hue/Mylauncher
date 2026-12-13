package com.youvpn.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.wireguard.android.backend.Backend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_FILE = 1, REQ_VPN = 2;
    private static final int BG = Color.parseColor("#0E1116"), CARD = Color.parseColor("#1A1F29"),
            ACC = Color.parseColor("#7C5CFF"), OK = Color.parseColor("#2ECC71"), TXT = Color.WHITE,
            DIM = Color.parseColor("#8B93A3");

    private Store store;
    private Backend backend;
    private TextView status;
    private Button btn;
    private LinearLayout list;
    private volatile boolean up = false;

    private final Tunnel tunnel = new Tunnel() {
        @Override public String getName() { return "youvpn"; }
        @Override public void onStateChange(State s) {
            up = s == State.UP;
            runOnUiThread(MainActivity.this::refresh);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        backend = App.backend(this);
        try { up = backend.getState(tunnel) == Tunnel.State.UP; } catch (Throwable ignored) {}
        build();
        refresh();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(r));
        return g;
    }

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(40), dp(20), dp(24));
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("You VPN");
        title.setTextColor(TXT); title.setTextSize(28); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(0, dp(6), 0, dp(18));
        root.addView(status);

        btn = new Button(this);
        btn.setTextColor(TXT); btn.setTextSize(18); btn.setAllCaps(false);
        btn.setOnClickListener(v -> toggle());
        root.addView(btn, new LinearLayout.LayoutParams(-1, dp(64)));

        TextView h = new TextView(this);
        h.setText("Серверы");
        h.setTextColor(TXT); h.setTextSize(18); h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, dp(28), 0, dp(8));
        root.addView(h);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(12), 0, 0);
        Button f = mkBtn("Из файла .conf");
        f.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_FILE);
        });
        Button p = mkBtn("Вставить текст");
        p.setOnClickListener(v -> pasteDialog());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1);
        lp.setMargins(0, 0, dp(6), 0);
        row.addView(f, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(52), 1);
        lp2.setMargins(dp(6), 0, 0, 0);
        row.addView(p, lp2);
        root.addView(row);

        setContentView(sv);
    }

    private Button mkBtn(String t) {
        Button b = new Button(this);
        b.setText(t); b.setAllCaps(false); b.setTextColor(TXT);
        b.setBackground(round(CARD, 12));
        return b;
    }

    private void refresh() {
        List<Store.Server> servers = store.all();
        int sel = store.selected();
        if (up) {
            status.setText("● Подключено"); status.setTextColor(OK);
            btn.setText("Отключить"); btn.setBackground(round(Color.parseColor("#C0392B"), 16));
        } else {
            status.setText("○ Не подключено"); status.setTextColor(DIM);
            btn.setText("Подключить"); btn.setBackground(round(ACC, 16));
        }
        btn.setEnabled(!servers.isEmpty());

        list.removeAllViews();
        if (servers.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("Пока пусто. Добавьте WireGuard-конфиг от вашего сервера или провайдера.");
            e.setTextColor(DIM);
            list.addView(e);
        }
        for (int i = 0; i < servers.size(); i++) {
            final int idx = i;
            Store.Server s = servers.get(i);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(16), dp(14), dp(8), dp(14));
            r.setBackground(round(i == sel ? Color.parseColor("#2A2450") : CARD, 14));
            TextView n = new TextView(this);
            n.setText((i == sel ? "✓  " : "    ") + s.name);
            n.setTextColor(TXT); n.setTextSize(16);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            TextView del = new TextView(this);
            del.setText("✕"); del.setTextColor(DIM); del.setTextSize(18);
            del.setPadding(dp(14), dp(4), dp(14), dp(4));
            del.setOnClickListener(v -> {
                if (up && idx == store.selected()) { toast("Сначала отключитесь"); return; }
                store.remove(idx); refresh();
            });
            r.addView(del);
            r.setOnClickListener(v -> {
                if (up) { toast("Сначала отключитесь"); return; }
                store.select(idx); refresh();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, 0, 0, dp(8));
            list.addView(r, lp);
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void toggle() {
        if (up) { setState(Tunnel.State.DOWN); return; }
        Intent i = android.net.VpnService.prepare(this);
        if (i != null) startActivityForResult(i, REQ_VPN);
        else setState(Tunnel.State.UP);
    }

    private void setState(Tunnel.State st) {
        List<Store.Server> l = store.all();
        int sel = store.selected();
        if (sel < 0 || sel >= l.size()) { toast("Выберите сервер"); return; }
        final String conf = l.get(sel).conf;
        btn.setEnabled(false);
        status.setText("…"); status.setTextColor(DIM);
        new Thread(() -> {
            try {
                Config c = Config.parse(new ByteArrayInputStream(conf.getBytes("UTF-8")));
                backend.setState(tunnel, st, c);
                up = st == Tunnel.State.UP;
            } catch (Throwable t) {
                runOnUiThread(() -> toast("Ошибка: " + t.getMessage()));
            }
            runOnUiThread(this::refresh);
        }).start();
    }

    private void pasteDialog() {
        final EditText name = new EditText(this);
        name.setHint("Название сервера");
        final EditText text = new EditText(this);
        text.setHint("[Interface] ... [Peer] ...");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setMinLines(6); text.setGravity(Gravity.TOP);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(8), dp(20), 0);
        l.addView(name); l.addView(text);
        new AlertDialog.Builder(this).setTitle("Добавить конфиг").setView(l)
                .setPositiveButton("Добавить", (d, w) -> addConf(name.getText().toString(), text.getText().toString()))
                .setNegativeButton("Отмена", null).show();
    }

    private void addConf(String name, String conf) {
        try {
            Config.parse(new ByteArrayInputStream(conf.getBytes("UTF-8")));
        } catch (Throwable t) {
            toast("Неверный конфиг: " + t.getMessage());
            return;
        }
        if (name == null || name.trim().isEmpty()) name = "Сервер " + (store.all().size() + 1);
        store.add(name.trim(), conf);
        refresh();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VPN && res == RESULT_OK) setState(Tunnel.State.UP);
        if (req == REQ_FILE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            try (InputStream in = getContentResolver().openInputStream(u)) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                String nm = u.getLastPathSegment();
                if (nm == null) nm = "";
                nm = nm.substring(nm.lastIndexOf('/') + 1).replaceAll("\\.conf$", "");
                addConf(nm, o.toString("UTF-8"));
            } catch (Exception e) {
                toast("Не удалось прочитать файл");
            }
        }
    }
}
