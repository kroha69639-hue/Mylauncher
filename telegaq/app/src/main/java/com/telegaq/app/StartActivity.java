package com.telegaq.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Приветствие. Если уже вошли — сразу в чаты. */
public class StartActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (new Store(this).isLoggedIn()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        getWindow().setStatusBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        LinearLayout root = Ui.vbox(this);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(Ui.dp(this, 28), 0, Ui.dp(this, 28), Ui.dp(this, 36));

        android.view.View top = new android.view.View(this);
        root.addView(top, new LinearLayout.LayoutParams(1, 0, 1));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        root.addView(logo, Ui.lp(Ui.dp(this, 150), Ui.dp(this, 150)));

        TextView title = Ui.text(this, "telegaq", 30, Ui.TEXT, true);
        title.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 10));
        root.addView(title);

        TextView sub = Ui.text(this,
                "Быстрый и простой мессенджер.\nПиши друзьям и звони им бесплатно.",
                16, Ui.GRAY, false);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(0, 1.2f);
        root.addView(sub);

        android.view.View mid = new android.view.View(this);
        root.addView(mid, new LinearLayout.LayoutParams(1, 0, 1));

        TextView start = Ui.button(this, "Начать общение");
        start.setOnClickListener(v -> startActivity(new Intent(this, EmailActivity.class)));
        root.addView(start, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));

        setContentView(root);
    }
}
