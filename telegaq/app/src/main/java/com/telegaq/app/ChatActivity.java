package com.telegaq.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;

/** Переписка. */
public class ChatActivity extends Activity {

    private Store store;
    private Store.Contact contact;
    private String id;
    private LinearLayout msgs;
    private ScrollView scroll;
    private EditText input;
    private TextView subtitle;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int lastDay = -1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        id = getIntent().getStringExtra("id");
        contact = store.contact(id);
        if (contact == null) { finish(); return; }

        boolean saved = Store.SAVED.equals(id), bot = Store.BOT.equals(id);
        LinearLayout root = Ui.vbox(this);

        // шапка
        LinearLayout bar = Ui.topBar(this, contact.name,
                saved ? null : bot ? "бот" : "был(а) недавно", v -> finish());
        TextView av = Ui.avatar(this, contact.name, contact.id, 38,
                saved ? "🔖" : bot ? "🤖" : null);
        LinearLayout.LayoutParams ap = Ui.lp(Ui.dp(this, 38), Ui.dp(this, 38));
        ap.rightMargin = Ui.dp(this, 10);
        bar.addView(av, 1, ap);
        subtitle = (TextView) bar.findViewWithTag("subtitle");
        if (!saved && !bot) {
            bar.addView(Ui.barIcon(this, "📞", v ->
                    startActivity(new Intent(this, CallActivity.class).putExtra("id", id))));
        }
        root.addView(bar);

        // сообщения
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG_CHAT);
        scroll.setFillViewport(true);
        msgs = Ui.vbox(this);
        msgs.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        scroll.addView(msgs);
        root.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        if (!saved && !bot) {
            notice("Сервер ещё не подключён — сообщения пока сохраняются только на этом телефоне.");
        }
        List<Store.Message> list = store.messages(id);
        if (list.isEmpty() && bot) botGreeting();
        for (Store.Message m : store.messages(id)) bubble(m);

        // поле ввода
        LinearLayout bottom = Ui.hbox(this);
        bottom.setBackgroundColor(Color.WHITE);
        bottom.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        input = Ui.input(this, "Сообщение",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setSingleLine(false);
        input.setMaxLines(5);
        input.setBackground(Ui.round(0xFFF1F2F4, Ui.dp(this, 22)));
        input.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        bottom.addView(input, Ui.weight(1));

        TextView send = Ui.text(this, "➤", 20, Color.WHITE, true);
        send.setGravity(Gravity.CENTER);
        send.setBackground(Ui.circle(Ui.BLUE));
        LinearLayout.LayoutParams sp = Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44));
        sp.leftMargin = Ui.dp(this, 6);
        send.setOnClickListener(v -> send());
        bottom.addView(send, sp);
        root.addView(bottom);

        setContentView(root);
        scrollDown();
    }

    private void send() {
        String t = input.getText().toString().trim();
        if (t.isEmpty()) return;
        input.setText("");
        store.addMessage(id, true, t);
        List<Store.Message> l = store.messages(id);
        bubble(l.get(l.size() - 1));
        scrollDown();
        if (Store.BOT.equals(id)) botReply(t);
    }

    // ---------- бот ----------
    private void botGreeting() {
        store.addMessage(id, false, "Привет! 👋 Я бот telegaq.\n\n"
                + "Что умеет telegaq:\n"
                + "• ➕ добавляй друзей по почте\n"
                + "• 💬 переписывайся\n"
                + "• 📞 звони\n"
                + "• 🔖 сохраняй заметки в «Избранное»\n\n"
                + "Напиши мне «помощь», «время» или просто что-нибудь.");
    }

    private void botReply(String q) {
        if (subtitle != null) subtitle.setText("печатает…");
        ui.postDelayed(() -> {
            String s = q.toLowerCase();
            String r;
            if (s.contains("привет") || s.contains("здрав")) r = "Привет, " + store.firstName() + "! 😊";
            else if (s.contains("помощ") || s.contains("help"))
                r = "Чтобы написать другу: вкладка «Контакты» → «Добавить контакт» → введи имя и почту.\n"
                        + "Чтобы позвонить: открой чат и нажми 📞.";
            else if (s.contains("время") || s.contains("час"))
                r = "Сейчас " + Store.clock(System.currentTimeMillis()) + " ⏰";
            else if (s.contains("как дела")) r = "Отлично! Работаю без выходных 🤖";
            else r = "Записал: «" + q + "». Напиши «помощь», если нужна подсказка.";
            store.addMessage(id, false, r);
            List<Store.Message> l = store.messages(id);
            bubble(l.get(l.size() - 1));
            if (subtitle != null) subtitle.setText("бот");
            scrollDown();
        }, 900);
    }

    // ---------- отрисовка ----------
    private void notice(String text) {
        TextView n = Ui.text(this, text, 13, Color.WHITE, false);
        n.setGravity(Gravity.CENTER);
        n.setBackground(Ui.round(0x66000000, Ui.dp(this, 12)));
        n.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        LinearLayout.LayoutParams p = Ui.lp(Ui.WRAP, Ui.WRAP);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.topMargin = Ui.dp(this, 6);
        p.bottomMargin = Ui.dp(this, 6);
        msgs.addView(n, p);
    }

    private void bubble(Store.Message m) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(m.time);
        int day = c.get(Calendar.YEAR) * 400 + c.get(Calendar.DAY_OF_YEAR);
        if (day != lastDay) {
            lastDay = day;
            Calendar now = Calendar.getInstance();
            boolean today = now.get(Calendar.YEAR) * 400 + now.get(Calendar.DAY_OF_YEAR) == day;
            notice(today ? "Сегодня" : Store.time(m.time));
        }

        LinearLayout b = Ui.vbox(this);
        b.setBackground(Ui.round(m.out ? Ui.BUBBLE_OUT : Ui.BUBBLE_IN, Ui.dp(this, 16)));
        b.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 10), Ui.dp(this, 5));
        b.setElevation(Ui.dp(this, 1));

        TextView t = Ui.text(this, m.text, 16, Ui.TEXT, false);
        t.setTextIsSelectable(true);
        b.addView(t);
        TextView time = Ui.text(this, Store.clock(m.time) + (m.out ? "  ✓✓" : ""), 11,
                m.out ? 0xFF4FAE4E : Ui.GRAY, false);
        LinearLayout.LayoutParams tp = Ui.lp(Ui.WRAP, Ui.WRAP);
        tp.gravity = Gravity.END;
        b.addView(time, tp);

        LinearLayout.LayoutParams p = Ui.lp(Ui.WRAP, Ui.WRAP);
        p.gravity = m.out ? Gravity.END : Gravity.START;
        p.topMargin = Ui.dp(this, 3);
        p.bottomMargin = Ui.dp(this, 3);
        if (m.out) p.leftMargin = Ui.dp(this, 56); else p.rightMargin = Ui.dp(this, 56);
        msgs.addView(b, p);
    }

    private void scrollDown() {
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
