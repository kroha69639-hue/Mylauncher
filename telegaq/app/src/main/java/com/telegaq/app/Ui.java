package com.telegaq.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Помощники для экранов telegaq: цвета, шрифты, иконки, общие элементы. */
public final class Ui {

    public static final int BLUE = 0xFF5B6CF0;
    public static final int BLUE_DARK = 0xFF4A59D8;
    public static final int TEXT = 0xFF111317;
    public static final int GRAY = 0xFF8C9096;
    public static final int ICON_GRAY = 0xFF7E848C;
    public static final int LINE = 0xFFEBECEF;
    public static final int SECTION = 0xFFF2F3F6;
    public static final int BG_CHAT = 0xFFE9ECF5;
    public static final int BUBBLE_OUT = 0xFFDDE2FF;
    public static final int BUBBLE_IN = 0xFFFFFFFF;
    public static final int RED = 0xFFE5484D;
    public static final int GREEN = 0xFF30A46C;

    public static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    private static final int[] AVATAR_COLORS = {
            0xFFE5737A, 0xFFF0A46B, 0xFF9C8CE8, 0xFF6CBF6A,
            0xFF5DBFC4, 0xFF5E9FE0, 0xFFE57AAE
    };

    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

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

    /** Эффект нажатия на белом фоне (строки списков). */
    public static void clickable(View v) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x14000000),
                new ColorDrawable(Color.WHITE), null));
        v.setClickable(true);
    }

    /** Круглый эффект нажатия без фона (иконки в шапке). */
    public static void clickableRound(View v, int rippleColor) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), null, circle(Color.WHITE)));
        v.setClickable(true);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(medium ? MEDIUM : REGULAR);
        t.setIncludeFontPadding(true);
        return t;
    }

    public static ImageView icon(Context c, int res, int color, int sizeDp) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(color));
        i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int s = dp(c, sizeDp);
        i.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return i;
    }

    public static TextView button(Context c, String s) {
        TextView b = text(c, s, 16, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setAllCaps(false);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                round(BLUE, dp(c, 10)), null));
        b.setClickable(true);
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        return b;
    }

    public static TextView flatButton(Context c, String s, int color) {
        TextView b = text(c, s, 15, color, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x14000000), null,
                round(Color.WHITE, dp(c, 8))));
        b.setClickable(true);
        return b;
    }

    /** Поле ввода с линией снизу, как в обычных Android-приложениях. */
    public static EditText input(Context c, String hint, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFFA9ADB3);
        e.setTypeface(REGULAR);
        e.setSingleLine(true);
        e.setInputType(inputType == 0 ? InputType.TYPE_CLASS_TEXT : inputType);
        e.setBackgroundTintList(ColorStateList.valueOf(BLUE));
        e.setPadding(dp(c, 2), dp(c, 12), dp(c, 2), dp(c, 12));
        return e;
    }

    public static int avatarColor(String key) {
        int h = key == null ? 0 : (key.hashCode() & 0x7fffffff);
        return AVATAR_COLORS[h % AVATAR_COLORS.length];
    }

    public static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] p = name.trim().split("\\s+");
        String r = p[0].substring(0, 1);
        if (p.length > 1 && !p[1].isEmpty()) r += p[1].substring(0, 1);
        return r.toUpperCase();
    }

    /** Аватар с инициалами. */
    public static TextView avatar(Context c, String name, String key, int sizeDp) {
        TextView a = text(c, initials(name), sizeDp * 0.36f, Color.WHITE, true);
        a.setGravity(Gravity.CENTER);
        a.setBackground(circle(avatarColor(key)));
        int s = dp(c, sizeDp);
        a.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return a;
    }

    /** Аватар с иконкой (Избранное и т.п.). */
    public static ImageView avatarIcon(Context c, int res, int bg, int sizeDp) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        i.setBackground(circle(bg));
        int pad = (int) (dp(c, sizeDp) * 0.26f);
        i.setPadding(pad, pad, pad, pad);
        int s = dp(c, sizeDp);
        i.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return i;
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
        return new LinearLayout.LayoutParams(0, WRAP, w);
    }

    public static View divider(Context c, int leftDp) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(c, 0.6f)));
        p.leftMargin = dp(c, leftDp);
        v.setLayoutParams(p);
        return v;
    }

    /** Шапка экрана. */
    public static LinearLayout topBar(Context c, String title, String subtitle,
                                      View.OnClickListener onBack) {
        LinearLayout bar = hbox(c);
        bar.setBackgroundColor(BLUE);
        bar.setElevation(dp(c, 3));
        bar.setPadding(dp(c, 4), 0, dp(c, 4), 0);
        bar.setLayoutParams(lp(MATCH, dp(c, 56)));
        if (onBack != null) {
            bar.addView(barIcon(c, R.drawable.ic_back, onBack));
        } else {
            View sp = new View(c);
            sp.setLayoutParams(lp(dp(c, 14), 1));
            bar.addView(sp);
        }
        LinearLayout titles = vbox(c);
        titles.setLayoutParams(weight(1));
        titles.setPadding(dp(c, 4), 0, 0, 0);
        TextView t = text(c, title, 19, Color.WHITE, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(t);
        if (subtitle != null) {
            TextView s = text(c, subtitle, 13.5f, 0xCCFFFFFF, false);
            s.setTag("subtitle");
            s.setSingleLine(true);
            titles.addView(s);
        }
        bar.addView(titles);
        return bar;
    }

    public static ImageView barIcon(Context c, int res, View.OnClickListener l) {
        ImageView i = icon(c, res, Color.WHITE, 48);
        i.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        clickableRound(i, 0x33FFFFFF);
        i.setOnClickListener(l);
        return i;
    }
}
