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
        return factory(getApplicationContext());
    }

    static RemoteViewsFactory factory(Context c) {
        return new Factory(c);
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
            AtomicWidgetProvider.color(ctx, v, R.id.w_name, done ? R.color.w_muted : R.color.w_ink);

            // The small line under the name: "1600 / 2400 ml", "2 / 3", or the week's count and streak.
            boolean weekly = it.optBoolean("weekly");
            String unit = it.optString("unit");
            double target = Math.max(1, it.optDouble("target", 1));
            String meta = "";
            if (weekly) meta = it.optInt("weekDone") + " / " + it.optInt("weekTimes");
            else if (!unit.isEmpty() || target > 1) meta = (num(it.optDouble("count", 0)) + " / " + num(target) + " " + unit).trim();
            int streak = weekly ? it.optInt("streak") : 0;
            v.setTextViewText(R.id.w_meta, meta);
            v.setTextViewText(R.id.w_streak, String.valueOf(streak));
            v.setViewVisibility(R.id.w_meta_row, meta.isEmpty() ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.w_flame, streak > 0 ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.w_streak, streak > 0 ? View.VISIBLE : View.GONE);

            // To do: raised clay with an open ring. Done: pressed flat, the circle filled and ticked.
            v.setInt(R.id.w_card, "setBackgroundResource", done ? R.drawable.widget_row_done : R.drawable.widget_row);
            v.setViewVisibility(R.id.w_ring, done ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.w_shine, done ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.w_check, done ? View.VISIBLE : View.GONE);
            // Each habit's own pastel washes over the card, a little stronger once it is done.
            v.setInt(R.id.w_tint, "setColorFilter", color);
            v.setInt(R.id.w_tint, "setImageAlpha", done ? 70 : 38);
            v.setInt(R.id.w_ring, "setColorFilter", color);
            v.setInt(R.id.w_fill, "setColorFilter", color);
            v.setInt(R.id.w_fill, "setImageAlpha", done ? 255 : 46);
            v.setContentDescription(R.id.w_row, it.optString("name") + (meta.isEmpty() ? "" : ", " + meta)
                + ctx.getString(done ? R.string.widget_row_done : R.string.widget_row_todo));

            Intent fill = new Intent().putExtra(WidgetTapReceiver.EXTRA_ID, it.optString("id"));
            v.setOnClickFillInIntent(R.id.w_row, fill);

            // A small book when this habit has reading this week: opens the offline reader's list.
            JSONArray arts = it.optJSONArray("articles");
            boolean reads = arts != null && arts.length() > 0;
            v.setViewVisibility(R.id.w_read, reads ? View.VISIBLE : View.GONE);
            if (reads) v.setOnClickFillInIntent(R.id.w_read, new Intent().putExtra(WidgetTapReceiver.EXTRA_READ, it.optString("id")));
            return v;
        }
    }
}
