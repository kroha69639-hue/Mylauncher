package com.telegaq.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Шаг 3 регистрации (и редактирование профиля): имя, фамилия, @ник. */
public class ProfileActivity extends Activity {

    private EditText first, last, user;
    private TextView avatar, error;
    private boolean isNew;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Store s = new Store(this);
        isNew = getIntent().getBooleanExtra("new", false);

        LinearLayout root = Ui.vbox(this);
        root.addView(Ui.topBar(this, isNew ? "Твой профиль" : "Изменить профиль", null,
                isNew ? null : v -> finish()));

        LinearLayout body = Ui.vbox(this);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24));

        avatar = Ui.avatar(this, s.fullName(), s.email(), 96, null);
        body.addView(avatar);

        TextView h = Ui.text(this, "Как тебя будут видеть друзья", 15, Ui.GRAY, false);
        h.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 20));
        body.addView(h);

        first = Ui.input(this, "Имя", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        last = Ui.input(this, "Фамилия (необязательно)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        user = Ui.input(this, "Ник, например ivan_2010", InputType.TYPE_CLASS_TEXT);
        first.setText(s.firstName());
        last.setText(s.lastName());
        user.setText(s.username());
        for (EditText e : new EditText[]{first, last, user}) {
            LinearLayout.LayoutParams p = Ui.lp(Ui.MATCH, Ui.WRAP);
            p.bottomMargin = Ui.dp(this, 12);
            body.addView(e, p);
        }
        TextWatcher w = new TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b2, int d) {}
            public void onTextChanged(CharSequence c, int a, int b2, int d) {}
            public void afterTextChanged(Editable e) {
                String n = (first.getText() + " " + last.getText()).trim();
                avatar.setText(Ui.initials(n.isEmpty() ? "?" : n));
            }
        };
        first.addTextChangedListener(w);
        last.addTextChangedListener(w);

        error = Ui.text(this, "", 14, Ui.RED, false);
        body.addView(error);

        android.view.View sp = new android.view.View(this);
        body.addView(sp, new LinearLayout.LayoutParams(1, 0, 1));

        TextView done = Ui.button(this, isNew ? "Готово" : "Сохранить");
        done.setOnClickListener(v -> save());
        body.addView(done, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));

        root.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        setContentView(root);
    }

    private void save() {
        String f = first.getText().toString().trim();
        String l = last.getText().toString().trim();
        String u = user.getText().toString().trim().replace("@", "");
        if (f.isEmpty()) { error.setText("Введи имя"); return; }
        if (!u.matches("[A-Za-z0-9_]{3,32}")) {
            error.setText("Ник: от 3 символов, только латиница, цифры и _");
            return;
        }
        new Store(this).saveProfile(f, l, u);
        if (isNew) {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } else {
            finish();
        }
    }
}
