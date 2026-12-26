package app.volumeshutter.control;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.os.Build;
import android.service.quicksettings.TileService;
import android.view.View;
import android.widget.RemoteViews;

public final class NotificationController {
    public static final String PREFS = "volume_settings";
    public static final String PREF_ENABLED = "notification_enabled";
    public static final String PREF_EXPANDED_PANEL = "expanded_panel";
    public static final String PREF_AUTO_START = "auto_start";
    public static final String PREF_CONTROL_MODE = "control_mode";
    public static final String PREF_NOTIFICATION_BG_COLOR = "notification_bg_color";
    public static final String PREF_NOTIFICATION_ICON_COLOR = "notification_icon_color";
    public static final String PREF_NOTIFICATION_BG_CUSTOM = "notification_bg_custom";
    public static final String PREF_NOTIFICATION_ICON_CUSTOM = "notification_icon_custom";

    public static final String MODE_NOTIFICATION = "notification";
    public static final String MODE_TILE = "tile";
    public static final String MODE_BOTH = "both";

    public static final int DEFAULT_NOTIFICATION_BG_COLOR_LIGHT = 0xFFF1F3F4;
    public static final int DEFAULT_NOTIFICATION_BG_COLOR_DARK = 0xFF252A32;
    public static final int DEFAULT_NOTIFICATION_ICON_COLOR_LIGHT = 0xFF30343B;
    public static final int DEFAULT_NOTIFICATION_ICON_COLOR_DARK = 0xFFFFEB3B;

    private static final String CHANNEL_ID = "volume_controls";
    private static final int NOTIFICATION_ID = 4107;
    private static volatile boolean channelEnsured;

    private NotificationController() {}

    public static boolean isSystemDark(Context context) {
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static String getControlMode(Context context) {
        String mode = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(PREF_CONTROL_MODE, MODE_NOTIFICATION);
        if (MODE_TILE.equals(mode) || MODE_BOTH.equals(mode)) return mode;
        return MODE_NOTIFICATION;
    }

    public static void setControlMode(Context context, String mode) {
        String normalized = (MODE_TILE.equals(mode) || MODE_BOTH.equals(mode)) ? mode : MODE_NOTIFICATION;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(PREF_CONTROL_MODE, normalized).apply();
        syncNotification(context);
        requestTileUpdate(context);
    }

    public static boolean usesNotification(Context context) {
        String mode = getControlMode(context);
        return MODE_NOTIFICATION.equals(mode) || MODE_BOTH.equals(mode);
    }

    public static boolean usesTile(Context context) {
        String mode = getControlMode(context);
        return MODE_TILE.equals(mode) || MODE_BOTH.equals(mode);
    }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, true);
    }

    public static boolean isNotificationActive(Context context) {
        return isEnabled(context) && usesNotification(context);
    }

    public static void enable(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, true).apply();
        syncNotification(context);
        requestTileUpdate(context);
    }

    public static void disable(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, false).apply();
        cancel(context);
        requestTileUpdate(context);
    }

    public static void syncNotification(Context context) {
        if (isNotificationActive(context)) show(context);
        else cancel(context);
    }

    public static void cancel(Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.cancel(NOTIFICATION_ID);
    }

    public static void requestTileUpdate(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        try {
            TileService.requestListeningState(context, new ComponentName(context, VolumeTileService.class));
        } catch (Exception ignored) {
            // Плитка ещё не добавлена пользователем или недоступна на текущем экране.
        }
    }

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
        if (channel == null) {
            channel = new NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(context.getString(R.string.notification_channel_description));
            channel.setShowBadge(false);
            channel.enableVibration(false);
            channel.setSound(null, null);
        }
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(channel);
        channelEnsured = true;
    }

    private static void ensureNotificationChannel(Context context) {
        if (channelEnsured || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        createNotificationChannel(context);
    }

    public static void show(Context context) {
        if (!isNotificationActive(context)) return;
        ensureNotificationChannel(context);
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(context));
    }

    private static PendingIntent openApp(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(context, 7, intent, flags);
    }

    private static PendingIntent action(Context context, String action, int code) {
        Intent intent = new Intent(context, VolumeActionReceiver.class)
                .setAction(action)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, code, intent, flags);
    }

    public static int percent(AudioManager audio, int stream) {
        if (audio == null) return 0;
        int max = audio.getStreamMaxVolume(stream);
        if (max <= 0) return 0;
        return Math.max(0, Math.min(100,
                Math.round(audio.getStreamVolume(stream) * 100f / max)));
    }

    private static void configureMediaRow(Context context, RemoteViews view,
                                          boolean mediaMuted, int mediaPercent, int iconColor) {
        view.setTextViewText(R.id.media_volume_label, mediaPercent + "%");
        view.setTextColor(R.id.media_volume_label, iconColor);
        view.setOnClickPendingIntent(R.id.media_volume_label, openApp(context));
        view.setImageViewResource(R.id.media_icon, R.drawable.ic_treble_clef);
        view.setInt(R.id.media_icon, "setColorFilter", iconColor);
        view.setViewVisibility(R.id.media_mute_slash, mediaMuted ? View.VISIBLE : View.GONE);
        view.setContentDescription(R.id.media_icon_container,
                mediaMuted ? "Включить звук мультимедиа" : "Отключить звук мультимедиа");
        view.setOnClickPendingIntent(R.id.media_icon_container,
                action(context, VolumeActionReceiver.ACTION_MEDIA_TOGGLE_MUTE, 15));
        view.setInt(R.id.media_down, "setColorFilter", iconColor);
        view.setInt(R.id.media_up, "setColorFilter", iconColor);
        view.setOnClickPendingIntent(R.id.media_down,
                action(context, VolumeActionReceiver.ACTION_MEDIA_DOWN, 11));
        view.setOnClickPendingIntent(R.id.media_up,
                action(context, VolumeActionReceiver.ACTION_MEDIA_UP, 12));
    }

    private static Notification buildNotification(Context context) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean expanded = prefs.getBoolean(PREF_EXPANDED_PANEL, true);
        boolean dark = isSystemDark(context);

        boolean customBackground = prefs.getBoolean(PREF_NOTIFICATION_BG_CUSTOM, false);
        int background = prefs.getInt(PREF_NOTIFICATION_BG_COLOR, DEFAULT_NOTIFICATION_BG_COLOR_LIGHT);
        int icon = prefs.getBoolean(PREF_NOTIFICATION_ICON_CUSTOM, false)
                ? prefs.getInt(PREF_NOTIFICATION_ICON_COLOR, DEFAULT_NOTIFICATION_ICON_COLOR_LIGHT)
                : (dark ? DEFAULT_NOTIFICATION_ICON_COLOR_DARK : DEFAULT_NOTIFICATION_ICON_COLOR_LIGHT);

        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.notification_controls);
        RemoteViews compactView = new RemoteViews(context.getPackageName(), R.layout.notification_controls);
        if (customBackground) {
            view.setInt(R.id.notification_root, "setBackgroundColor", background);
            compactView.setInt(R.id.notification_root, "setBackgroundColor", background);
        }

        boolean mediaMuted = audio != null && audio.isStreamMute(AudioManager.STREAM_MUSIC);
        int mediaPercent = percent(audio, AudioManager.STREAM_MUSIC);
        int notificationPercent = percent(audio, AudioManager.STREAM_NOTIFICATION);

        configureMediaRow(context, view, mediaMuted, mediaPercent, icon);
        configureMediaRow(context, compactView, mediaMuted, mediaPercent, icon);
        compactView.setViewVisibility(R.id.notifications_row, View.GONE);

        if (expanded) {
            view.setViewVisibility(R.id.notifications_row, View.VISIBLE);
            view.setTextViewText(R.id.notification_volume_label, notificationPercent + "%");
            view.setTextColor(R.id.notification_volume_label, icon);
            view.setOnClickPendingIntent(R.id.notification_volume_label, openApp(context));
            view.setInt(R.id.notification_icon, "setColorFilter", icon);
            view.setInt(R.id.notification_down, "setColorFilter", icon);
            view.setInt(R.id.notification_up, "setColorFilter", icon);
            view.setOnClickPendingIntent(R.id.notification_down,
                    action(context, VolumeActionReceiver.ACTION_NOTIFICATIONS_DOWN, 13));
            view.setOnClickPendingIntent(R.id.notification_up,
                    action(context, VolumeActionReceiver.ACTION_NOTIFICATIONS_UP, 14));
        } else {
            view.setViewVisibility(R.id.notifications_row, View.GONE);
        }

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context).setPriority(Notification.PRIORITY_LOW);

        return builder.setSmallIcon(R.drawable.ic_volume_notification)
                .setContentTitle("Громкость в шторке")
                .setContentText("Мультимедиа" + (expanded ? " и уведомления" : ""))
                .setCustomContentView(compactView)
                .setCustomBigContentView(view)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
    }
}
