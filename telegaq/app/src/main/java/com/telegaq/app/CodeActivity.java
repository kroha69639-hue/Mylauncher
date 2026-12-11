package com.telegaq.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Шаг 2 регистрации: код из письма. */
public class CodeActivity extends Activity {

    private Store store;
    private EditText code;
    private TextView error, resend, demo;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int seconds = 60;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);

        LinearLayout root = Ui.vbox(this);
        root.addView(Ui.topBar(this, "Подтверждение", null, v -> finish()));

        LinearLayout body = Ui.vbox(this);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(Ui.dp(this, 24), Ui.dp(this, 28), Ui.dp(this, 24), Ui.dp(this, 24));

        android.widget.ImageView icon = Ui.avatarIcon(this, R.drawable.ic_mail, Ui.BLUE, 84);
        body.addView(icon);

        TextView t = Ui.text(this, "Проверь почту", 24, Ui.TEXT, true);
        t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 8));
        body.addView(t);

        TextView h = Ui.text(this, "Мы отправили код на\n" + store.email(), 15, Ui.GRAY, false);
        h.setGravity(Gravity.CENTER);
        body.addView(h);

        // Пока почтовый сервер не подключён, код показываем здесь
        demo = Ui.text(this, "", 14, Ui.GRAY, false);
        demo.setGravity(Gravity.CENTER);
        demo.setBackground(Ui.round(Ui.SECTION, Ui.dp(this, 10)));
        demo.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        LinearLayout.LayoutParams dlp = Ui.lp(Ui.MATCH, Ui.WRAP);
        dlp.topMargin = Ui.dp(this, 18);
        body.addView(demo, dlp);
        showDemoCode(currentCodeHint());

        code = Ui.input(this, "• • • • •", InputType.TYPE_CLASS_NUMBER);
        code.setGravity(Gravity.CENTER);
        code.setTextSize(28);
        code.setLetterSpacing(0.5f);
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        LinearLayout.LayoutParams clp = Ui.lp(Ui.dp(this, 240), Ui.WRAP);
        clp.topMargin = Ui.dp(this, 22);
        body.addView(code, clp);
        code.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable s) {
                if (s.length() == 5) check(s.toString());
                else error.setText("");
            }
        });

        error = Ui.text(this, "", 14, Ui.RED, false);
        error.setPadding(0, Ui.dp(this, 10), 0, 0);
        body.addView(error);

        resend = Ui.text(this, "", 15, Ui.GRAY, false);
        resend.setPadding(0, Ui.dp(this, 24), 0, 0);
        resend.setOnClickListener(v -> {
            if (seconds > 0) return;
            showDemoCode(store.newCode());
            seconds = 60;
            tick();
        });
        body.addView(resend);

        root.addView(body);
        setContentView(root);
        code.requestFocus();
        tick();
    }

    private String currentCodeHint() {
        return getSharedPreferences("telegaq", MODE_PRIVATE).getString("code", "");
    }

    private void showDemoCode(String c) {
        demo.setText("Почтовый сервер ещё не подключён.\nТвой код: " + c);
    }

    private void tick() {
        if (seconds > 0) {
            resend.setTextColor(Ui.GRAY);
            resend.setText("Отправить код ещё раз через 0:" + String.format("%02d", seconds));
            seconds--;
            ui.postDelayed(this::tick, 1000);
        } else {
            resend.setTextColor(Ui.BLUE);
            resend.setText("Отправить код ещё раз");
        }
    }

    private void check(String c) {
        if (store.checkCode(c)) {
            Intent i = new Intent(this, ProfileActivity.class);
            i.putExtra("new", true);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } else {
            error.setText("Неверный код");
            code.setText("");
        }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
