package com.yoav.atomic;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

/** The app's soft cards for the few native screens; the colours follow the phone's light or dark mode. */
final class Ui {
    private Ui() {}

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable card(Context c, int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(c.getColor(color));
        g.setCornerRadius(dp(c, radius));
        g.setStroke(dp(c, 1), c.getColor(R.color.w_edge));
        return g;
    }

    /** A rounded, tappable piece of text, used instead of the system's buttons. */
    static TextView pill(Context c, CharSequence text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(c.getColor(R.color.w_ink));
        t.setBackground(card(c, R.color.w_card_top, 18));
        t.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        t.setMinHeight(dp(c, 48));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }
}
