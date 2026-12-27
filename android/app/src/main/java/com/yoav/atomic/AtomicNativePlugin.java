package com.yoav.atomic;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.content.Intent;
import android.provider.AlarmClock;
import android.provider.CalendarContract;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * The few things a website cannot do on a phone: ask the Clock app for an alarm and the Calendar app
 * for a repeating event. Both open the other app with everything filled in; nothing is saved silently.
 */
@CapacitorPlugin(name = "AtomicNative")
public class AtomicNativePlugin extends Plugin {

    /** setAlarm({ hour, minutes, message, days }): days are 1 = Sunday ... 7 = Saturday; empty or missing = rings once. */
    @PluginMethod
    public void setAlarm(PluginCall call) {
        Integer hour = call.getInt("hour");
        Integer minutes = call.getInt("minutes");
        if (hour == null || minutes == null) {
            call.reject("Missing hour or minutes");
            return;
        }
        Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minutes)
            .putExtra(AlarmClock.EXTRA_MESSAGE, call.getString("message", ""))
            // Show the Clock app so you can see the alarm that was made.
            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        JSArray days = call.getArray("days");
        if (days != null && days.length() > 0) {
            ArrayList<Integer> list = new ArrayList<>();
            try {
                for (int i = 0; i < days.length(); i++) {
                    int d = days.getInt(i);
                    if (d >= 1 && d <= 7 && !list.contains(d)) list.add(d);
                }
            } catch (JSONException e) {
                call.reject("Bad days list");
                return;
            }
            if (!list.isEmpty()) intent.putExtra(AlarmClock.EXTRA_DAYS, list);
        }

        try {
            getContext().startActivity(intent);
            call.resolve();
        } catch (ActivityNotFoundException e) {
            call.reject("No Clock app can set an alarm on this phone");
        } catch (RuntimeException e) {
            // Some Clock apps refuse the repeat days: try again for a one-time alarm rather than failing.
            if (intent.hasExtra(AlarmClock.EXTRA_DAYS)) {
                intent.removeExtra(AlarmClock.EXTRA_DAYS);
                try {
                    getContext().startActivity(intent);
                    call.resolve();
                    return;
                } catch (RuntimeException e2) {
                    call.reject(String.valueOf(e2.getMessage()));
                    return;
                }
            }
            call.reject(String.valueOf(e.getMessage()));
        }
    }

    /** addCalendarEvent({ title, startMillis, durationMinutes, rrule }): opens the Calendar's new-event screen, filled in. */
    @PluginMethod
    public void addCalendarEvent(PluginCall call) {
        Double start = call.getDouble("startMillis");
        if (start == null) {
            call.reject("Missing start time");
            return;
        }
        int duration = call.getInt("durationMinutes", 15);
        long startMillis = start.longValue();
        Intent intent = new Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, call.getString("title", ""))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + duration * 60_000L)
            .putExtra(CalendarContract.Events.HAS_ALARM, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String rrule = call.getString("rrule");
        if (rrule != null && !rrule.isEmpty()) intent.putExtra(CalendarContract.Events.RRULE, rrule);

        try {
            getContext().startActivity(intent);
            call.resolve();
        } catch (ActivityNotFoundException e) {
            call.reject("No Calendar app on this phone");
        }
    }

    /** setWidgetData({ json }): today's list for the home-screen widget. */
    @PluginMethod
    public void setWidgetData(PluginCall call) {
        String json = call.getString("json");
        if (json == null) {
            call.reject("Missing data");
            return;
        }
        try {
            WidgetStore.save(getContext(), json);
            call.resolve();
        } catch (JSONException e) {
            call.reject("Bad widget data");
        }
    }

    /** takeWidgetChanges(): where habits tapped on the widget ended up ({ changes: [{ id, date, base, count }] }). */
    @PluginMethod
    public void takeWidgetChanges(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("changes", WidgetStore.takeChanges(getContext()));
        call.resolve(ret);
    }

    /** takeWidgetTaps(): ticks left over from app version 1.2 ({ taps: [{ id, date }] }). */
    @PluginMethod
    public void takeWidgetTaps(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("taps", WidgetStore.takeTaps(getContext()));
        call.resolve(ret);
    }

    /** Lets the web page know it is running inside the Android app. */
    @PluginMethod
    public void info(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("app", true);
        call.resolve(ret);
    }

    private static String[] strings(JSArray a) {
        if (a == null) return new String[0];
        String[] out = new String[a.length()];
        try {
            for (int i = 0; i < out.length; i++) out[i] = a.getString(i);
        } catch (JSONException e) {
            return new String[0];
        }
        return out;
    }

    private void startReader(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(intent);
    }

    /** openArticle({ url, name }): opens the offline reader (it saves a copy the first time, over the network). */
    @PluginMethod
    public void openArticle(PluginCall call) {
        String url = call.getString("url");
        if (!Articles.readable(url)) {
            call.reject("Not a readable web page");
            return;
        }
        startReader(Articles.open(getContext(), url, call.getString("name", url)));
        call.resolve();
    }

    /** saveArticles({ urls, names }): saves every article that is not on the phone yet, one after another. */
    @PluginMethod
    public void saveArticles(PluginCall call) {
        startReader(Articles.saveAll(getContext(), strings(call.getArray("urls")), strings(call.getArray("names"))));
        call.resolve();
    }

    /** articleStatus({ urls }): which of these have a trustworthy copy on the phone. */
    @PluginMethod
    public void articleStatus(PluginCall call) {
        JSArray saved = new JSArray();
        for (String u : strings(call.getArray("urls"))) if (Articles.saved(getContext(), u)) saved.put(u);
        JSObject out = new JSObject();
        out.put("saved", saved);
        call.resolve(out);
    }

    /** saveToDownloads({ name, text }): a copy of a backup in the phone's Downloads folder. Android 10 and newer. */
    @PluginMethod
    public void saveToDownloads(PluginCall call) {
        String name = call.getString("name"), text = call.getString("text");
        if (name == null || text == null || Build.VERSION.SDK_INT < 29) {
            call.reject("Cannot save to Downloads on this phone");
            return;
        }
        ContentResolver r = getContext().getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, name);
        v.put(MediaStore.Downloads.MIME_TYPE, "application/json");
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        v.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = null;
        try {
            uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("No file");
            try (OutputStream o = r.openOutputStream(uri)) {
                if (o == null) throw new IOException("No stream");
                o.write(text.getBytes(StandardCharsets.UTF_8));
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            r.update(uri, done, null, null);
            // Android adds "(1)" when the name is taken: report the name it really got.
            try (android.database.Cursor c = r.query(uri, new String[] {MediaStore.Downloads.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            }
            JSObject out = new JSObject();
            out.put("name", name);
            call.resolve(out);
        } catch (IOException | RuntimeException e) {
            if (uri != null) try { r.delete(uri, null, null); } catch (RuntimeException ignored) { }
            call.reject("Could not save to Downloads");
        }
    }
}
