package com.yoav.atomic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The widget, run on this computer: what taps do, and pictures of it (app/build/widget-*.png). */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, application = android.app.Application.class)
public class WidgetTest {
    private Context c;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
    }

    private static JSONObject item(String id, String name, String color, double count, double target, double step, String unit) throws Exception {
        return new JSONObject().put("id", id).put("name", name).put("color", color).put("count", count).put("target", target)
            .put("step", step).put("unit", unit).put("done", count >= target).put("today", count >= target)
            .put("weekly", false).put("days", new JSONArray());
    }

    private static JSONObject weekly(String id, String name, int weekDone, int times, boolean today, int streak) throws Exception {
        return item(id, name, "#a497d6", today ? 1 : 0, 1, 1, "").put("weekly", true).put("weekDone", weekDone)
            .put("weekTimes", times).put("streak", streak).put("done", today || weekDone >= times);
    }

    private void give(JSONObject... items) throws Exception {
        JSONArray a = new JSONArray();
        for (JSONObject it : items) a.put(it);
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        WidgetStore.save(c, new JSONObject().put("date", today).put("items", a).toString());
    }

    private JSONObject shown(int i) throws Exception {
        return WidgetStore.load(c).getJSONArray("items").getJSONObject(i);
    }

    @Test
    public void tickThenUndoLeavesNothingToSave() throws Exception {
        give(item("r", "Read", "#7fb69b", 0, 1, 1, ""));
        assertEquals(WidgetLogic.Result.TICK, WidgetStore.tap(c, "r"));
        assertTrue(shown(0).getBoolean("done"));
        assertEquals(WidgetLogic.Result.UNTICK, WidgetStore.tap(c, "r"));
        assertFalse(shown(0).getBoolean("done"));
        assertEquals(0, WidgetStore.takeChanges(c).length());
    }

    @Test
    public void undoOfATickMadeInTheAppIsSavedAndCanBeRedone() throws Exception {
        give(item("r", "Read", "#7fb69b", 1, 1, 1, ""));
        WidgetStore.tap(c, "r");
        WidgetStore.tap(c, "r");
        assertEquals(0, WidgetStore.takeChanges(c).length());
        WidgetStore.tap(c, "r");
        JSONArray ch = WidgetStore.takeChanges(c);
        assertEquals(1, ch.length());
        assertEquals(1, ch.getJSONObject(0).getInt("base"));
        assertEquals(0, ch.getJSONObject(0).getInt("count"));
        assertEquals(0, WidgetStore.takeChanges(c).length());
    }

    @Test
    public void waterGoesBackOneBottle() throws Exception {
        give(item("w", "Water", "#7eaed4", 800, 2400, 800, "ml"));
        assertEquals(WidgetLogic.Result.STEP, WidgetStore.tap(c, "w"));
        assertEquals(WidgetLogic.Result.TICK, WidgetStore.tap(c, "w"));
        assertEquals(WidgetLogic.Result.UNTICK, WidgetStore.tap(c, "w"));
        assertEquals(1600, shown(0).getInt("count"));
        JSONObject ch = WidgetStore.takeChanges(c).getJSONObject(0);
        assertEquals(800, ch.getInt("base"));
        assertEquals(1600, ch.getInt("count"));
    }

    @Test
    public void undoThenRedoBringsBackTheExactAmount() throws Exception {
        give(item("w", "Water", "#7eaed4", 4100, 2400, 800, "ml"));
        WidgetStore.tap(c, "w");
        assertFalse(shown(0).getBoolean("done"));
        assertEquals(1700, shown(0).getInt("count"));
        WidgetStore.tap(c, "w");
        assertEquals(4100, shown(0).getInt("count"));
        assertEquals(0, WidgetStore.takeChanges(c).length());
    }

    @Test
    public void twoMinuteDayCanBeUndone() throws Exception {
        give(item("r", "Read", "#7fb69b", 0, 1, 1, "").put("done", true).put("today", true));
        assertEquals(WidgetLogic.Result.UNTICK, WidgetStore.tap(c, "r"));
        assertFalse(shown(0).getBoolean("done"));
        assertEquals(1, WidgetStore.takeChanges(c).length());
    }

    @Test
    public void weeklyCountsFollowTheTick() throws Exception {
        give(weekly("g", "Gym", 2, 3, false, 4), weekly("s", "Swim", 2, 2, false, 0));
        WidgetStore.tap(c, "g");
        assertEquals(3, shown(0).getInt("weekDone"));
        WidgetStore.tap(c, "g");
        assertEquals(2, shown(0).getInt("weekDone"));
        assertFalse(shown(0).getBoolean("done"));
        // Met on other days: there is nothing of today to take back.
        assertEquals(WidgetLogic.Result.NONE, WidgetStore.tap(c, "s"));
    }

    @Test
    public void changesNotSavedYetSurviveAFreshList() throws Exception {
        give(item("r", "Read", "#7fb69b", 1, 1, 1, ""));
        WidgetStore.tap(c, "r");
        give(item("r", "Read", "#7fb69b", 1, 1, 1, ""));
        assertFalse(shown(0).getBoolean("done"));
        assertEquals(1, WidgetStore.takeChanges(c).length());
    }

    // --- Pictures ---

    private JSONObject[] sample(boolean all) throws Exception {
        return new JSONObject[] {
            item("a", "לקרוא עשרה עמודים לפני השינה", "#7fb69b", 1, 1, 1, ""),
            item("b", "Water", "#7eaed4", all ? 2400 : 1600, 2400, 800, "ml"),
            weekly("c", "חדר כושר", all ? 3 : 2, 3, all, 5),
            item("d", "Meditate", "#e3bd5f", all ? 1 : 0, 1, 1, ""),
            item("e", "להתקשר לסבתא, ואם היא לא עונה לנסות שוב בערב אחרי העבודה", "#e091a8", all ? 1 : 0, 1, 1, ""),
            item("f", "Stretch", "#ee9f80", all ? 3 : 1, 3, 1, ""),
        };
    }

    private void picture(String file, String config, int wDp, int hDp, boolean all) throws Exception {
        RuntimeEnvironment.setQualifiers("+" + config + "-xhdpi");
        JSONObject[] items = sample(all);
        give(items);
        FrameLayout host = new FrameLayout(c);
        RemoteViews shell = AtomicWidgetProvider.shell(c, WidgetStore.load(c));
        View v = shell.apply(c, host);
        host.addView(v);
        RemoteViewsService.RemoteViewsFactory f = AtomicWidgetService.factory(c);
        f.onDataSetChanged();
        ListView list = v.findViewById(R.id.w_list);
        v.findViewById(R.id.w_empty).setVisibility(View.GONE);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return f.getCount(); }
            @Override public Object getItem(int i) { return null; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup parent) { return f.getViewAt(i).apply(c, parent); }
        });
        float d = c.getResources().getDisplayMetrics().density;
        int w = Math.round(wDp * d), h = Math.round(hDp * d);
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        host.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        host.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(new File("build", "widget-" + file + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test
    public void pictures() throws Exception {
        picture("light", "en-notnight", 360, 560, false);
        picture("dark", "en-night", 360, 560, false);
        picture("small", "en-notnight", 180, 180, false);
        picture("all-done", "en-notnight", 360, 560, true);
        picture("hebrew-phone", "iw-ldrtl-notnight", 360, 560, false);
        picture("small-done-dark", "en-night", 180, 180, true);
    }
}
