package app.volumeshutter.control;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.widget.RemoteViews;

public final class NotificationController {
    public static final String PREFS = "volume_settings";
    public static final String PREF_ENABLED = "notification_enabled";
    private static final String CHANNEL_ID = "volume_controls";
    private static final int NOTIFICATION_ID = 4107;

    private NotificationController() {}

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, true);
    }

    public static void enable(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, true).apply();
        show(context);
    }

    public static void disable(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, false).apply();
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.cancel(NOTIFICATION_ID);
    }

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null && manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                        context.getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW);
                channel.setDescription(context.getString(R.string.notification_channel_description));
                channel.setShowBadge(false);
                channel.enableVibration(false);
                channel.setSound(null, null);
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static void show(Context context) {
        if (!isEnabled(context)) return;
        createNotificationChannel(context);
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(context));
    }

    private static PendingIntent action(Context context, String action, int code) {
        Intent intent = new Intent(context, VolumeActionReceiver.class).setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, code, intent, flags);
    }

    private static Notification buildNotification(Context context) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int media = audio == null ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int mediaMax = audio == null ? 0 : audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int alerts = audio == null ? 0 : audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION);
        int alertsMax = audio == null ? 0 : audio.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION);

        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.notification_controls);
        view.setTextViewText(R.id.media_volume_label, "Медиа: " + media + "/" + mediaMax);
        view.setTextViewText(R.id.media_mute, media == 0 ? "Вкл." : "Выкл.");
        view.setTextViewText(R.id.notification_volume_label, "Уведомления: " + alerts + "/" + alertsMax);
        view.setTextViewText(R.id.notification_mute, alerts == 0 ? "Вкл." : "Выкл.");
        view.setOnClickPendingIntent(R.id.media_down, action(context, VolumeActionReceiver.ACTION_MEDIA_DOWN, 1));
        view.setOnClickPendingIntent(R.id.media_mute, action(context, VolumeActionReceiver.ACTION_MEDIA_MUTE, 2));
        view.setOnClickPendingIntent(R.id.media_up, action(context, VolumeActionReceiver.ACTION_MEDIA_UP, 3));
        view.setOnClickPendingIntent(R.id.notification_down, action(context, VolumeActionReceiver.ACTION_NOTIFICATIONS_DOWN, 4));
        view.setOnClickPendingIntent(R.id.notification_mute, action(context, VolumeActionReceiver.ACTION_NOTIFICATIONS_MUTE, 5));
        view.setOnClickPendingIntent(R.id.notification_up, action(context, VolumeActionReceiver.ACTION_NOTIFICATIONS_UP, 6));

        Intent open = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent openApp = PendingIntent.getActivity(context, 7, open, flags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context).setPriority(Notification.PRIORITY_LOW);
        return builder.setSmallIcon(R.drawable.ic_volume_notification)
                .setContentTitle("Громкость")
                .setContentText("Управление громкостью мультимедиа и уведомлений")
                .setCustomContentView(view)
                .setCustomBigContentView(view)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setContentIntent(openApp)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .build();
    }
}
