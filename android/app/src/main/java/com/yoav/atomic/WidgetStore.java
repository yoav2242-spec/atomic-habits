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
    /** Ticks left by app version 1.2, which only noted "one more". */
    private static final String TAPS = "taps";
    private static final String CHANGES = "changes";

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
                it.put("today", false);
                it.remove("undo");
                it.put("done", it.optBoolean("weekly") && it.optInt("weekDone") >= it.optInt("weekTimes", 1));
                out.put(it);
            }
        }
        JSONObject snap = new JSONObject();
        snap.put("date", today());
        snap.put("items", out);
        return snap;
    }

    /** Called by the website: today's list. Changes not yet taken are laid on top so none is lost. */
    static synchronized void save(Context c, String json) throws JSONException {
        JSONObject snap = new JSONObject(json);
        WidgetLogic.overlay(snap, pending(c, CHANGES));
        prefs(c).edit().putString(SNAPSHOT, snap.toString()).apply();
        refreshAll(c);
    }

    /** A tap on the widget: tick, one step more, or take the tick back. */
    static synchronized WidgetLogic.Result tap(Context c, String id) {
        try {
            JSONObject snap = load(c);
            JSONArray changes = pending(c, CHANGES);
            WidgetLogic.Result r = WidgetLogic.tap(snap, changes, id);
            if (r != WidgetLogic.Result.NONE) {
                prefs(c).edit().putString(SNAPSHOT, snap.toString()).putString(CHANGES, changes.toString()).apply();
            }
            return r;
        } catch (JSONException e) {
            return WidgetLogic.Result.NONE;
        }
    }

    private static JSONArray pending(Context c, String key) {
        try {
            return new JSONArray(prefs(c).getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static JSONArray take(Context c, String key) {
        JSONArray out = pending(c, key);
        prefs(c).edit().putString(key, "[]").apply();
        return out;
    }

    /** The website takes the changes (and they are cleared). */
    static synchronized JSONArray takeChanges(Context c) {
        return take(c, CHANGES);
    }

    static synchronized JSONArray takeTaps(Context c) {
        return take(c, TAPS);
    }

    static void refreshAll(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(c, AtomicWidgetProvider.class));
        if (ids.length == 0) return;
        AtomicWidgetProvider.render(c, mgr, ids);
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.w_list);
    }
}
