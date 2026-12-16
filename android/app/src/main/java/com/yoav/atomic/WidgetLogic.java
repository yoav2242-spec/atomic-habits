package com.yoav.atomic;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What a tap on the widget does, without touching the phone (so it can be tested on its own).
 *
 * "items" is the list on screen. "changes" is what the website still has to save: at most one line per habit
 * per day, holding where the habit ended up (count) and where it started (base). Ticking and then unticking
 * ends where it started, so the line disappears and the website has nothing to do.
 */
final class WidgetLogic {
    enum Result { NONE, STEP, TICK, UNTICK }

    private WidgetLogic() {}

    private static double target(JSONObject it) {
        return Math.max(1, it.optDouble("target", 1));
    }

    private static double step(JSONObject it) {
        return Math.max(1, it.optDouble("step", 1));
    }

    /** Done today itself. A weekly habit can show as done because the week's goal was met on other days. */
    private static boolean today(JSONObject it) {
        if (it.has("today")) return it.optBoolean("today");
        return it.optBoolean("weekly") ? it.optDouble("count", 0) >= target(it) : it.optBoolean("done");
    }

    private static void set(JSONObject it, double count, boolean today) throws JSONException {
        boolean was = today(it);
        it.put("count", count);
        it.put("today", today);
        if (it.optBoolean("weekly")) {
            int week = Math.max(0, it.optInt("weekDone") + (today == was ? 0 : today ? 1 : -1));
            it.put("weekDone", week);
            it.put("done", today || week >= Math.max(1, it.optInt("weekTimes", 1)));
        } else {
            it.put("done", today);
        }
    }

    private static JSONObject find(JSONObject snap, String id) {
        JSONArray items = snap.optJSONArray("items");
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it != null && id.equals(it.optString("id"))) return it;
        }
        return null;
    }

    /** Tap: one step forward; on a ticked habit, take the tick back; again, tick it again. */
    static Result tap(JSONObject snap, JSONArray changes, String id) throws JSONException {
        JSONObject it = find(snap, id);
        if (it == null) return Result.NONE;
        double before = it.optDouble("count", 0);
        boolean wasToday = today(it);
        JSONObject undo = it.optJSONObject("undo");
        Result result;
        if (wasToday) {
            // Back to just below the goal: one bottle less, not an empty day.
            double count = before;
            while (count >= target(it)) count -= step(it);
            it.put("undo", new JSONObject().put("count", before));
            set(it, Math.max(0, count), false);
            result = Result.UNTICK;
        } else if (undo != null) {
            it.remove("undo");
            set(it, undo.optDouble("count", target(it)), true);
            result = Result.TICK;
        } else if (it.optBoolean("done")) {
            return Result.NONE; // the week's goal was met on other days: nothing of today to take back
        } else {
            double count = before + step(it);
            set(it, count, count >= target(it));
            result = today(it) ? Result.TICK : Result.STEP;
        }
        note(changes, id, snap.optString("date"), before, wasToday, it.optDouble("count"), today(it));
        return result;
    }

    private static void note(JSONArray changes, String id, String date, double base, boolean baseToday, double count, boolean today) throws JSONException {
        for (int i = 0; i < changes.length(); i++) {
            JSONObject c = changes.getJSONObject(i);
            if (!id.equals(c.optString("id")) || !date.equals(c.optString("date"))) continue;
            if (c.optDouble("base") == count && c.optBoolean("baseToday") == today) changes.remove(i);
            else c.put("count", count).put("today", today);
            return;
        }
        changes.put(new JSONObject().put("id", id).put("date", date)
            .put("base", base).put("baseToday", baseToday).put("count", count).put("today", today));
    }

    /** A fresh list from the website: lay changes it hasn't saved yet on top, so none is lost. */
    static void overlay(JSONObject snap, JSONArray changes) throws JSONException {
        for (int i = 0; i < changes.length(); i++) {
            JSONObject c = changes.getJSONObject(i);
            if (!snap.optString("date").equals(c.optString("date"))) continue;
            JSONObject it = find(snap, c.optString("id"));
            if (it != null) set(it, c.optDouble("count", 0), c.optBoolean("today"));
        }
    }
}
