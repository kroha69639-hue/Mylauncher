package com.telegaq.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Шаг 1 регистрации: почта. */
public class EmailActivity extends Activity {

    private EditText email;
    private TextView error;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.vbox(this);
        root.addView(Ui.topBar(this, "Вход", null, v -> finish()));

        LinearLayout body = Ui.vbox(this);
        body.setPadding(Ui.dp(this, 24), Ui.dp(this, 28), Ui.dp(this, 24), Ui.dp(this, 24));

        body.addView(Ui.text(this, "Твоя почта", 24, Ui.TEXT, true));
        TextView hint = Ui.text(this,
                "Мы отправим код подтверждения на этот адрес.", 15, Ui.GRAY, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 24));
        body.addView(hint);

        email = Ui.input(this, "name@mail.ru",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setImeOptions(EditorInfo.IME_ACTION_DONE);
        email.setOnEditorActionListener((v, id, e) -> { next(); return true; });
        body.addView(email, Ui.lp(Ui.MATCH, Ui.WRAP));

        error = Ui.text(this, "", 14, Ui.RED, false);
        error.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
        body.addView(error);

        android.view.View sp = new android.view.View(this);
        body.addView(sp, new LinearLayout.LayoutParams(1, 0, 1));

        TextView next = Ui.button(this, "Получить код");
        next.setOnClickListener(v -> next());
        body.addView(next, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));

        root.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        setContentView(root);
        email.requestFocus();
    }

    private void next() {
        String e = email.getText().toString().trim().toLowerCase();
        if (!Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
            error.setText("Проверь адрес почты — похоже, в нём ошибка");
            return;
        }
        Store s = new Store(this);
        s.setEmail(e);
        s.newCode();
        startActivity(new Intent(this, CodeActivity.class));
    }
}
