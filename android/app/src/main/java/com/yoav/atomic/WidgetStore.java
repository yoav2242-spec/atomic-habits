package com.yoav.atomic;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/**
 * What the home-screen widget shows, kept on the phone. The website writes today's list here; a tap on the
 * widget updates it at once and leaves a note ("tap") for the website to turn into a real check-in.
 */
final class WidgetStore {
    private static final String PREFS = "atomic_widget";
    private static final String SNAPSHOT = "snapshot";
    private static final String TAPS = "taps";

    private WidgetStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String today() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** 0 = Sunday ... 6 = Saturday, like the website. */
    private static int weekday() {
        return Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1;
    }

    /** The list for today. After midnight (app not opened yet) it starts a fresh day on its own. */
    static synchronized JSONObject load(Context c) {
        try {
            String raw = prefs(c).getString(SNAPSHOT, null);
            if (raw == null) return empty();
            JSONObject snap = new JSONObject(raw);
            if (!today().equals(snap.optString("date"))) {
                snap = newDay(snap);
                prefs(c).edit().putString(SNAPSHOT, snap.toString()).apply();
            }
            return snap;
        } catch (JSONException e) {
            return empty();
        }
    }

    private static JSONObject empty() {
        JSONObject o = new JSONObject();
        try {
            o.put("date", today());
            o.put("items", new JSONArray());
        } catch (JSONException ignored) {}
        return o;
    }

    private static JSONObject newDay(JSONObject old) throws JSONException {
        int wd = weekday();
        JSONArray out = new JSONArray();
        JSONArray items = old.optJSONArray("items");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.getJSONObject(i);
                JSONArray days = it.optJSONArray("days");
                if (days != null && days.length() > 0) {
                    boolean on = false;
                    for (int d = 0; d < days.length(); d++) if (days.getInt(d) == wd) on = true;
                    if (!on) continue;
                }
                // A new week (Monday) starts the weekly count again.
                if (it.optBoolean("weekly") && wd == 1) it.put("weekDone", 0);
                it.put("count", 0);
                it.put("done", it.optBoolean("weekly") && it.optInt("weekDone") >= it.optInt("weekTimes", 1));
                out.put(it);
            }
        }
        JSONObject snap = new JSONObject();
        snap.put("date", today());
        snap.put("items", out);
        return snap;
    }

    /** Called by the website: today's list. Taps not yet taken are laid on top so none is lost. */
    static synchronized void save(Context c, String json) throws JSONException {
        JSONObject snap = new JSONObject(json);
        JSONArray pending = new JSONArray(prefs(c).getString(TAPS, "[]"));
        for (int i = 0; i < pending.length(); i++) {
            JSONObject t = pending.getJSONObject(i);
            if (snap.optString("date").equals(t.optString("date"))) applyTap(snap, t.optString("id"));
        }
        prefs(c).edit().putString(SNAPSHOT, snap.toString()).apply();
        refreshAll(c);
    }

    /** Tick one habit on the widget. Returns false when it was already done (nothing changes). */
    static synchronized boolean tap(Context c, String id) {
        try {
            JSONObject snap = load(c);
            if (!applyTap(snap, id)) return false;
            JSONArray pending = new JSONArray(prefs(c).getString(TAPS, "[]"));
            pending.put(new JSONObject().put("id", id).put("date", snap.optString("date")));
            prefs(c).edit().putString(SNAPSHOT, snap.toString()).putString(TAPS, pending.toString()).apply();
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    private static boolean applyTap(JSONObject snap, String id) throws JSONException {
        JSONArray items = snap.optJSONArray("items");
        if (items == null) return false;
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.getJSONObject(i);
            if (!id.equals(it.optString("id"))) continue;
            if (it.optBoolean("done")) return false;
            double count = it.optDouble("count", 0) + Math.max(1, it.optDouble("step", 1));
            it.put("count", count);
            if (count >= Math.max(1, it.optDouble("target", 1))) {
                it.put("done", true);
                if (it.optBoolean("weekly")) it.put("weekDone", it.optInt("weekDone") + 1);
            }
            return true;
        }
        return false;
    }

    /** The website takes the taps (and they are cleared). */
    static synchronized JSONArray takeTaps(Context c) {
        try {
            JSONArray pending = new JSONArray(prefs(c).getString(TAPS, "[]"));
            prefs(c).edit().putString(TAPS, "[]").apply();
            return pending;
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static void refreshAll(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(c, AtomicWidgetProvider.class));
        if (ids.length == 0) return;
        AtomicWidgetProvider.render(c, mgr, ids);
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.w_list);
    }
}
