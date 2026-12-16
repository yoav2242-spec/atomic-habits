package com.yoav.atomic;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

/** Ticks from the widget, and the after-midnight refresh. Not exported: only our own widget can send these. */
public class WidgetActionReceiver extends BroadcastReceiver {
    static final String ACTION_TAP = "com.yoav.atomic.WIDGET_TAP";
    static final String ACTION_REFRESH = "com.yoav.atomic.WIDGET_REFRESH";
    static final String EXTRA_HABIT = "habit_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            HabitWidgetProvider.refreshAll(context);
            HabitWidgetProvider.scheduleMidnight(context);
            return;
        }
        if (!ACTION_TAP.equals(intent.getAction())) return;
        String id = intent.getStringExtra(EXTRA_HABIT);
        if (id == null) return;

        boolean done = WidgetStore.tap(context, id);
        HabitWidgetProvider.refreshAll(context);
        AtomicNativePlugin.widgetTapped();
        if (done) playTick(context, goAsync());
    }

    /** A short chime when a habit is done. Quiet when the phone is on silent or vibrate. */
    private static void playTick(Context context, PendingResult result) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null || audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
            result.finish();
            return;
        }
        AudioAttributes attrs = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();
        final MediaPlayer player = MediaPlayer.create(context, R.raw.widget_tick, attrs, audio.generateAudioSessionId());
        if (player == null) {
            result.finish();
            return;
        }
        final boolean[] finished = { false };
        final Runnable end = () -> {
            if (finished[0]) return;
            finished[0] = true;
            player.release();
            result.finish();
        };
        player.setOnCompletionListener(mp -> end.run());
        player.start();
        new Handler(Looper.getMainLooper()).postDelayed(end, 3000); // never hold the receiver longer
    }
}
