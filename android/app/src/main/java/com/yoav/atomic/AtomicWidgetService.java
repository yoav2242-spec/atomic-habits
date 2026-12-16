package com.yoav.atomic;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Feeds the widget's scrolling list. */
public class AtomicWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context ctx;
        private JSONArray items = new JSONArray();

        Factory(Context c) {
            ctx = c;
        }

        @Override public void onCreate() {}
        @Override public void onDestroy() {}

        @Override
        public void onDataSetChanged() {
            JSONArray a = WidgetStore.load(ctx).optJSONArray("items");
            items = a == null ? new JSONArray() : a;
        }

        @Override public int getCount() { return items.length(); }
        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public boolean hasStableIds() { return true; }
        @Override public long getItemId(int i) {
            JSONObject it = items.optJSONObject(i);
            return it == null ? i : it.optString("id").hashCode();
        }

        private static String num(double d) {
            return d == Math.rint(d) ? String.format(Locale.US, "%d", (long) d) : String.format(Locale.US, "%.1f", d);
        }

        @Override
        public RemoteViews getViewAt(int i) {
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_item);
            JSONObject it = items.optJSONObject(i);
            if (it == null) return v;
            boolean done = it.optBoolean("done");
            int color;
            try {
                color = Color.parseColor(it.optString("color", "#7fb69b"));
            } catch (IllegalArgumentException e) {
                color = Color.parseColor("#7fb69b");
            }

            SpannableString name = new SpannableString(it.optString("name"));
            if (done) name.setSpan(new StrikethroughSpan(), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setCharSequence(R.id.w_name, "setText", name);
            int ink = ctx.getResources().getColor(done ? R.color.w_muted : R.color.w_ink);
            v.setTextColor(R.id.w_name, ink);
            v.setTextColor(R.id.w_meta, ctx.getResources().getColor(R.color.w_muted));

            // Small facts on the right: "1600/2400 ml", "2/3", or the week's count and streak.
            String meta = "";
            double target = Math.max(1, it.optDouble("target", 1));
            if (it.optBoolean("weekly")) {
                meta = it.optInt("weekDone") + "/" + it.optInt("weekTimes");
                if (it.optInt("streak") > 0) meta += "  🔥" + it.optInt("streak");
            } else if (!it.optString("unit").isEmpty()) {
                meta = num(it.optDouble("count", 0)) + "/" + num(target) + " " + it.optString("unit");
            } else if (target > 1) {
                meta = num(it.optDouble("count", 0)) + "/" + num(target);
            }
            v.setTextViewText(R.id.w_meta, meta);
            v.setViewVisibility(R.id.w_meta, meta.isEmpty() ? View.GONE : View.VISIBLE);

            v.setViewVisibility(R.id.w_ring, done ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.w_fill, done ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.w_check, done ? View.VISIBLE : View.GONE);
            v.setInt(R.id.w_ring, "setColorFilter", color);
            v.setInt(R.id.w_fill, "setColorFilter", color);

            Intent fill = new Intent().putExtra(WidgetTapReceiver.EXTRA_ID, it.optString("id"));
            v.setOnClickFillInIntent(R.id.w_row, fill);
            return v;
        }
    }
}
