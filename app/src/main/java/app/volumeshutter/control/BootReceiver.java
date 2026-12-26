package app.volumeshutter.control;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        boolean replaced = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!boot && !replaced) return;

        if (boot && !context.getSharedPreferences(NotificationController.PREFS, Context.MODE_PRIVATE)
                .getBoolean(NotificationController.PREF_AUTO_START, true)) return;
        if (!NotificationController.isEnabled(context)) return;
        NotificationController.requestTileUpdate(context);
        if (!NotificationController.usesNotification(context)) return;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;

        NotificationController.createNotificationChannel(context);
        NotificationController.show(context);
    }
}
