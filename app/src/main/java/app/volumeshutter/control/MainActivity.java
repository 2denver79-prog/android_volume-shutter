package app.volumeshutter.control;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.util.Arrays;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 71;
    private static final int REQUEST_INSTALL_SOURCE = 72;
    private static final String PREFS_UPDATE = "update_settings";
    private static final String PREF_PENDING = "pending_install_path";

    private TextView status;
    private TextView updateStatus;
    private TextView releaseNotes;
    private Button updateButton;
    private Button controlModeButton;
    private Button addTileButton;
    private TextView tileHint;
    private Button themeButton;
    private Button backgroundColorButton;
    private Button iconColorButton;
    private UpdateManager.UpdateInfo availableUpdate;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTheme(AppTheme.resolve(this));
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        NotificationController.createNotificationChannel(this);
        buildScreen();
        refreshStatusText();
        if (NotificationController.usesNotification(this) && !hasNotificationPermission()) {
            requestNotificationPermission();
        } else {
            NotificationController.syncNotification(this);
            NotificationController.requestTileUpdate(this);
        }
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
        root.setBackgroundColor(resolveThemeColor(android.R.attr.colorBackground, 0xFFF4F6F8));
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

        Button enable = button("Включить управление");
        enable.setOnClickListener(v -> {
            if (NotificationController.usesNotification(this) && !hasNotificationPermission()) {
                NotificationController.enable(this);
                refreshStatusText();
                requestNotificationPermission();
            } else {
                NotificationController.enable(this);
                refreshStatusText();
            }
        });
        root.addView(enable, params());

        Button disable = button("Отключить управление");
        disable.setOnClickListener(v -> {
            NotificationController.disable(this);
            refreshStatusText();
        });
        LinearLayout.LayoutParams disableParams = params();
        disableParams.topMargin = dp(6);
        root.addView(disable, disableParams);

        TextView settings = text("Настройки", 21, 0xFF17202A);
        settings.setTypeface(null, android.graphics.Typeface.BOLD);
        settings.setPadding(0, dp(24), 0, dp(2));
        root.addView(settings, params());
        addSettingsControls(root);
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
        if (color == 0xFF17202A) color = resolveThemeColor(android.R.attr.textColorPrimary, color);
        else if (color == 0xFF46515C || color == 0xFF66717D)
            color = resolveThemeColor(android.R.attr.textColorSecondary, color);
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
                NotificationController.syncNotification(this);
                refreshStatusText();
            } else {
                status.setText("Разрешение не выдано. Включите уведомления в настройках Android.");
            }
        }
    }

    private void refreshStatusText() {
        if (status == null) return;
        if (!NotificationController.isEnabled(this)) {
            status.setText("Управление выключено.");
            return;
        }
        String mode = NotificationController.getControlMode(this);
        if (NotificationController.MODE_TILE.equals(mode)) {
            status.setText("Включён режим плитки быстрых настроек (без постоянного уведомления).");
        } else if (NotificationController.MODE_BOTH.equals(mode)) {
            if (!hasNotificationPermission()) {
                status.setText("Плитка активна. Разрешите уведомления, чтобы показать и панель в шторке.");
            } else {
                status.setText("Включены оба режима: панель в шторке и плитка быстрых настроек.");
            }
        } else {
            if (!hasNotificationPermission()) {
                status.setText("Разрешите уведомления, чтобы кнопки появились в шторке.");
            } else {
                status.setText("Управление включено. Откройте верхнюю шторку.");
            }
        }
    }

    private void addSettingsControls(LinearLayout root) {
        controlModeButton = button(controlModeLabel());
        controlModeButton.setOnClickListener(v -> chooseControlMode());
        root.addView(controlModeButton, params());

        addTileButton = button("Добавить плитку в шторку");
        addTileButton.setOnClickListener(v -> requestAddTile());
        LinearLayout.LayoutParams tileBtnParams = params();
        tileBtnParams.topMargin = dp(4);
        root.addView(addTileButton, tileBtnParams);

        tileHint = text("Добавьте плитку «Громкость» через редактирование шторки быстрых настроек.",
                12, 0xFF66717D);
        tileHint.setPadding(dp(4), dp(2), 0, dp(8));
        root.addView(tileHint, params());
        updateTileControlsVisibility();

        CheckBox extended = new CheckBox(this);
        extended.setText("Расширенная панель");
        extended.setChecked(getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE)
                .getBoolean(NotificationController.PREF_EXPANDED_PANEL, true));
        extended.setOnCheckedChangeListener((button, checked) -> {
            getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE).edit()
                    .putBoolean(NotificationController.PREF_EXPANDED_PANEL, checked).apply();
            NotificationController.syncNotification(this);
            NotificationController.requestTileUpdate(this);
        });
        root.addView(extended, params());

        TextView extendedHint = text("Включено — медиа и уведомления. Выключено — только медиа.",
                12, 0xFF66717D);
        extendedHint.setPadding(dp(4), 0, 0, dp(6));
        root.addView(extendedHint, params());

        CheckBox autoStart = new CheckBox(this);
        autoStart.setText("Автозапуск при включении");
        autoStart.setChecked(getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE)
                .getBoolean(NotificationController.PREF_AUTO_START, true));
        autoStart.setOnCheckedChangeListener((button, checked) ->
                getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE).edit()
                        .putBoolean(NotificationController.PREF_AUTO_START, checked).apply());
        root.addView(autoStart, params());

        themeButton = button(themeLabel());
        themeButton.setOnClickListener(v -> chooseTheme());
        root.addView(themeButton, params());

        backgroundColorButton = button("");
        backgroundColorButton.setOnClickListener(v -> choosePanelColor(true));
        LinearLayout.LayoutParams bgParams = params();
        bgParams.topMargin = dp(4);
        root.addView(backgroundColorButton, bgParams);

        iconColorButton = button("");
        iconColorButton.setOnClickListener(v -> choosePanelColor(false));
        LinearLayout.LayoutParams iconParams = params();
        iconParams.topMargin = dp(4);
        root.addView(iconColorButton, iconParams);

        updateColorLabels();
    }

    private String controlModeLabel() {
        String mode = NotificationController.getControlMode(this);
        if (NotificationController.MODE_TILE.equals(mode)) {
            return "Режим: Плитка быстрых настроек";
        }
        if (NotificationController.MODE_BOTH.equals(mode)) {
            return "Режим: Оба варианта (тест)";
        }
        return "Режим: Панель в шторке уведомлений";
    }

    private void chooseControlMode() {
        String[] labels = {
                "Панель в шторке уведомлений",
                "Плитка быстрых настроек",
                "Оба варианта (для сравнения)"
        };
        String[] values = {
                NotificationController.MODE_NOTIFICATION,
                NotificationController.MODE_TILE,
                NotificationController.MODE_BOTH
        };
        String current = NotificationController.getControlMode(this);
        int selected = NotificationController.MODE_TILE.equals(current) ? 1
                : (NotificationController.MODE_BOTH.equals(current) ? 2 : 0);
        new AlertDialog.Builder(this)
                .setTitle("Режим управления громкостью")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    NotificationController.setControlMode(this, values[which]);
                    controlModeButton.setText(controlModeLabel());
                    updateTileControlsVisibility();
                    refreshStatusText();
                    if (NotificationController.usesNotification(this) && !hasNotificationPermission()) {
                        requestNotificationPermission();
                    }
                    dialog.dismiss();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void updateTileControlsVisibility() {
        boolean showTile = NotificationController.usesTile(this);
        if (addTileButton != null) {
            addTileButton.setVisibility(showTile && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? View.VISIBLE : View.GONE);
        }
        if (tileHint != null) {
            tileHint.setVisibility(showTile ? View.VISIBLE : View.GONE);
        }
    }

    private void requestAddTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        StatusBarManager sbm = getSystemService(StatusBarManager.class);
        if (sbm == null) return;
        sbm.requestAddTileService(
                new ComponentName(this, VolumeTileService.class),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_volume_notification),
                getMainExecutor(),
                result -> {
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                        Toast.makeText(this, "Плитка «Громкость» добавлена.", Toast.LENGTH_SHORT).show();
                        NotificationController.requestTileUpdate(this);
                    } else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                        Toast.makeText(this, "Плитка «Громкость» уже добавлена в шторку.", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private String themeLabel() {
        String theme = getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE)
                .getString("app_theme", "system");
        if ("light".equals(theme)) return "Тема приложения: Светлая";
        if ("dark".equals(theme)) return "Тема приложения: Тёмная";
        return "Тема приложения: Системная";
    }

    private void chooseTheme() {
        String[] labels = {"Системная", "Светлая", "Тёмная"};
        String[] values = {"system", "light", "dark"};
        String current = getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE)
                .getString("app_theme", "system");
        int selected = "light".equals(current) ? 1 : ("dark".equals(current) ? 2 : 0);
        new AlertDialog.Builder(this)
                .setTitle("Графическая тема приложения")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE).edit()
                            .putString("app_theme", values[which]).apply();
                    dialog.dismiss();
                    recreate();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void choosePanelColor(boolean background) {
        String key = background ? NotificationController.PREF_NOTIFICATION_BG_COLOR
                : NotificationController.PREF_NOTIFICATION_ICON_COLOR;
        String customKey = background ? NotificationController.PREF_NOTIFICATION_BG_CUSTOM
                : NotificationController.PREF_NOTIFICATION_ICON_CUSTOM;
        boolean dark = NotificationController.isSystemDark(this);
        int defaultColor = background
                ? (dark ? NotificationController.DEFAULT_NOTIFICATION_BG_COLOR_DARK
                        : NotificationController.DEFAULT_NOTIFICATION_BG_COLOR_LIGHT)
                : (dark ? NotificationController.DEFAULT_NOTIFICATION_ICON_COLOR_DARK
                        : NotificationController.DEFAULT_NOTIFICATION_ICON_COLOR_LIGHT);
        int current = getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE)
                .getInt(key, defaultColor);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(4), dp(18), 0);
        TextView help = text("Введи цвет #RRGGBB или выбери образец.",
                13, 0xFF66717D);
        content.addView(help, params());

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(colorHex(current));
        input.setSelection(input.getText().length());
        content.addView(input, params());

        int[] palette = {
                0xFF20242A, 0xFF30343B, 0xFF424B57, 0xFFFFFFFF,
                0xFF1565C0, 0xFF00897B, 0xFF2E7D32, 0xFF8E24AA,
                0xFFE65100, 0xFFC62828, 0xFFFFEB3B, 0xFF607D8B
        };
        for (int start = 0; start < palette.length; start += 6) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(android.view.Gravity.CENTER);
            for (int i = start; i < Math.min(start + 6, palette.length); i++) {
                final int chosen = palette[i];
                Button swatch = button(" ");
                swatch.setMinWidth(0);
                swatch.setPadding(0, 0, 0, 0);
                swatch.setBackgroundTintList(ColorStateList.valueOf(chosen));
                swatch.setOnClickListener(v -> input.setText(colorHex(chosen)));
                LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(dp(42), dp(42));
                swatchParams.setMargins(dp(2), dp(2), dp(2), dp(2));
                line.addView(swatch, swatchParams);
            }
            content.addView(line, params());
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(background ? "Фон панели" : "Цвет значков")
                .setView(content)
                .setNeutralButton(background ? "Системный фон уведомления" : "Авто по теме", (d, which) -> {
                    getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE).edit()
                            .putBoolean(customKey, false).apply();
                    NotificationController.show(this);
                    updateColorLabels();
                })
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null)
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    try {
                        int chosen = Color.parseColor(input.getText().toString().trim());
                        getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE).edit()
                                .putInt(key, chosen).putBoolean(customKey, true).apply();
                        NotificationController.show(this);
                        updateColorLabels();
                        dialog.dismiss();
                    } catch (IllegalArgumentException error) {
                        Toast.makeText(this, "Неверный цвет. Пример: #30343B", Toast.LENGTH_LONG).show();
                    }
                }));
        dialog.show();
    }

    private void updateColorLabels() {
        if (backgroundColorButton == null || iconColorButton == null) return;
        android.content.SharedPreferences prefs =
                getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE);
        boolean customBg = prefs.getBoolean(NotificationController.PREF_NOTIFICATION_BG_CUSTOM, false);
        boolean customIcon = prefs.getBoolean(NotificationController.PREF_NOTIFICATION_ICON_CUSTOM, false);
        int bg = prefs.getInt(NotificationController.PREF_NOTIFICATION_BG_COLOR,
                NotificationController.DEFAULT_NOTIFICATION_BG_COLOR_LIGHT);
        int icon = prefs.getInt(NotificationController.PREF_NOTIFICATION_ICON_COLOR,
                NotificationController.DEFAULT_NOTIFICATION_ICON_COLOR_LIGHT);
        backgroundColorButton.setText(customBg ? "Цвет фона: " + colorHex(bg)
                : "Цвет фона: как у системного уведомления");
        iconColorButton.setText(customIcon ? "Цвет значков: " + colorHex(icon)
                : "Цвет значков: автоматически (жёлтый в тёмной теме)");
    }

    private String colorHex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    private int resolveThemeColor(int attribute, int fallback) {
        TypedValue value = new TypedValue();
        if (!getTheme().resolveAttribute(attribute, value, true)) return fallback;
        if (value.resourceId != 0) return getResources().getColor(value.resourceId);
        return value.data;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
