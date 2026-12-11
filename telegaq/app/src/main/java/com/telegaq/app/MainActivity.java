package com.telegaq.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Главный экран: вкладки Чаты / Контакты / Звонки / Настройки. */
public class MainActivity extends Activity {

    private static final String[] TABS = {"Чаты", "Контакты", "Звонки", "Настройки"};
    private static final String[] ICONS = {"💬", "👥", "📞", "⚙️"};

    private Store store;
    private int tab = 0;
    private LinearLayout root, bottom;
    private FrameLayout content;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        root = Ui.vbox(this);
        content = new FrameLayout(this);
        bottom = Ui.hbox(this);
        bottom.setBackgroundColor(Color.WHITE);
        bottom.setElevation(Ui.dp(this, 8));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        root.removeAllViews();
        content.removeAllViews();

        LinearLayout bar = Ui.topBar(this, tab == 0 ? "telegaq" : TABS[tab], null, null);
        if (tab == 0 || tab == 1) {
            bar.addView(Ui.barIcon(this, "＋", v -> addContactDialog()));
        }
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = Ui.vbox(this);
        scroll.addView(list);
        content.addView(scroll);

        switch (tab) {
            case 0: chats(list); break;
            case 1: contacts(list); break;
            case 2: calls(list); break;
            default: settings(list); break;
        }
        root.addView(content, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        bottom.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            LinearLayout t = Ui.vbox(this);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            TextView ic = Ui.text(this, ICONS[i], 20, Ui.TEXT, false);
            ic.setGravity(Gravity.CENTER);
            ic.setAlpha(i == tab ? 1f : 0.45f);
            TextView lb = Ui.text(this, TABS[i], 11, i == tab ? Ui.BLUE : Ui.GRAY, i == tab);
            lb.setGravity(Gravity.CENTER);
            t.addView(ic);
            t.addView(lb);
            t.setOnClickListener(v -> { tab = idx; render(); });
            bottom.addView(t, Ui.weight(1));
        }
        root.addView(bottom, Ui.lp(Ui.MATCH, Ui.WRAP));
    }

    // ---------- строка списка ----------
    private View row(String name, String key, String emoji, String line2, String right,
                     View.OnClickListener click, View.OnLongClickListener longClick) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        Ui.clickable(r);
        r.addView(Ui.avatar(this, name, key, 54, emoji));

        LinearLayout mid = Ui.vbox(this);
        mid.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        TextView n = Ui.text(this, name, 16.5f, Ui.TEXT, true);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(n);
        if (line2 != null) {
            TextView l2 = Ui.text(this, line2, 15, Ui.GRAY, false);
            l2.setSingleLine(true);
            l2.setEllipsize(TextUtils.TruncateAt.END);
            l2.setPadding(0, Ui.dp(this, 2), 0, 0);
            mid.addView(l2);
        }
        r.addView(mid, Ui.weight(1));
        if (right != null) {
            TextView rt = Ui.text(this, right, 13, Ui.GRAY, false);
            rt.setGravity(Gravity.TOP);
            r.addView(rt);
        }
        if (click != null) r.setOnClickListener(click);
        if (longClick != null) r.setOnLongClickListener(longClick);

        LinearLayout wrap = Ui.vbox(this);
        wrap.addView(r);
        wrap.addView(Ui.divider(this, 78));
        return wrap;
    }

    private void empty(LinearLayout list, String icon, String text) {
        LinearLayout e = Ui.vbox(this);
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(Ui.dp(this, 32), Ui.dp(this, 60), Ui.dp(this, 32), 0);
        e.addView(Ui.text(this, icon, 52, Ui.TEXT, false));
        TextView t = Ui.text(this, text, 16, Ui.GRAY, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 14), 0, 0);
        e.addView(t);
        list.addView(e);
    }

    private void openChat(String id) {
        startActivity(new Intent(this, ChatActivity.class).putExtra("id", id));
    }

    private void call(String id) {
        startActivity(new Intent(this, CallActivity.class).putExtra("id", id));
    }

    // ---------- Чаты ----------
    private void chats(LinearLayout list) {
        for (String id : store.chatIds()) {
            Store.Contact c = store.contact(id);
            if (c == null) continue;
            List<Store.Message> m = store.messages(id);
            String last, time = null;
            if (m.isEmpty()) {
                last = Store.SAVED.equals(id) ? "Сохраняй сюда заметки и файлы"
                        : Store.BOT.equals(id) ? "Привет! Нажми, чтобы узнать, что я умею" : "";
            } else {
                Store.Message lm = m.get(m.size() - 1);
                last = (lm.out ? "Вы: " : "") + lm.text;
                time = Store.time(lm.time);
            }
            String emoji = Store.SAVED.equals(id) ? "🔖" : Store.BOT.equals(id) ? "🤖" : null;
            list.addView(row(c.name, c.id, emoji, last, time, v -> openChat(id), null));
        }
        if (store.contacts().isEmpty()) {
            TextView hint = Ui.text(this,
                    "Добавь друзей через «＋» вверху, чтобы начать с ними переписку.",
                    14, Ui.GRAY, false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(Ui.dp(this, 32), Ui.dp(this, 24), Ui.dp(this, 32), 0);
            list.addView(hint);
        }
    }

    // ---------- Контакты ----------
    private void contacts(LinearLayout list) {
        list.addView(row("Добавить контакт", "add", "➕", null, null,
                v -> addContactDialog(), null));
        List<Store.Contact> cs = store.contacts();
        if (cs.isEmpty()) {
            empty(list, "👥", "Контактов пока нет.\nДобавь друга по его почте.");
            return;
        }
        for (Store.Contact c : cs) {
            list.addView(row(c.name, c.id, null, c.email, null,
                    v -> openChat(c.id),
                    v -> { contactMenu(c); return true; }));
        }
    }

    private void contactMenu(Store.Contact c) {
        new AlertDialog.Builder(this)
                .setTitle(c.name)
                .setItems(new String[]{"💬 Написать", "📞 Позвонить", "🗑 Удалить контакт"}, (d, w) -> {
                    if (w == 0) openChat(c.id);
                    else if (w == 1) call(c.id);
                    else {
                        store.deleteContact(c.id);
                        render();
                    }
                })
                .show();
    }

    private void addContactDialog() {
        LinearLayout box = Ui.vbox(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        EditText name = Ui.input(this, "Имя", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText mail = Ui.input(this, "Почта друга",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        LinearLayout.LayoutParams p = Ui.lp(Ui.MATCH, Ui.WRAP);
        p.bottomMargin = Ui.dp(this, 10);
        box.addView(name, p);
        box.addView(mail, Ui.lp(Ui.MATCH, Ui.WRAP));

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Новый контакт")
                .setView(box)
                .setPositiveButton("Добавить", null)
                .setNegativeButton("Отмена", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String e = mail.getText().toString().trim().toLowerCase();
            if (n.isEmpty()) { name.setError("Введи имя"); return; }
            if (!Patterns.EMAIL_ADDRESS.matcher(e).matches()) { mail.setError("Проверь почту"); return; }
            store.addContact(n, e);
            Toast.makeText(this, n + " добавлен(а) в контакты", Toast.LENGTH_SHORT).show();
            d.dismiss();
            tab = 1;
            render();
        }));
        d.show();
    }

    // ---------- Звонки ----------
    private void calls(LinearLayout list) {
        List<Store.Call> cs = store.calls();
        if (cs.isEmpty()) {
            empty(list, "📞", "Звонков пока не было.\nПозвонить можно из чата или контактов.");
            return;
        }
        for (Store.Call c : cs) {
            String line = (c.outgoing ? "↗ Исходящий" : "↙ Входящий") + " · " + c.status;
            list.addView(row(c.name, c.contactId, null, line, Store.time(c.time),
                    v -> { if (store.contact(c.contactId) != null) call(c.contactId); }, null));
        }
    }

    // ---------- Настройки ----------
    private void settings(LinearLayout list) {
        LinearLayout card = Ui.vbox(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 20));
        card.addView(Ui.avatar(this, store.fullName(), store.email(), 96, null));
        TextView n = Ui.text(this, store.fullName(), 22, Ui.TEXT, true);
        n.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));
        card.addView(n);
        card.addView(Ui.text(this, "@" + store.username(), 15, Ui.BLUE, false));
        card.addView(Ui.text(this, store.email(), 14, Ui.GRAY, false));
        list.addView(card);
        list.addView(Ui.divider(this, 0));

        list.addView(row("Изменить профиль", "p", "✏️", "Имя, фамилия и ник", null,
                v -> startActivity(new Intent(this, ProfileActivity.class)), null));
        list.addView(row("Избранное", "s", "🔖", "Твои заметки", null,
                v -> openChat(Store.SAVED), null));
        list.addView(row("О telegaq", "a", "ℹ️", "Версия 0.1", null, v ->
                new AlertDialog.Builder(this)
                        .setTitle("telegaq 0.1")
                        .setMessage("Сейчас всё работает на этом телефоне.\n\n"
                                + "Следующий шаг — подключить сервер: тогда сообщения и звонки "
                                + "будут доходить до друзей, а код придёт на почту.")
                        .setPositiveButton("OK", null).show(), null));
        list.addView(row("Выйти", "x", "🚪", null, null, v ->
                new AlertDialog.Builder(this)
                        .setTitle("Выйти из аккаунта?")
                        .setMessage("Переписка на этом телефоне будет удалена.")
                        .setPositiveButton("Выйти", (d, w) -> {
                            store.logout();
                            Intent i = new Intent(this, StartActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        })
                        .setNegativeButton("Отмена", null).show(), null));
    }
}
