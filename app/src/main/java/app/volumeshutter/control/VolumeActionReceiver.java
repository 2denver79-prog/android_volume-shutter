package app.volumeshutter.control;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;

public final class VolumeActionReceiver extends BroadcastReceiver {
    public static final String ACTION_MEDIA_UP = "app.volumeshutter.control.MEDIA_UP";
    public static final String ACTION_MEDIA_DOWN = "app.volumeshutter.control.MEDIA_DOWN";
    public static final String ACTION_MEDIA_MUTE = "app.volumeshutter.control.MEDIA_MUTE";
    public static final String ACTION_NOTIFICATIONS_UP = "app.volumeshutter.control.NOTIFICATIONS_UP";
    public static final String ACTION_NOTIFICATIONS_DOWN = "app.volumeshutter.control.NOTIFICATIONS_DOWN";
    public static final String ACTION_NOTIFICATIONS_MUTE = "app.volumeshutter.control.NOTIFICATIONS_MUTE";

    private static final String PREF_LAST_MEDIA_VOLUME = "last_media_volume";
    private static final String PREF_LAST_NOTIFICATION_VOLUME = "last_notification_volume";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }

        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) {
            return;
        }

        String action = intent.getAction();
        if (ACTION_MEDIA_UP.equals(action)) {
            adjust(audio, AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE);
        } else if (ACTION_MEDIA_DOWN.equals(action)) {
            adjust(audio, AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER);
        } else if (ACTION_MEDIA_MUTE.equals(action)) {
            toggleMute(context, audio, AudioManager.STREAM_MUSIC, PREF_LAST_MEDIA_VOLUME);
        } else if (ACTION_NOTIFICATIONS_UP.equals(action)) {
            adjust(audio, AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_RAISE);
        } else if (ACTION_NOTIFICATIONS_DOWN.equals(action)) {
            adjust(audio, AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_LOWER);
        } else if (ACTION_NOTIFICATIONS_MUTE.equals(action)) {
            toggleMute(
                    context,
                    audio,
                    AudioManager.STREAM_NOTIFICATION,
                    PREF_LAST_NOTIFICATION_VOLUME
            );
        } else {
            return;
        }

        // Receiver выполняется только на короткое время после нажатия кнопки.
        NotificationController.show(context);
    }

    private void adjust(AudioManager audio, int stream, int direction) {
        audio.adjustStreamVolume(stream, direction, 0);
    }

    private void toggleMute(Context context, AudioManager audio, int stream, String preferenceKey) {
        int current = audio.getStreamVolume(stream);
        int max = audio.getStreamMaxVolume(stream);
        android.content.SharedPreferences preferences =
                context.getSharedPreferences(NotificationController.PREFS, Context.MODE_PRIVATE);

        if (current > 0) {
            preferences.edit().putInt(preferenceKey, current).apply();
            audio.setStreamVolume(stream, 0, 0);
        } else {
            int restore = preferences.getInt(preferenceKey, Math.max(1, max / 2));
            restore = Math.max(1, Math.min(restore, max));
            audio.setStreamVolume(stream, restore, 0);
        }
    }
}
