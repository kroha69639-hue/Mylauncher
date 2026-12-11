package com.telegaq.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Экран звонка. Пока сервера нет, дозвониться нельзя:
 * показываем вызов и честно пишем, что абонент недоступен.
 */
public class CallActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;
    private Store store;
    private Store.Contact contact;
    private boolean ended = false, mic = true, speaker = false;
    private int dots = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        contact = store.contact(getIntent().getStringExtra("id"));
        if (contact == null) { finish(); return; }

        LinearLayout root = Ui.vbox(this);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(Ui.dp(this, 24), Ui.dp(this, 80), Ui.dp(this, 24), Ui.dp(this, 48));

        TextView enc = Ui.text(this, "🔒 Звонок telegaq", 13, 0xAAFFFFFF, false);
        root.addView(enc);

        TextView av = Ui.avatar(this, contact.name, contact.id, 120, null);
        LinearLayout.LayoutParams ap = Ui.lp(Ui.dp(this, 120), Ui.dp(this, 120));
        ap.topMargin = Ui.dp(this, 40);
        root.addView(av, ap);

        TextView name = Ui.text(this, contact.name, 28, Color.WHITE, true);
        name.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 6));
        root.addView(name);

        status = Ui.text(this, "Вызов", 16, 0xCCFFFFFF, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        android.view.View sp = new android.view.View(this);
        root.addView(sp, new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout buttons = Ui.hbox(this);
        buttons.setGravity(Gravity.CENTER);
        TextView micB = roundBtn("🎤", 0x33FFFFFF, "Микрофон");
        TextView spkB = roundBtn("🔊", 0x33FFFFFF, "Динамик");
        TextView end = roundBtn("📵", Ui.RED, "Завершить");
        micB.setOnClickListener(v -> {
            mic = !mic;
            v.setBackground(Ui.circle(mic ? 0x33FFFFFF : Color.WHITE));
            ((TextView) v).setText(mic ? "🎤" : "🔇");
        });
        spkB.setOnClickListener(v -> {
            speaker = !speaker;
            v.setBackground(Ui.circle(speaker ? Color.WHITE : 0x33FFFFFF));
        });
        end.setOnClickListener(v -> hangUp("Отменён"));
        buttons.addView(wrap(micB, "Микрофон"));
        buttons.addView(wrap(spkB, "Динамик"));
        buttons.addView(wrap(end, "Завершить"));
        root.addView(buttons, Ui.lp(Ui.MATCH, Ui.WRAP));

        setContentView(root);
        animate();
        // без сервера соединиться нельзя
        ui.postDelayed(() -> {
            if (ended) return;
            ended = true;
            status.setText("Не удалось дозвониться.\nЗвонки заработают, когда подключим сервер.");
            store.addCall(contact, true, "Нет ответа");
            ui.postDelayed(this::finish, 3500);
        }, 8000);
    }

    private void animate() {
        if (ended) return;
        dots = (dots + 1) % 4;
        status.setText("Вызов" + "...".substring(0, dots));
        ui.postDelayed(this::animate, 500);
    }

    private void hangUp(String reason) {
        if (!ended) {
            ended = true;
            store.addCall(contact, true, reason);
        }
        finish();
    }

    private TextView roundBtn(String icon, int bg, String label) {
        TextView t = Ui.text(this, icon, 26, Color.WHITE, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.circle(bg));
        t.setContentDescription(label);
        return t;
    }

    private LinearLayout wrap(TextView btn, String label) {
        LinearLayout w = Ui.vbox(this);
        w.setGravity(Gravity.CENTER_HORIZONTAL);
        w.addView(btn, Ui.lp(Ui.dp(this, 68), Ui.dp(this, 68)));
        TextView l = Ui.text(this, label, 13, 0xCCFFFFFF, false);
        l.setPadding(0, Ui.dp(this, 8), 0, 0);
        w.addView(l);
        LinearLayout.LayoutParams p = Ui.weight(1);
        w.setLayoutParams(p);
        return w;
    }

    @Override
    public void onBackPressed() {
        hangUp("Отменён");
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
