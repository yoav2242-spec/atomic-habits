package com.yoav.atomic;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** The home-screen widget: today's habits as a tick list. */
public class AtomicWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        render(context, mgr, ids);
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.w_list);
    }

    /** Also runs when the date or time zone changes, so a new day shows up without opening the app. */
    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String a = intent.getAction();
        if (Intent.ACTION_DATE_CHANGED.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
            WidgetStore.refreshAll(context);
        }
    }

    static void render(Context c, AppWidgetManager mgr, int[] ids) {
        JSONObject snap = WidgetStore.load(c);
        JSONArray items = snap.optJSONArray("items");
        int total = items == null ? 0 : items.length();
        int done = 0;
        for (int i = 0; i < total; i++) if (items.optJSONObject(i).optBoolean("done")) done++;
        boolean all = total > 0 && done == total;

        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), flags);
        // The list rows share one template; each row adds its habit's id. It must be mutable for that.
        int tapFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent tap = PendingIntent.getBroadcast(c, 1, new Intent(c, WidgetTapReceiver.class).setAction(WidgetTapReceiver.ACTION_TAP), tapFlags);

        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_atomic);
            v.setTextViewText(R.id.w_count, total == 0 ? "" : done + "/" + total);
            v.setViewVisibility(R.id.w_all_done, all ? android.view.View.VISIBLE : android.view.View.GONE);
            v.setOnClickPendingIntent(R.id.w_header, open);
            v.setOnClickPendingIntent(R.id.w_empty, open);

            Intent svc = new Intent(c, AtomicWidgetService.class);
            svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            v.setRemoteAdapter(R.id.w_list, svc);
            v.setEmptyView(R.id.w_list, R.id.w_empty);
            v.setPendingIntentTemplate(R.id.w_list, tap);
            mgr.updateAppWidget(id, v);
        }
    }
}
