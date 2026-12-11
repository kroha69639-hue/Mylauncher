package com.telegaq.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Главный экран: Чаты / Контакты / Звонки / Настройки. */
public class MainActivity extends Activity {

    private static final String[] TABS = {"Чаты", "Контакты", "Звонки", "Настройки"};
    private static final int[] ICONS = {R.drawable.ic_chats, R.drawable.ic_contacts,
            R.drawable.ic_call, R.drawable.ic_settings};

    private Store store;
    private int tab = 0;
    private String query = null;   // не null — включён поиск
    private LinearLayout root, list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        root = Ui.vbox(this);
        root.setBackgroundColor(Color.WHITE);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onBackPressed() {
        if (query != null) { query = null; render(); return; }
        if (tab != 0) { tab = 0; render(); return; }
        super.onBackPressed();
    }

    // ---------------------------------------------------------------- каркас
    private void render() {
        root.removeAllViews();
        root.addView(query != null ? searchBar() : topBar());

        FrameLayout content = new FrameLayout(this);
        ScrollView scroll = new ScrollView(this);
        list = Ui.vbox(this);
        scroll.addView(list);
        content.addView(scroll);
        fillList();

        if (query == null && (tab == 0 || tab == 1)) {
            content.addView(fab(tab == 0 ? R.drawable.ic_edit : R.drawable.ic_person_add));
        }
        root.addView(content, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        root.addView(Ui.divider(this, 0));
        root.addView(bottomNav());
    }

    private void fillList() {
        list.removeAllViews();
        switch (tab) {
            case 0: chats(); break;
            case 1: contacts(); break;
            case 2: calls(); break;
            default: settings(); break;
        }
    }

    private View topBar() {
        LinearLayout bar = Ui.topBar(this, tab == 0 ? "telegaq" : TABS[tab], null, null);
        if (tab == 0 || tab == 1) {
            bar.addView(Ui.barIcon(this, R.drawable.ic_search, v -> { query = ""; render(); }));
        }
        return bar;
    }

    private View searchBar() {
        LinearLayout bar = Ui.hbox(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setElevation(Ui.dp(this, 3));
        bar.setLayoutParams(Ui.lp(Ui.MATCH, Ui.dp(this, 56)));
        ImageView back = Ui.icon(this, R.drawable.ic_back, Ui.ICON_GRAY, 48);
        back.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        Ui.clickableRound(back, 0x1A000000);
        back.setOnClickListener(v -> { query = null; render(); });
        bar.addView(back);

        EditText e = new EditText(this);
        e.setHint("Поиск");
        e.setText(query);
        e.setTextSize(17);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.GRAY);
        e.setBackground(null);
        e.setSingleLine(true);
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { query = s.toString(); fillList(); }
        });
        bar.addView(e, Ui.weight(1));
        e.requestFocus();
        e.post(() -> ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .showSoftInput(e, 0));
        return bar;
    }

    private View fab(int icon) {
        ImageView f = Ui.icon(this, icon, Color.WHITE, 56);
        f.setScaleType(ImageView.ScaleType.CENTER);
        f.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), Ui.circle(Ui.BLUE), null));
        f.setElevation(Ui.dp(this, 6));
        f.setOnClickListener(v -> {
            if (tab == 0) { tab = 1; render(); } else addContactDialog();
        });
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56),
                Gravity.BOTTOM | Gravity.END);
        p.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 16));
        f.setLayoutParams(p);
        return f;
    }

    private View bottomNav() {
        LinearLayout nav = Ui.hbox(this);
        nav.setBackgroundColor(Color.WHITE);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            boolean on = i == tab;
            LinearLayout t = Ui.vbox(this);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            Ui.clickable(t);
            ImageView ic = Ui.icon(this, ICONS[i], on ? Ui.BLUE : Ui.ICON_GRAY, 24);
            t.addView(ic);
            TextView lb = Ui.text(this, TABS[i], 12, on ? Ui.BLUE : Ui.GRAY, on);
            lb.setPadding(0, Ui.dp(this, 3), 0, 0);
            t.addView(lb);
            t.setOnClickListener(v -> { tab = idx; query = null; render(); });
            nav.addView(t, Ui.weight(1));
        }
        return nav;
    }

    // ---------------------------------------------------------------- элементы списка
    private boolean matches(String name) {
        return query == null || query.isEmpty()
                || name.toLowerCase().contains(query.toLowerCase());
    }

    private LinearLayout row(View avatar, CharSequence title, CharSequence sub, String right,
                             View trailing, View.OnClickListener click) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9));
        Ui.clickable(r);
        r.addView(avatar);

        LinearLayout mid = Ui.vbox(this);
        mid.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
        LinearLayout top = Ui.hbox(this);
        TextView n = Ui.text(this, "", 16, Ui.TEXT, true);
        n.setText(title);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(n, Ui.weight(1));
        if (right != null) top.addView(Ui.text(this, right, 13, Ui.GRAY, false));
        mid.addView(top);
        if (sub != null) {
            TextView s = Ui.text(this, "", 15, Ui.GRAY, false);
            s.setText(sub);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setPadding(0, Ui.dp(this, 3), 0, 0);
            mid.addView(s);
        }
        r.addView(mid, Ui.weight(1));
        if (trailing != null) r.addView(trailing);
        if (click != null) r.setOnClickListener(click);

        LinearLayout wrap = Ui.vbox(this);
        wrap.addView(r);
        wrap.addView(Ui.divider(this, 80));
        return wrap;
    }

    /** Строка меню: серая иконка + текст. */
    private View menuRow(int icon, String title, int color, View.OnClickListener click) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 16), 0);
        r.setMinimumHeight(Ui.dp(this, 54));
        Ui.clickable(r);
        r.addView(Ui.icon(this, icon, color == Ui.TEXT ? Ui.ICON_GRAY : color, 24));
        TextView t = Ui.text(this, title, 16, color, false);
        t.setPadding(Ui.dp(this, 28), 0, 0, 0);
        r.addView(t, Ui.weight(1));
        r.setOnClickListener(click);
        return r;
    }

    private View section() {
        View v = new View(this);
        v.setBackgroundColor(Ui.SECTION);
        v.setLayoutParams(Ui.lp(Ui.MATCH, Ui.dp(this, 10)));
        return v;
    }

    private void empty(int icon, String title, String text) {
        LinearLayout e = Ui.vbox(this);
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(Ui.dp(this, 40), Ui.dp(this, 72), Ui.dp(this, 40), 0);
        ImageView i = Ui.icon(this, icon, 0xFFC5C9D0, 64);
        e.addView(i);
        TextView t = Ui.text(this, title, 17, Ui.TEXT, true);
        t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 6));
        e.addView(t);
        TextView d = Ui.text(this, text, 15, Ui.GRAY, false);
        d.setGravity(Gravity.CENTER);
        e.addView(d);
        list.addView(e);
    }

    private void openChat(String id) {
        startActivity(new Intent(this, ChatActivity.class).putExtra("id", id));
    }

    private void call(String id) {
        startActivity(new Intent(this, CallActivity.class).putExtra("id", id));
    }

    // ---------------------------------------------------------------- Чаты
    private void chats() {
        int shown = 0;
        for (String id : store.chatIds()) {
            Store.Contact c = store.contact(id);
            if (c == null || !matches(c.name)) continue;
            List<Store.Message> m = store.messages(id);
            CharSequence last;
            String time = null;
            if (m.isEmpty()) {
                last = Store.SAVED.equals(id) ? "Заметки и важные сообщения" : "";
            } else {
                Store.Message lm = m.get(m.size() - 1);
                String body = lm.text.replace('\n', ' ');
                if (lm.out && !Store.SAVED.equals(id)) {
                    SpannableStringBuilder sb = new SpannableStringBuilder("Вы: " + body);
                    sb.setSpan(new ForegroundColorSpan(Ui.BLUE), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    last = sb;
                } else {
                    last = body;
                }
                time = Store.time(lm.time);
            }
            View av = Store.SAVED.equals(id)
                    ? Ui.avatarIcon(this, R.drawable.ic_bookmark, Ui.BLUE, 54)
                    : Ui.avatar(this, c.name, c.id, 54);
            list.addView(row(av, c.name, last, time, null, v -> openChat(id)));
            shown++;
        }
        if (query == null && store.contacts().isEmpty()) {
            TextView hint = Ui.text(this,
                    "Чтобы начать переписку, добавь друга в контакты.", 14, Ui.GRAY, false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(Ui.dp(this, 40), Ui.dp(this, 28), Ui.dp(this, 40), 0);
            list.addView(hint);
        } else if (shown == 0) {
            empty(R.drawable.ic_search, "Ничего не найдено", "Попробуй другое имя");
        }
    }

    // ---------------------------------------------------------------- Контакты
    private void contacts() {
        if (query == null) {
            list.addView(menuRow(R.drawable.ic_person_add, "Новый контакт", Ui.BLUE, v -> addContactDialog()));
            list.addView(section());
        }
        List<Store.Contact> cs = store.contacts();
        if (cs.isEmpty()) {
            empty(R.drawable.ic_contacts, "Контактов пока нет", "Добавь друга по его почте");
            return;
        }
        for (Store.Contact c : cs) {
            if (!matches(c.name)) continue;
            ImageView callBtn = Ui.icon(this, R.drawable.ic_call, Ui.BLUE, 44);
            callBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
            Ui.clickableRound(callBtn, 0x1A000000);
            callBtn.setOnClickListener(v -> call(c.id));
            LinearLayout r = row(Ui.avatar(this, c.name, c.id, 48), c.name, c.email, null,
                    callBtn, v -> openChat(c.id));
            r.getChildAt(0).setOnLongClickListener(v -> { contactMenu(c); return true; });
            list.addView(r);
        }
    }

    private void contactMenu(Store.Contact c) {
        new AlertDialog.Builder(this)
                .setTitle(c.name)
                .setItems(new String[]{"Написать", "Позвонить", "Удалить контакт"}, (d, w) -> {
                    if (w == 0) openChat(c.id);
                    else if (w == 1) call(c.id);
                    else new AlertDialog.Builder(this)
                                .setMessage("Удалить " + c.name + " из контактов? Переписка тоже удалится.")
                                .setPositiveButton("Удалить", (d2, w2) -> { store.deleteContact(c.id); render(); })
                                .setNegativeButton("Отмена", null).show();
                })
                .show();
    }

    private void addContactDialog() {
        LinearLayout box = Ui.vbox(this);
        box.setPadding(Ui.dp(this, 22), Ui.dp(this, 4), Ui.dp(this, 22), 0);
        EditText name = Ui.input(this, "Имя", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText mail = Ui.input(this, "Почта",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        box.addView(name, Ui.lp(Ui.MATCH, Ui.WRAP));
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
            Toast.makeText(this, "Контакт добавлен", Toast.LENGTH_SHORT).show();
            d.dismiss();
            tab = 1;
            render();
        }));
        d.show();
    }

    // ---------------------------------------------------------------- Звонки
    private void calls() {
        List<Store.Call> cs = store.calls();
        if (cs.isEmpty()) {
            empty(R.drawable.ic_call, "Звонков пока нет", "Позвонить можно из чата или контактов");
            return;
        }
        for (Store.Call c : cs) {
            boolean missed = !c.outgoing || !"Разговор".equals(c.status);
            SpannableStringBuilder sub = new SpannableStringBuilder();
            sub.append(c.outgoing ? "Исходящий" : "Входящий").append(" · ").append(c.status)
                    .append(" · ").append(Store.time(c.time));
            ImageView callBtn = Ui.icon(this, R.drawable.ic_call, Ui.BLUE, 44);
            callBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
            Ui.clickableRound(callBtn, 0x1A000000);
            callBtn.setOnClickListener(v -> { if (store.contact(c.contactId) != null) call(c.contactId); });

            LinearLayout r = row(Ui.avatar(this, c.name, c.contactId, 48), c.name, sub, null,
                    callBtn, v -> { if (store.contact(c.contactId) != null) openChat(c.contactId); });
            // стрелка направления звонка перед подписью
            LinearLayout mid = (LinearLayout) ((LinearLayout) r.getChildAt(0)).getChildAt(1);
            TextView subView = (TextView) mid.getChildAt(1);
            mid.removeView(subView);
            LinearLayout line = Ui.hbox(this);
            line.setPadding(0, Ui.dp(this, 3), 0, 0);
            line.addView(Ui.icon(this, c.outgoing ? R.drawable.ic_call_made : R.drawable.ic_call_received,
                    missed ? Ui.RED : Ui.GREEN, 16));
            subView.setPadding(Ui.dp(this, 4), 0, 0, 0);
            line.addView(subView, Ui.weight(1));
            mid.addView(line);
            list.addView(r);
        }
    }

    // ---------------------------------------------------------------- Настройки
    private void settings() {
        LinearLayout card = Ui.hbox(this);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20));
        Ui.clickable(card);
        card.addView(Ui.avatar(this, store.fullName(), store.email(), 66));
        LinearLayout info = Ui.vbox(this);
        info.setPadding(Ui.dp(this, 16), 0, 0, 0);
        info.addView(Ui.text(this, store.fullName(), 19, Ui.TEXT, true));
        TextView u = Ui.text(this, "@" + store.username(), 15, Ui.BLUE, false);
        u.setPadding(0, Ui.dp(this, 2), 0, 0);
        info.addView(u);
        info.addView(Ui.text(this, store.email(), 14, Ui.GRAY, false));
        card.addView(info, Ui.weight(1));
        card.setOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));
        list.addView(card);
        list.addView(section());

        list.addView(menuRow(R.drawable.ic_edit, "Изменить профиль", Ui.TEXT,
                v -> startActivity(new Intent(this, ProfileActivity.class))));
        list.addView(menuRow(R.drawable.ic_bookmark, "Избранное", Ui.TEXT, v -> openChat(Store.SAVED)));
        list.addView(menuRow(R.drawable.ic_info, "О приложении", Ui.TEXT, v ->
                new AlertDialog.Builder(this)
                        .setTitle("telegaq")
                        .setMessage("Версия 0.2\n\nСервер пока не подключён: переписка, контакты "
                                + "и звонки хранятся на этом телефоне.")
                        .setPositiveButton("OK", null).show()));
        list.addView(section());
        list.addView(menuRow(R.drawable.ic_logout, "Выйти", Ui.RED, v ->
                new AlertDialog.Builder(this)
                        .setTitle("Выйти из аккаунта?")
                        .setMessage("Переписка на этом телефоне будет удалена.")
                        .setPositiveButton("Выйти", (d, w) -> {
                            store.logout();
                            Intent i = new Intent(this, StartActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        })
                        .setNegativeButton("Отмена", null).show()));
        View rest = new View(this);
        rest.setBackgroundColor(Ui.SECTION);
        list.addView(rest, Ui.lp(Ui.MATCH, Ui.dp(this, 400)));
    }
}
