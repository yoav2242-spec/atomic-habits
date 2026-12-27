package com.yoav.atomic;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The widget's book icon: a small list of this week's articles; a tap opens one in the reader. */
public class ArticleListActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String[] urls = getIntent().getStringArrayExtra("urls");
        String[] names = getIntent().getStringArrayExtra("names");
        int p = Ui.dp(this, 18);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(p, p, p, p);
        TextView head = new TextView(this);
        head.setText("כתבות השבוע");
        head.setTextSize(20);
        head.setTypeface(head.getTypeface(), Typeface.BOLD);
        head.setTextColor(getColor(R.color.w_ink));
        head.setGravity(Gravity.START);
        box.addView(head);
        if (urls != null && names != null) {
            for (int i = 0; i < urls.length && i < names.length; i++) {
                final String url = urls[i], name = names[i];
                TextView row = Ui.pill(this, name + (Articles.saved(this, url) ? "  ✓" : "  (לא שמור)"));
                row.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
                row.setOnClickListener(v -> {
                    startActivity(Articles.open(this, url, name));
                    finish();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = Ui.dp(this, 10);
                box.addView(row, lp);
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.card(this, R.color.w_card, 28));
        scroll.addView(box);
        setContentView(scroll);
        getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9), -2);
    }
}
