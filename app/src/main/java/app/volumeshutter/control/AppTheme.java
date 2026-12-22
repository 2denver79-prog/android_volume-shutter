package app.volumeshutter.control;

import android.content.Context;
import android.content.res.Configuration;

public final class AppTheme {
    private AppTheme() {}

    public static int resolve(Context context) {
        String selected = context.getSharedPreferences(NotificationController.PREFS, Context.MODE_PRIVATE)
                .getString("app_theme", "system");
        if ("light".equals(selected)) return R.style.AppTheme_Light;
        if ("dark".equals(selected)) return R.style.AppTheme_Dark;
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES ? R.style.AppTheme_Dark : R.style.AppTheme_Light;
    }
}
