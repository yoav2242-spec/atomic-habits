package com.yoav.atomic;

import android.content.Context;
import android.content.Intent;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

/** Supplies the widget's scrolling list, one row per habit. */
public class HabitWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    private static final class Factory implements RemoteViewsFactory {
        private static final int TEXT = 0xFFEDEFEA;
        private static final int MUTED = 0xFF9AA39C;
        private final Context context;
        private List<WidgetStore.Row> rows = new ArrayList<>();

        Factory(Context context) { this.context = context; }

        @Override public void onCreate() {}
        @Override public void onDestroy() {}

        @Override
        public void onDataSetChanged() {
            rows = WidgetStore.load(context).rows;
        }

        @Override public int getCount() { return rows.size(); }

        /** Done habits fade a bit: same colors, less opaque. */
        private static int faded(int color, boolean done) {
            return done ? (color & 0x00FFFFFF) | 0x73000000 : color;
        }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_habit_row);
            if (position >= rows.size()) return v;
            WidgetStore.Row r = rows.get(position);
            boolean done = r.ticked();

            SpannableString name = new SpannableString(r.name);
            if (done) name.setSpan(new StrikethroughSpan(), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setTextViewText(R.id.row_name, name);
            v.setTextColor(R.id.row_name, faded(TEXT, done));
            v.setTextViewText(R.id.row_emoji, r.emoji);
            v.setTextColor(R.id.row_emoji, faded(TEXT, done));

            v.setTextViewText(R.id.row_meta, r.meta);
            v.setTextColor(R.id.row_meta, faded(MUTED, done));
            v.setViewVisibility(R.id.row_meta, r.meta.isEmpty() ? View.GONE : View.VISIBLE);

            // The check: an empty ring in the habit's color, or a filled circle with a V when done.
            v.setInt(R.id.row_ring, "setColorFilter", r.color);
            v.setViewVisibility(R.id.row_ring, done ? View.GONE : View.VISIBLE);
            v.setInt(R.id.row_fill, "setColorFilter", faded(r.color, done));
            v.setViewVisibility(R.id.row_fill, done ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.row_mark, done ? View.VISIBLE : View.GONE);

            v.setOnClickFillInIntent(R.id.row_root, new Intent().putExtra(WidgetActionReceiver.EXTRA_HABIT, r.id));
            return v;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position < rows.size() ? rows.get(position).id.hashCode() : position; }
        @Override public boolean hasStableIds() { return true; }
    }
}
