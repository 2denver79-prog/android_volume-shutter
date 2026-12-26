package app.volumeshutter.control;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;

public final class VolumeActionReceiver extends BroadcastReceiver {
    public static final String ACTION_MEDIA_TOGGLE_MUTE = "app.volumeshutter.control.MEDIA_TOGGLE_MUTE";
    public static final String ACTION_MEDIA_UP = "app.volumeshutter.control.MEDIA_UP";
    public static final String ACTION_MEDIA_DOWN = "app.volumeshutter.control.MEDIA_DOWN";
    public static final String ACTION_NOTIFICATIONS_UP = "app.volumeshutter.control.NOTIFICATIONS_UP";
    public static final String ACTION_NOTIFICATIONS_DOWN = "app.volumeshutter.control.NOTIFICATIONS_DOWN";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!NotificationController.isNotificationActive(context)) return;
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;
        String action = intent.getAction();

        try {
            if (ACTION_MEDIA_TOGGLE_MUTE.equals(action)) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0);
            } else if (ACTION_MEDIA_UP.equals(action)) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0);
            } else if (ACTION_MEDIA_DOWN.equals(action)) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0);
            } else if (ACTION_NOTIFICATIONS_UP.equals(action)) {
                if (!context.getSharedPreferences(NotificationController.PREFS, Context.MODE_PRIVATE)
                        .getBoolean(NotificationController.PREF_EXPANDED_PANEL, true)) return;
                audio.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_RAISE, 0);
            } else if (ACTION_NOTIFICATIONS_DOWN.equals(action)) {
                if (!context.getSharedPreferences(NotificationController.PREFS, Context.MODE_PRIVATE)
                        .getBoolean(NotificationController.PREF_EXPANDED_PANEL, true)) return;
                audio.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_LOWER, 0);
            } else {
                return;
            }
        } catch (SecurityException ignored) {
            // Android может запрещать изменение громкости уведомлений в режиме «Не беспокоить».
        }
        NotificationController.show(context);
        if (NotificationController.usesTile(context)) {
            NotificationController.requestTileUpdate(context);
        }
    }
}
