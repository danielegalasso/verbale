package it.verbale;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Aspetto comune delle schermate. I colori stanno in res/values e res/values-night. */
final class Ui {
    static final int PRIMARY = 0, SECONDARY = 1, QUIET = 2, DANGER = 3;

    static int dp(Activity a, int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    static LinearLayout column(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static TextView text(Activity a, String s, int size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(a.getColor(color));
        return t;
    }

    static void medium(TextView t) { t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); }

    static GradientDrawable box(Activity a, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(a, radius));
        return d;
    }

    static void clickable(Activity a, View v, GradientDrawable background, View.OnClickListener l) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf((a.getColor(R.color.muted) & 0xFFFFFF) | 0x33000000),
                background, box(a, 0xFFFFFFFF, 12)));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(l);
    }

    static TextView button(Activity a, String label, int style, View.OnClickListener l) {
        int color = style == PRIMARY ? R.color.bg : style == DANGER ? R.color.signal : R.color.ink;
        TextView b = text(a, label, 15, color);
        medium(b);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(a, 48));
        b.setPadding(dp(a, 14), dp(a, 8), dp(a, 14), dp(a, 8));
        GradientDrawable bg = box(a, 0, 12);
        if (style == PRIMARY) bg.setColor(a.getColor(R.color.ink));
        if (style == SECONDARY) bg.setStroke(dp(a, 1), a.getColor(R.color.muted));
        clickable(a, b, bg, l);
        return b;
    }

    /** Tasto con l'icona sopra e la scritta sotto. Il contenuto si imposta con icon(). */
    static TextView iconButton(Activity a, View.OnClickListener l) {
        TextView b = button(a, "", QUIET, l);
        b.setTextSize(13);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(dp(a, 4), dp(a, 6), dp(a, 4), dp(a, 6));
        b.setCompoundDrawablePadding(dp(a, 4));
        return b;
    }

    static void icon(Activity a, TextView b, int drawable, String label) {
        b.setText(label);
        b.setCompoundDrawablesWithIntrinsicBounds(0, drawable, 0, 0);
    }

    static LinearLayout.LayoutParams wide(Activity a, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(a, top);
        return p;
    }

    static LinearLayout.LayoutParams share(Activity a, int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = dp(a, left);
        return p;
    }

    static final String[] CODES = {"it", "en", "de", "fr", "es", "auto"};
    static final String[] NAMES = {"Italiano", "Inglese", "Tedesco", "Francese", "Spagnolo", "Automatica"};

    static String languageName(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return NAMES[i];
        return code;
    }
}
