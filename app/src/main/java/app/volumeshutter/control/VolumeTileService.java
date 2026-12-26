package app.volumeshutter.control;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.media.AudioManager;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public final class VolumeTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onTileAdded() {
        super.onTileAdded();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (isLocked()) {
            unlockAndRun(this::showVolumeDialog);
        } else {
            showVolumeDialog();
        }
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;

        AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        boolean active = NotificationController.isEnabled(this)
                && NotificationController.usesTile(this);
        boolean muted = audio != null && audio.isStreamMute(AudioManager.STREAM_MUSIC);
        int mediaPercent = NotificationController.percent(audio, AudioManager.STREAM_MUSIC);

        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_volume_notification));
        tile.setLabel(getString(R.string.tile_label));
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (!NotificationController.isEnabled(this)) {
                tile.setSubtitle("Выключено");
            } else if (!NotificationController.usesTile(this)) {
                tile.setSubtitle("В шторке");
            } else if (muted) {
                tile.setSubtitle("Без звука");
            } else {
                tile.setSubtitle("Медиа: " + mediaPercent + "%");
            }
        }
        tile.updateTile();
    }

    private void showVolumeDialog() {
        AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;

        ContextThemeWrapper themed = new ContextThemeWrapper(this, AppTheme.resolve(this));
        boolean expanded = getSharedPreferences(NotificationController.PREFS, MODE_PRIVATE)
                .getBoolean(NotificationController.PREF_EXPANDED_PANEL, true);

        LinearLayout root = new LinearLayout(themed);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(4));

        addStreamSection(themed, root, audio, AudioManager.STREAM_MUSIC, "Мультимедиа", true);
        if (expanded) {
            addStreamSection(themed, root, audio, AudioManager.STREAM_NOTIFICATION, "Уведомления", false);
        }

        AlertDialog dialog = new AlertDialog.Builder(themed)
                .setTitle("Громкость")
                .setView(root)
                .setNeutralButton("Настройки", (d, which) -> openMainSettings())
                .setPositiveButton("Закрыть", null)
                .create();
        dialog.setOnDismissListener(d -> updateTile());
        showDialog(dialog);
    }

    private void addStreamSection(Context context, LinearLayout parent, AudioManager audio,
                                  int stream, String title, boolean allowMute) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(context);
        label.setText(title);
        label.setTextSize(16);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(label, labelParams);

        TextView percentView = new TextView(context);
        percentView.setTextSize(15);
        header.addView(percentView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.topMargin = allowMute ? 0 : dp(16);
        parent.addView(header, headerParams);

        int max = Math.max(1, audio.getStreamMaxVolume(stream));
        SeekBar bar = new SeekBar(context);
        bar.setMax(max);
        bar.setProgress(audio.getStreamVolume(stream));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.topMargin = dp(4);
        parent.addView(bar, barParams);

        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);

        Button minus = new Button(context);
        minus.setText("−");
        Button plus = new Button(context);
        plus.setText("+");
        Button mute = allowMute ? new Button(context) : null;

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        buttons.addView(minus, btnParams);
        buttons.addView(plus, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (mute != null) {
            buttons.addView(mute, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        }
        parent.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Runnable refresh = () -> {
            int current = audio.getStreamVolume(stream);
            boolean muted = allowMute && audio.isStreamMute(stream);
            bar.setProgress(current);
            percentView.setText(muted
                    ? "Без звука"
                    : NotificationController.percent(audio, stream) + "%");
            if (mute != null) {
                mute.setText(muted ? "Вкл" : "Тихо");
            }
            NotificationController.show(this);
            updateTile();
        };

        minus.setOnClickListener(v -> {
            adjustSafely(audio, stream, AudioManager.ADJUST_LOWER);
            refresh.run();
        });
        plus.setOnClickListener(v -> {
            adjustSafely(audio, stream, AudioManager.ADJUST_RAISE);
            refresh.run();
        });
        if (mute != null) {
            mute.setOnClickListener(v -> {
                adjustSafely(audio, stream, AudioManager.ADJUST_TOGGLE_MUTE);
                refresh.run();
            });
        }
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                try {
                    audio.setStreamVolume(stream, progress, 0);
                } catch (SecurityException ignored) {
                    // В режиме «Не беспокоить» Android может блокировать изменение громкости уведомлений.
                }
                boolean muted = allowMute && audio.isStreamMute(stream);
                percentView.setText(muted
                        ? "Без звука"
                        : NotificationController.percent(audio, stream) + "%");
                if (mute != null) mute.setText(muted ? "Вкл" : "Тихо");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                NotificationController.show(VolumeTileService.this);
                updateTile();
            }
        });

        refresh.run();
    }

    private void adjustSafely(AudioManager audio, int stream, int direction) {
        try {
            audio.adjustStreamVolume(stream, direction, 0);
        } catch (SecurityException ignored) {
            // Android может запрещать изменение громкости уведомлений в режиме «Не беспокоить».
        }
    }

    private void openMainSettings() {
        Intent intent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (Build.VERSION.SDK_INT >= 34) {
            PendingIntent pi = PendingIntent.getActivity(
                    this, 21, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            startActivityAndCollapse(pi);
        } else {
            startActivityAndCollapse(intent);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
