package com.yoav.atomic;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The widget's book icon: a small list of this week's articles; a tap opens one in the reader. */
public class ArticleListActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("");
        String[] urls = getIntent().getStringArrayExtra("urls");
        String[] names = getIntent().getStringArrayExtra("names");
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(p, p, p, p);
        TextView head = new TextView(this);
        head.setText("כתבות השבוע");
        head.setTextSize(20);
        head.setGravity(Gravity.START);
        box.addView(head);
        if (urls != null && names != null) {
            for (int i = 0; i < urls.length && i < names.length; i++) {
                final String url = urls[i], name = names[i];
                Button b = new Button(this);
                b.setAllCaps(false);
                b.setText(name + (Articles.saved(this, url) ? "  ✓" : "  (לא שמור)"));
                b.setOnClickListener(v -> {
                    startActivity(Articles.open(this, url, name));
                    finish();
                });
                box.addView(b);
            }
        }
        setContentView(box);
    }
}
