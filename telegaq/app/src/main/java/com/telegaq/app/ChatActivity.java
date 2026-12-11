package com.telegaq.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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
    private ImageView send;
    private int maxBubble;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        id = getIntent().getStringExtra("id");
        contact = store.contact(id);
        if (contact == null) { finish(); return; }
        boolean saved = Store.SAVED.equals(id);
        maxBubble = (int) (getResources().getDisplayMetrics().widthPixels * 0.78f);

        LinearLayout root = Ui.vbox(this);

        // ---- шапка
        LinearLayout bar = Ui.topBar(this, contact.name, saved ? null : "был(а) недавно", v -> finish());
        View av = saved ? Ui.avatarIcon(this, R.drawable.ic_bookmark, 0x33FFFFFF, 40)
                : Ui.avatar(this, contact.name, contact.id, 40);
        LinearLayout.LayoutParams ap = Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40));
        ap.rightMargin = Ui.dp(this, 8);
        bar.addView(av, 1, ap);
        if (!saved) {
            bar.addView(Ui.barIcon(this, R.drawable.ic_call, v ->
                    startActivity(new Intent(this, CallActivity.class).putExtra("id", id))));
        }
        root.addView(bar);

        // ---- сообщения
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG_CHAT);
        scroll.setFillViewport(true);
        msgs = Ui.vbox(this);
        msgs.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 10));
        scroll.addView(msgs);
        root.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        renderMessages();

        // ---- поле ввода
        LinearLayout bottom = Ui.hbox(this);
        bottom.setBackgroundColor(Color.WHITE);
        bottom.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        bottom.setGravity(Gravity.BOTTOM);

        input = new EditText(this);
        input.setHint("Сообщение");
        input.setTextSize(17);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(0xFFA0A4AA);
        input.setTypeface(Ui.REGULAR);
        input.setBackground(null);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(1);
        input.setMaxLines(6);
        input.setPadding(Ui.dp(this, 4), Ui.dp(this, 11), Ui.dp(this, 4), Ui.dp(this, 11));
        bottom.addView(input, Ui.weight(1));

        send = Ui.icon(this, R.drawable.ic_send, 0xFFB8BCC4, 48);
        send.setPadding(Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11));
        Ui.clickableRound(send, 0x1A000000);
        send.setOnClickListener(v -> send());
        bottom.addView(send);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                boolean has = s.toString().trim().length() > 0;
                send.setImageTintList(ColorStateList.valueOf(has ? Ui.BLUE : 0xFFB8BCC4));
            }
        });

        LinearLayout bottomWrap = Ui.vbox(this);
        bottomWrap.addView(Ui.divider(this, 0));
        bottomWrap.addView(bottom);
        root.addView(bottomWrap);

        setContentView(root);
        scrollDown();
    }

    private void send() {
        // зафиксировать слово, которое клавиатура ещё «дописывает»
        input.clearComposingText();
        String t = input.getText().toString().trim();
        if (t.isEmpty()) return;
        input.setText("");
        store.addMessage(id, true, t);
        renderMessages();
        scrollDown();
    }

    // ---------------------------------------------------------------- отрисовка
    private void renderMessages() {
        msgs.removeAllViews();
        List<Store.Message> list = store.messages(id);
        if (list.isEmpty()) {
            emptyChat();
            return;
        }
        int lastDay = -1;
        for (int i = 0; i < list.size(); i++) {
            Store.Message m = list.get(i);
            int day = dayKey(m.time);
            if (day != lastDay) {
                lastDay = day;
                dateChip(day == dayKey(System.currentTimeMillis()) ? "Сегодня" : Store.time(m.time));
            }
            Store.Message prev = i > 0 ? list.get(i - 1) : null;
            Store.Message next = i + 1 < list.size() ? list.get(i + 1) : null;
            boolean firstInGroup = prev == null || prev.out != m.out || dayKey(prev.time) != day;
            boolean lastInGroup = next == null || next.out != m.out || dayKey(next.time) != day;
            bubble(m, i, firstInGroup, lastInGroup);
        }
    }

    private static int dayKey(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(Calendar.YEAR) * 400 + c.get(Calendar.DAY_OF_YEAR);
    }

    private void emptyChat() {
        LinearLayout e = Ui.vbox(this);
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setBackground(Ui.round(0x29000000, Ui.dp(this, 16)));
        e.setPadding(Ui.dp(this, 22), Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 18));
        boolean saved = Store.SAVED.equals(id);
        TextView t = Ui.text(this, saved ? "Избранное" : "Сообщений пока нет", 16, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        e.addView(t);
        TextView d = Ui.text(this, saved
                ? "Сохраняй сюда заметки,\nссылки и важные мысли."
                : "Напиши что-нибудь, чтобы\nначать переписку.", 14, 0xE6FFFFFF, false);
        d.setGravity(Gravity.CENTER);
        d.setPadding(0, Ui.dp(this, 6), 0, 0);
        e.addView(d);
        LinearLayout.LayoutParams p = Ui.lp(Ui.WRAP, Ui.WRAP);
        p.gravity = Gravity.CENTER;
        LinearLayout holder = Ui.vbox(this);
        holder.setGravity(Gravity.CENTER);
        holder.addView(e, p);
        msgs.addView(holder, new LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(this, 360)));
    }

    private void dateChip(String text) {
        TextView n = Ui.text(this, text, 13, Color.WHITE, true);
        n.setBackground(Ui.round(0x33000000, Ui.dp(this, 12)));
        n.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        LinearLayout.LayoutParams p = Ui.lp(Ui.WRAP, Ui.WRAP);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.topMargin = Ui.dp(this, 8);
        p.bottomMargin = Ui.dp(this, 6);
        msgs.addView(n, p);
    }

    private void bubble(Store.Message m, int index, boolean first, boolean last) {
        float big = Ui.dp(this, 17), small = Ui.dp(this, 5);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(m.out ? Ui.BUBBLE_OUT : Ui.BUBBLE_IN);
        // углы: левый-верх, правый-верх, правый-низ, левый-низ
        // со стороны отправителя углы внутри группы сообщений меньше
        float tl, tr, br, bl;
        if (m.out) {
            tl = big; bl = big;
            tr = first ? big : small;
            br = small;
        } else {
            tr = big; br = big;
            tl = first ? big : small;
            bl = small;
        }
        bg.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});

        LinearLayout b = Ui.vbox(this);
        b.setBackground(bg);
        b.setPadding(Ui.dp(this, 11), Ui.dp(this, 6), Ui.dp(this, 9), Ui.dp(this, 5));

        TextView t = Ui.text(this, m.text, 16, Ui.TEXT, false);
        t.setMaxWidth(maxBubble - Ui.dp(this, 20));
        t.setLineSpacing(0, 1.08f);
        b.addView(t, Ui.lp(Ui.WRAP, Ui.WRAP));

        LinearLayout meta = Ui.hbox(this);
        TextView time = Ui.text(this, Store.clock(m.time), 11.5f, m.out ? 0xFF6B76C9 : Ui.GRAY, false);
        meta.addView(time);
        if (m.out) {
            ImageView tick = Ui.icon(this, R.drawable.ic_done_all, 0xFF6B76C9, 16);
            LinearLayout.LayoutParams tp = Ui.lp(Ui.dp(this, 16), Ui.dp(this, 16));
            tp.leftMargin = Ui.dp(this, 3);
            meta.addView(tick, tp);
        }
        LinearLayout.LayoutParams mp = Ui.lp(Ui.WRAP, Ui.WRAP);
        mp.gravity = Gravity.END;
        mp.topMargin = Ui.dp(this, 1);
        b.addView(meta, mp);

        b.setOnLongClickListener(v -> { messageMenu(m, index); return true; });

        LinearLayout.LayoutParams p = Ui.lp(Ui.WRAP, Ui.WRAP);
        p.gravity = m.out ? Gravity.END : Gravity.START;
        p.topMargin = first ? Ui.dp(this, 6) : Ui.dp(this, 2);
        b.setElevation(Ui.dp(this, 0.7f));
        msgs.addView(b, p);
    }

    private void messageMenu(Store.Message m, int index) {
        new AlertDialog.Builder(this)
                .setItems(new String[]{"Копировать", "Удалить"}, (d, w) -> {
                    if (w == 0) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("telegaq", m.text));
                        Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show();
                    } else {
                        store.deleteMessage(id, index);
                        renderMessages();
                    }
                })
                .show();
    }

    private void scrollDown() {
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }
}
