package app.volumeshutter.control;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.util.Arrays;

public final class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 71;
    private static final int REQUEST_INSTALL_SOURCE = 72;
    private static final String PREFS_UPDATE = "update_settings";
    private static final String PREF_PENDING = "pending_install_path";

    private TextView status;
    private TextView updateStatus;
    private TextView releaseNotes;
    private Button updateButton;
    private UpdateManager.UpdateInfo availableUpdate;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        NotificationController.createNotificationChannel(this);
        buildScreen();
        if (!hasNotificationPermission()) {
            status.setText("Разрешите уведомления, чтобы кнопки появились в шторке.");
            requestNotificationPermission();
        } else if (NotificationController.isEnabled(this)) {
            NotificationController.show(this);
            status.setText("Управление включено. Откройте верхнюю шторку.");
        } else status.setText("Управление выключено.");
    }

    @Override protected void onResume() {
        super.onResume();
        resumePendingInstall();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(26), dp(22), dp(22));
        root.setBackgroundColor(0xFFF4F6F8);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(dp(22) + bars.left, dp(26) + bars.top,
                    dp(22) + bars.right, dp(22) + bars.bottom);
            return insets;
        });

        TextView title = text("Громкость в шторке", 24, 0xFF17202A);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, params());
        TextView description = text("Регулировка громкости мультимедиа и уведомлений прямо из верхней шторки.", 16, 0xFF46515C);
        description.setPadding(0, dp(12), 0, dp(18));
        root.addView(description, params());

        status = text("Проверка разрешения на уведомления…", 14, 0xFF2864C8);
        status.setPadding(0, 0, 0, dp(12));
        root.addView(status, params());

        Button enable = button("Включить управление в шторке");
        enable.setOnClickListener(v -> {
            if (hasNotificationPermission()) {
                NotificationController.enable(this);
                status.setText("Управление включено. Откройте верхнюю шторку.");
            } else {
                status.setText("Нужно разрешить уведомления.");
                requestNotificationPermission();
            }
        });
        root.addView(enable, params());

        Button disable = button("Отключить управление");
        disable.setOnClickListener(v -> {
            NotificationController.disable(this);
            status.setText("Управление выключено.");
        });
        LinearLayout.LayoutParams disableParams = params();
        disableParams.topMargin = dp(6);
        root.addView(disable, disableParams);

        TextView settings = text("Настройки", 21, 0xFF17202A);
        settings.setTypeface(null, android.graphics.Typeface.BOLD);
        settings.setPadding(0, dp(24), 0, dp(2));
        root.addView(settings, params());
        TextView heading = text("Обновление", 19, 0xFF17202A);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setPadding(0, dp(28), 0, dp(6));
        root.addView(heading, params());
        root.addView(text("Установлена версия " + BuildConfig.VERSION_NAME, 13, 0xFF66717D), params());

        updateStatus = text("Проверка выполняется только по нажатию кнопки. В фоне приложение не опрашивает GitHub.", 14, 0xFF46515C);
        updateStatus.setPadding(0, dp(8), 0, dp(4));
        root.addView(updateStatus, params());
        releaseNotes = text("", 13, 0xFF66717D);
        releaseNotes.setVisibility(TextView.GONE);
        root.addView(releaseNotes, params());

        updateButton = button("Проверить обновления");
        updateButton.setOnClickListener(v -> {
            if (availableUpdate == null) checkForUpdates();
            else downloadUpdate();
        });
        LinearLayout.LayoutParams updateParams = params();
        updateParams.topMargin = dp(5);
        root.addView(updateButton, updateParams);

        TextView note = text("Без рекламы и аналитики. Нет постоянной фоновой службы, таймеров и блокировок сна. Интернет используется только для проверки и загрузки обновления по вашему нажатию. Установка выполняется штатным установщиком Android.", 13, 0xFF66717D);
        note.setPadding(0, dp(18), 0, 0);
        root.addView(note, params());

        scroll.setFillViewport(true);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        setContentView(scroll);
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setText(value);
        return button;
    }

    private LinearLayout.LayoutParams params() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void checkForUpdates() {
        if (BuildConfig.DEBUG) {
            updateStatus.setText("Проверка обновлений доступна в стабильной версии приложения.");
            return;
        }
        if (busy) return;
        setBusy(true, "Проверяем GitHub Releases…");
        UpdateManager.checkForUpdate(this, (update, error) -> runOnUiThread(() -> {
            setBusy(false, null);
            if (error != null) {
                availableUpdate = null;
                updateStatus.setText(error);
                updateButton.setText("Проверить ещё раз");
            } else if (update == null) {
                availableUpdate = null;
                updateStatus.setText("Установлена последняя версия: " + BuildConfig.VERSION_NAME);
                updateButton.setText("Проверить ещё раз");
                releaseNotes.setVisibility(TextView.GONE);
            } else {
                availableUpdate = update;
                updateStatus.setText("Доступна новая версия " + update.versionName + ". APK будет проверен перед установкой.");
                updateButton.setText("Скачать и установить " + update.versionName);
                if (update.releaseNotes.isEmpty()) releaseNotes.setVisibility(TextView.GONE);
                else {
                    releaseNotes.setText("Описание выпуска:\n" + update.releaseNotes);
                    releaseNotes.setVisibility(TextView.VISIBLE);
                }
            }
        }));
    }

    private void downloadUpdate() {
        if (busy || availableUpdate == null) return;
        UpdateManager.UpdateInfo selected = availableUpdate;
        setBusy(true, "Загружаем APK и проверяем контрольную сумму…");
        UpdateManager.downloadAndVerify(this, selected, (apk, error) -> {
            setBusy(false, null);
            if (error != null || apk == null) {
                updateStatus.setText(error == null ? "Не удалось загрузить APK." : error);
                updateButton.setText("Повторить загрузку");
                return;
            }
            if (!isCompatibleUpdate(apk, selected)) {
                updateStatus.setText("APK не совпадает с установленным приложением, его подписью или номером версии. Установка отменена.");
                return;
            }
            updateStatus.setText("Загрузка и проверки пройдены. Передаём APK штатному установщику Android.");
            beginInstall(apk);
        });
    }

    private void setBusy(boolean value, String message) {
        busy = value;
        updateButton.setEnabled(!value);
        if (message != null) updateStatus.setText(message);
    }

    @SuppressWarnings("deprecation")
    private boolean isCompatibleUpdate(File apk, UpdateManager.UpdateInfo update) {
        PackageManager pm = getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        PackageInfo installed;
        try { installed = pm.getPackageInfo(getPackageName(), flags); }
        catch (PackageManager.NameNotFoundException e) { return false; }
        if (archive == null || !getPackageName().equals(archive.packageName)) return false;
        if (!update.versionName.equals(archive.versionName)) return false;
        long code = Build.VERSION.SDK_INT >= 28 ? archive.getLongVersionCode() : archive.versionCode;
        if (code <= BuildConfig.VERSION_CODE) return false;
        String[] a = signatures(installed);
        String[] b = signatures(archive);
        return a.length > 0 && b.length > 0 && Arrays.equals(a, b);
    }

    @SuppressWarnings("deprecation")
    private String[] signatures(PackageInfo info) {
        Signature[] values;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null) return new String[0];
            values = info.signingInfo.getApkContentsSigners();
        } else values = info.signatures;
        if (values == null || values.length == 0) return new String[0];
        String[] result = new String[values.length];
        for (int i = 0; i < values.length; i++) result[i] = values[i].toCharsString();
        Arrays.sort(result);
        return result;
    }

    private void beginInstall(File apk) {
        if (!apk.isFile() || !"VolumeShutter.apk".equals(apk.getName())) {
            updateStatus.setText("Файл обновления не прошёл проверку пути. Установка отменена.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            getSharedPreferences(PREFS_UPDATE, MODE_PRIVATE).edit().putString(PREF_PENDING, apk.getAbsolutePath()).apply();
            updateStatus.setText("Разрешите установку приложений для этого приложения в настройках Android. После возврата установка продолжится.");
            Intent settings = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(settings, REQUEST_INSTALL_SOURCE);
            return;
        }
        launchInstaller(apk);
    }

    private void resumePendingInstall() {
        String path = getSharedPreferences(PREFS_UPDATE, MODE_PRIVATE).getString(PREF_PENDING, null);
        if (path == null) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) return;
        getSharedPreferences(PREFS_UPDATE, MODE_PRIVATE).edit().remove(PREF_PENDING).apply();
        File apk = new File(path);
        if (apk.isFile() && "VolumeShutter.apk".equals(apk.getName())) launchInstaller(apk);
        else if (updateStatus != null) updateStatus.setText("Загруженный APK не найден. Проверьте обновления ещё раз.");
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_INSTALL_SOURCE) resumePendingInstall();
    }

    private void launchInstaller(File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
            Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
        } catch (Exception e) {
            updateStatus.setText("Не удалось открыть установщик Android: " + e.getMessage());
        }
    }

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission())
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_NOTIFICATIONS && status != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                if (NotificationController.isEnabled(this)) {
                    NotificationController.show(this);
                    status.setText("Управление включено. Откройте верхнюю шторку.");
                } else status.setText("Уведомления разрешены. Включите управление кнопкой выше.");
            } else status.setText("Разрешение не выдано. Включите уведомления в настройках Android.");
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
