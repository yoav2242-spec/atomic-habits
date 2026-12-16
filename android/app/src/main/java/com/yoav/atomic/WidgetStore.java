package com.yoav.atomic;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * What the home screen widget shows, kept on the phone outside the web page.
 * - "data": the app's latest list of build habits (sent by the page after every change).
 * - "taps": ticks made on the widget that the page hasn't saved yet, by `habitId_date`. Each holds the
 *   day's new total, so the page can apply them in any order, even twice.
 * The widget shows data + taps, worked out for the phone's own today, so it moves to a new day at
 * midnight even if the app isn't opened.
 */
final class WidgetStore {
    private static final String PREFS = "atomic_widget";
    private static final Object LOCK = new Object();

    static final class Row {
        String id, name, emoji, unit, meta;
        int color, count, target, step, weekDone, times, streak;
        boolean weekly, doneToday, weekGoal;

        /** Shown ticked: done today, or a weekly habit whose goal for the week is already met. */
        boolean ticked() { return doneToday || weekGoal; }
    }

    static final class View {
        boolean hasData;
        final List<Row> rows = new ArrayList<>();
        int ticked() { int n = 0; for (Row r : rows) if (r.ticked()) n++; return n; }
        boolean allDone() { return hasData && ticked() == rows.size(); }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String today() {
        Calendar c = Calendar.getInstance();
        return key(c);
    }

    private static String key(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** Monday of this week, as the app counts weeks. */
    private static String weekStart() {
        Calendar c = Calendar.getInstance();
        int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday 0 ... Sunday 6
        c.add(Calendar.DAY_OF_MONTH, -back);
        return key(c);
    }

    /** The page's new list; then forget the widget ticks it has saved (unless ticked again since). */
    static void save(Context c, String data, String ack) {
        synchronized (LOCK) {
            SharedPreferences p = prefs(c);
            JSONObject taps = taps(p);
            try {
                JSONArray list = new JSONArray(ack == null ? "[]" : ack);
                for (int i = 0; i < list.length(); i++) {
                    JSONObject a = list.getJSONObject(i);
                    JSONObject t = taps.optJSONObject(a.optString("key"));
                    if (t != null && t.optInt("count") == a.optInt("count")) taps.remove(a.optString("key"));
                }
            } catch (JSONException ignored) {
                // A bad ack only means the ticks are sent again, which is harmless.
            }
            p.edit().putString("data", data).putString("taps", taps.toString()).apply();
        }
    }

    static JSONArray pendingTaps(Context c) {
        synchronized (LOCK) {
            JSONObject taps = taps(prefs(c));
            JSONArray out = new JSONArray();
            Iterator<String> it = taps.keys();
            while (it.hasNext()) {
                JSONObject t = taps.optJSONObject(it.next());
                if (t != null) out.put(t);
            }
            return out;
        }
    }

    private static JSONObject taps(SharedPreferences p) {
        try {
            return new JSONObject(p.getString("taps", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    static View load(Context c) {
        synchronized (LOCK) {
            return build(prefs(c));
        }
    }

    private static View build(SharedPreferences p) {
        View v = new View();
        JSONObject data;
        try {
            data = new JSONObject(p.getString("data", ""));
        } catch (JSONException e) {
            return v;
        }
        v.hasData = true;
        JSONObject taps = taps(p);
        String today = today();
        boolean sameDay = today.equals(data.optString("today"));
        boolean sameWeek = weekStart().equals(data.optString("week_start"));
        int weekday = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1; // 0 = Sunday, like the app

        JSONArray habits = data.optJSONArray("habits");
        if (habits == null) return v;
        for (int i = 0; i < habits.length(); i++) {
            JSONObject h = habits.optJSONObject(i);
            if (h == null) continue;
            String kind = h.optString("kind", "daily");
            if ("weekdays".equals(kind) && !contains(h.optJSONArray("days"), weekday)) continue;

            Row r = new Row();
            r.id = h.optString("id");
            r.name = h.optString("name");
            r.emoji = h.optString("emoji");
            r.unit = h.optString("unit");
            r.color = parseColor(h.optString("color"));
            r.target = Math.max(1, h.optInt("target", 1));
            r.step = Math.max(1, h.optInt("step", 1));
            r.weekly = "weekly".equals(kind);
            r.times = h.optInt("times", 0);

            boolean snapDone = sameDay && h.optBoolean("done");
            JSONObject tap = taps.optJSONObject(r.id + "_" + today);
            if (tap != null) {
                r.count = tap.optInt("count");
                r.doneToday = r.count >= r.target;
            } else {
                r.count = sameDay ? h.optInt("count") : 0;
                r.doneToday = snapDone;
            }

            int wd = sameWeek ? h.optInt("week_done") : 0;
            if (snapDone) wd--;
            if (r.doneToday) wd++;
            r.weekDone = Math.max(0, wd);
            r.weekGoal = r.weekly && r.times > 0 && r.weekDone >= r.times;

            r.streak = h.optInt("streak");
            if (sameDay && "day".equals(h.optString("streak_unit"))) {
                if (r.doneToday && !snapDone) r.streak++;
                if (!r.doneToday && snapDone) r.streak = Math.max(0, r.streak - 1);
            }
            r.meta = meta(r);
            v.rows.add(r);
        }
        return v;
    }

    private static String meta(Row r) {
        List<String> parts = new ArrayList<>();
        if (r.target > 1) parts.add(r.count + "/" + r.target + (r.unit.isEmpty() ? "" : " " + r.unit));
        if (r.weekly && r.times > 0) parts.add(r.weekDone + "/" + r.times + " השבוע");
        if (r.streak > 0) parts.add("🔥" + r.streak);
        StringBuilder b = new StringBuilder();
        for (String s : parts) { if (b.length() > 0) b.append("  ·  "); b.append(s); }
        return b.toString();
    }

    /**
     * A tick on the widget. Not done yet: add one step (one bottle, one time). Done: undo the day.
     * Returns true when the habit is done after the tap.
     */
    static boolean tap(Context c, String habitId) {
        synchronized (LOCK) {
            SharedPreferences p = prefs(c);
            View v = build(p);
            Row row = null;
            for (Row r : v.rows) if (r.id.equals(habitId)) row = r;
            if (row == null) return false;
            int count = row.doneToday ? 0 : row.count + row.step;
            String today = today();
            JSONObject taps = taps(p);
            JSONObject t = new JSONObject();
            try {
                t.put("key", habitId + "_" + today).put("habit_id", habitId).put("date", today).put("count", count);
                taps.put(habitId + "_" + today, t);
            } catch (JSONException e) {
                return false;
            }
            p.edit().putString("taps", taps.toString()).apply();
            return count >= row.target;
        }
    }

    private static boolean contains(JSONArray a, int n) {
        if (a == null) return false;
        for (int i = 0; i < a.length(); i++) if (a.optInt(i, -1) == n) return true;
        return false;
    }

    private static int parseColor(String s) {
        try {
            return android.graphics.Color.parseColor(s);
        } catch (RuntimeException e) {
            return 0xFF7FB69B; // the app's sage
        }
    }

    private WidgetStore() {}
}
