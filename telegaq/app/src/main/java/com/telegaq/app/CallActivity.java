package com.telegaq.app;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Экран звонка. Пока сервера нет, дозвониться нельзя:
 * показываем вызов и после ожидания пишем, что абонент недоступен.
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
        root.setPadding(Ui.dp(this, 24), Ui.dp(this, 72), Ui.dp(this, 24), Ui.dp(this, 56));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF3A4BA8, 0xFF1F2557});
        root.setBackground(bg);

        TextView av = Ui.avatar(this, contact.name, contact.id, 116);
        root.addView(av);

        TextView name = Ui.text(this, contact.name, 26, Color.WHITE, true);
        name.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 6));
        root.addView(name);

        status = Ui.text(this, "Вызов", 16, 0xCCFFFFFF, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        android.view.View sp = new android.view.View(this);
        root.addView(sp, new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout buttons = Ui.hbox(this);
        buttons.setGravity(Gravity.CENTER);
        ImageView micB = roundBtn(R.drawable.ic_mic, 0x2EFFFFFF);
        ImageView spkB = roundBtn(R.drawable.ic_speaker, 0x2EFFFFFF);
        ImageView end = roundBtn(R.drawable.ic_call_end, Ui.RED);
        micB.setOnClickListener(v -> {
            mic = !mic;
            setRound(micB, mic ? 0x2EFFFFFF : Color.WHITE);
            micB.setImageResource(mic ? R.drawable.ic_mic : R.drawable.ic_mic_off);
            micB.setImageTintList(ColorStateList.valueOf(mic ? Color.WHITE : 0xFF1F2557));
        });
        spkB.setOnClickListener(v -> {
            speaker = !speaker;
            setRound(spkB, speaker ? Color.WHITE : 0x2EFFFFFF);
            spkB.setImageTintList(ColorStateList.valueOf(speaker ? 0xFF1F2557 : Color.WHITE));
        });
        end.setOnClickListener(v -> hangUp("Отменён"));
        buttons.addView(labeled(spkB, "Динамик"));
        buttons.addView(labeled(micB, "Микрофон"));
        buttons.addView(labeled(end, "Завершить"));
        root.addView(buttons, Ui.lp(Ui.MATCH, Ui.WRAP));

        setContentView(root);
        getWindow().setStatusBarColor(0xFF3A4BA8);
        getWindow().setNavigationBarColor(0xFF1F2557);
        animate();

        ui.postDelayed(() -> {
            if (ended) return;
            ended = true;
            status.setText("Абонент не отвечает");
            store.addCall(contact, true, "Нет ответа");
            ui.postDelayed(this::finish, 2500);
        }, 15000);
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

    private ImageView roundBtn(int icon, int bg) {
        ImageView i = Ui.icon(this, icon, Color.WHITE, 64);
        i.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18));
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        setRound(i, bg);
        i.setClickable(true);
        return i;
    }

    private void setRound(ImageView i, int color) {
        i.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), Ui.circle(color), null));
    }

    private LinearLayout labeled(ImageView btn, String label) {
        LinearLayout w = Ui.vbox(this);
        w.setGravity(Gravity.CENTER_HORIZONTAL);
        w.addView(btn, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64)));
        TextView l = Ui.text(this, label, 13, 0xCCFFFFFF, false);
        l.setPadding(0, Ui.dp(this, 8), 0, 0);
        w.addView(l);
        w.setLayoutParams(Ui.weight(1));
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
