package com.telegaq.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Маленькие помощники, чтобы собирать экраны кодом в стиле telegaq. */
public final class Ui {

    public static final int BLUE = 0xFF5B6CF0;
    public static final int BLUE_DARK = 0xFF4A59D8;
    public static final int TEXT = 0xFF000000;
    public static final int GRAY = 0xFF8A8A8E;
    public static final int LINE = 0xFFE7E7EA;
    public static final int BG_CHAT = 0xFFDCE8F3;
    public static final int BUBBLE_OUT = 0xFFE1FFC7;
    public static final int BUBBLE_IN = 0xFFFFFFFF;
    public static final int RED = 0xFFE53935;
    public static final int GREEN = 0xFF4CAF50;

    private static final int[] AVATAR_COLORS = {
            0xFFE17076, 0xFFFAA774, 0xFFA695E7, 0xFF7BC862,
            0xFF6EC9CB, 0xFF65AADD, 0xFFEE7AAE
    };

    private Ui() {}

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Эффект нажатия для строк списка. */
    public static void clickable(View v) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),
                null, new android.graphics.drawable.ColorDrawable(Color.WHITE)));
        v.setClickable(true);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    public static TextView button(Context c, String s) {
        TextView b = text(c, s, 16, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setAllCaps(false);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                round(BLUE, dp(c, 12)), null));
        b.setClickable(true);
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        return b;
    }

    public static EditText input(Context c, String hint, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setTextColor(TEXT);
        e.setHintTextColor(GRAY);
        e.setSingleLine(true);
        e.setInputType(inputType == 0 ? InputType.TYPE_CLASS_TEXT : inputType);
        GradientDrawable g = round(0xFFF3F4F6, dp(c, 12));
        e.setBackground(g);
        e.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return e;
    }

    public static int avatarColor(String key) {
        int h = key == null ? 0 : Math.abs(key.hashCode());
        return AVATAR_COLORS[h % AVATAR_COLORS.length];
    }

    public static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] p = name.trim().split("\\s+");
        String r = p[0].substring(0, 1);
        if (p.length > 1 && !p[1].isEmpty()) r += p[1].substring(0, 1);
        return r.toUpperCase();
    }

    /** Круглая аватарка с инициалами (или эмодзи). */
    public static TextView avatar(Context c, String name, String key, int sizeDp, String emoji) {
        TextView a = text(c, emoji != null ? emoji : initials(name), sizeDp * 0.38f, Color.WHITE, true);
        a.setGravity(Gravity.CENTER);
        a.setBackground(circle(emoji != null ? BLUE : avatarColor(key)));
        int s = dp(c, sizeDp);
        a.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return a;
    }

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static View divider(Context c, int leftDp) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(c, 0.5f)));
        p.leftMargin = dp(c, leftDp);
        v.setLayoutParams(p);
        return v;
    }

    /** Синяя шапка экрана: [←] Заголовок/подзаголовок [иконка]. */
    public static LinearLayout topBar(Context c, String title, String subtitle,
                                      View.OnClickListener onBack) {
        LinearLayout bar = hbox(c);
        bar.setBackgroundColor(BLUE);
        bar.setPadding(dp(c, 4), 0, dp(c, 8), 0);
        bar.setLayoutParams(lp(MATCH, dp(c, 56)));
        if (onBack != null) {
            TextView back = text(c, "←", 24, Color.WHITE, false);
            back.setGravity(Gravity.CENTER);
            back.setLayoutParams(lp(dp(c, 48), dp(c, 48)));
            back.setOnClickListener(onBack);
            bar.addView(back);
        } else {
            View sp = new View(c);
            sp.setLayoutParams(lp(dp(c, 12), 1));
            bar.addView(sp);
        }
        LinearLayout titles = vbox(c);
        titles.setLayoutParams(weight(1));
        TextView t = text(c, title, 19, Color.WHITE, true);
        t.setSingleLine(true);
        titles.addView(t);
        if (subtitle != null) {
            TextView s = text(c, subtitle, 13, 0xDDFFFFFF, false);
            s.setTag("subtitle");
            titles.addView(s);
        }
        bar.addView(titles);
        return bar;
    }

    public static TextView barIcon(Context c, String icon, View.OnClickListener l) {
        TextView i = text(c, icon, 21, Color.WHITE, false);
        i.setGravity(Gravity.CENTER);
        i.setLayoutParams(lp(dp(c, 48), dp(c, 48)));
        i.setOnClickListener(l);
        return i;
    }
}
