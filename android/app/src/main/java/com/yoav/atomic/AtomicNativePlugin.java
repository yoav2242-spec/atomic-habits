package com.yoav.atomic;

import android.content.ActivityNotFoundException;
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

import java.util.ArrayList;

/**
 * The few things a website cannot do on a phone: ask the Clock app for an alarm and the Calendar app
 * for a repeating event. Both open the other app with everything filled in; nothing is saved silently.
 */
@CapacitorPlugin(name = "AtomicNative")
public class AtomicNativePlugin extends Plugin {

    /** The running app's plugin, so a tick on the widget can reach the open page. */
    private static volatile AtomicNativePlugin instance;

    @Override
    public void load() {
        instance = this;
    }

    @Override
    protected void handleOnDestroy() {
        if (instance == this) instance = null;
        super.handleOnDestroy();
    }

    /** Back in the app: let the page pick up ticks made on the widget meanwhile. */
    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        notifyListeners("widgetTap", new JSObject());
    }

    static void widgetTapped() {
        AtomicNativePlugin p = instance;
        if (p != null) p.notifyListeners("widgetTap", new JSObject());
    }

    /** updateWidget({ data, ack }): today's habits for the home screen widget (JSON), and widget ticks now saved (JSON). */
    @PluginMethod
    public void updateWidget(PluginCall call) {
        String data = call.getString("data");
        if (data == null) {
            call.reject("Missing data");
            return;
        }
        WidgetStore.save(getContext(), data, call.getString("ack", "[]"));
        HabitWidgetProvider.refreshAll(getContext());
        call.resolve();
    }

    /** takeWidgetTaps(): ticks made on the widget that the page hasn't saved yet. */
    @PluginMethod
    public void takeWidgetTaps(PluginCall call) {
        JSArray taps;
        try {
            taps = new JSArray(WidgetStore.pendingTaps(getContext()).toString());
        } catch (JSONException e) {
            taps = new JSArray();
        }
        JSObject ret = new JSObject();
        ret.put("taps", taps);
        call.resolve(ret);
    }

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

    /** Lets the web page know it is running inside the Android app. */
    @PluginMethod
    public void info(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("app", true);
        call.resolve(ret);
    }
}
