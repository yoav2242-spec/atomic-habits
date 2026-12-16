package com.yoav.atomic;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** A tap on a habit in the widget: tick it (with a soft chime) or take the tick back, and redraw. */
public class WidgetTapReceiver extends BroadcastReceiver {
    static final String ACTION_TAP = "com.yoav.atomic.WIDGET_TAP";
    static final String EXTRA_ID = "habit_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        String id = intent.getStringExtra(EXTRA_ID);
        if (id == null) return;
        WidgetLogic.Result result = WidgetStore.tap(context, id);
        if (result == WidgetLogic.Result.NONE) return;
        WidgetStore.refreshAll(context);
        buzz(context);
        if (result == WidgetLogic.Result.UNTICK) return; // taking a tick back is quiet
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                chime();
            } finally {
                pr.finish();
            }
        }).start();
    }

    private static void buzz(Context c) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(25);
        } catch (RuntimeException ignored) {}
    }

    /** Two soft rising notes, made on the spot (no sound file needed). */
    private static void chime() {
        final int rate = 22050;
        final double[] freqs = {659.25, 880.0};
        final int noteSamples = rate * 140 / 1000;
        short[] pcm = new short[noteSamples * freqs.length];
        for (int n = 0; n < freqs.length; n++) {
            for (int i = 0; i < noteSamples; i++) {
                double t = i / (double) rate;
                double env = Math.min(1, i / (rate * 0.008)) * Math.exp(-t * 14);
                pcm[n * noteSamples + i] = (short) (Math.sin(2 * Math.PI * freqs[n] * t) * env * 0.35 * Short.MAX_VALUE);
            }
        }
        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.length * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
            track.write(pcm, 0, pcm.length);
            track.play();
            Thread.sleep(pcm.length * 1000L / rate + 120);
        } catch (Exception ignored) {
        } finally {
            if (track != null) track.release();
        }
    }
}
