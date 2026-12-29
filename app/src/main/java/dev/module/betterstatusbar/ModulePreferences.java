package dev.module.betterstatusbar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import dev.oneuiproject.oneui.widget.SwitchItemView;
import kotlin.Unit;

/** One snapshot for the hook, including when a change came from the log tab. */
final class ModulePreferences {
    enum SyncState { NEEDS_PERMISSION, OUT_OF_SYNC, SAVED, FAILED }

    static final String GRANT_COMMAND =
            "adb shell pm grant dev.module.betterstatusbar android.permission.WRITE_SECURE_SETTINGS";
    // Serialize individual changes and full retries so an older retry cannot overwrite a newer edit.
    private static final Executor WRITER = Executors.newSingleThreadExecutor();
    private final Executor writer;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean warned;
    private final Context context;
    final SharedPreferences values;

    ModulePreferences(Context context) {
        this(context, WRITER);
    }

    ModulePreferences(Context context, Executor writer) {
        this.writer = writer;
        this.context = context.getApplicationContext();
        values = this.context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    void bindSwitch(SwitchItemView row, String key, int fallback, Runnable changed) {
        row.setChecked(values.getInt(key, fallback) == 1);
        row.setOnCheckedChangedListener((id, checked) -> {
            putInt(key, checked ? 1 : 0);
            if (changed != null) changed.run();
            return Unit.INSTANCE;
        });
    }

    void putInt(String key, int value) {
        values.edit().putInt(key, value).apply();
        save(key, value);
    }

    void putAction(String key, String action) {
        values.edit().putString(key, action).apply();
        save(key, action);
    }

    private void save(String key, Object value) {
        context.sendBroadcast(snapshot());
        writer.execute(() -> {
            if (!write(key, value) && !warned) {
                warned = true;
                main.post(() -> Toast.makeText(context, R.string.permission_missing, Toast.LENGTH_LONG).show());
            }
        });
    }

    private boolean write(String key, Object value) {
        try {
            if (value instanceof Boolean flag) value = flag ? 1 : 0;
            if (value instanceof Integer number) {
                return Settings.Secure.putInt(context.getContentResolver(), key, number);
            }
            return Settings.Secure.putString(context.getContentResolver(), key, (String) value);
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private boolean canWrite() {
        return context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Compare the same keys the hook restores, including settings from older app versions. */
    void checkPersistence(boolean retry, Consumer<SyncState> callback) {
        Intent intent = snapshot();
        if (retry) context.sendBroadcast(intent);
        Bundle settings = intent.getExtras();
        writer.execute(() -> {
            SyncState state = sync(settings, retry);
            if (state == SyncState.SAVED) warned = false;
            main.post(() -> callback.accept(state));
        });
    }

    @SuppressWarnings("deprecation")
    private SyncState sync(Bundle settings, boolean retry) {
        if (!canWrite()) return SyncState.NEEDS_PERMISSION;
        try {
            boolean success = true;
            for (String key : settings.keySet()) {
                Object value = settings.get(key);
                if (retry && !write(key, value)) success = false;
                if (value instanceof Boolean flag) value = flag ? 1 : 0;
                if (value instanceof Integer number) {
                    int saved = Settings.Secure.getInt(context.getContentResolver(), key, Integer.MIN_VALUE);
                    if (saved != number) success = false;
                } else if (!value.equals(Settings.Secure.getString(context.getContentResolver(), key))) {
                    success = false;
                }
            }
            if (!canWrite()) return SyncState.NEEDS_PERMISSION;
            if (success) return SyncState.SAVED;
            return retry ? SyncState.FAILED : SyncState.OUT_OF_SYNC;
        } catch (SecurityException | IllegalArgumentException e) {
            return canWrite() ? SyncState.FAILED : SyncState.NEEDS_PERMISSION;
        }
    }

    String action(String key) {
        String fallback = Prefs.KEY_BATTERY_SINGLE_TAP_ACTION.equals(key) ? Prefs.DEFAULT_ACTION_BATTERY_TAP
                : Prefs.KEY_TIME_SINGLE_TAP_ACTION.equals(key) ? Prefs.DEFAULT_ACTION_TIME_TAP : "";
        return values.getString(key, fallback);
    }

    Intent snapshot() {
        Intent intent = new Intent(Prefs.ACTION_PREFS_CHANGED).setPackage("com.android.systemui");
        intent.putExtra(Prefs.KEY_GESTURE_ENABLED,
                values.getInt(Prefs.KEY_GESTURE_ENABLED, Prefs.DEFAULT_GESTURE_ENABLED) == 1);
        intent.putExtra(Prefs.KEY_OVERLAY_ENABLED,
                values.getInt(Prefs.KEY_OVERLAY_ENABLED, Prefs.DEFAULT_OVERLAY_ENABLED) == 1);
        intent.putExtra(Prefs.KEY_RELATIVE_BRIGHTNESS,
                values.getInt(Prefs.KEY_RELATIVE_BRIGHTNESS, Prefs.DEFAULT_RELATIVE_BRIGHTNESS) == 1);
        intent.putExtra(Prefs.KEY_LOGGING_ENABLED,
                values.getInt(Prefs.KEY_LOGGING_ENABLED, Prefs.DEFAULT_LOGGING_ENABLED) == 1);
        intent.putExtra(Prefs.KEY_HAPTIC_INTENSITY,
                values.getInt(Prefs.KEY_HAPTIC_INTENSITY, Prefs.DEFAULT_HAPTIC_INTENSITY));
        intent.putExtra(Prefs.KEY_SWIPE_SENSITIVITY,
                values.getInt(Prefs.KEY_SWIPE_SENSITIVITY, Prefs.DEFAULT_SWIPE_SENSITIVITY));
        for (String key : new String[] {
                Prefs.KEY_BATTERY_SINGLE_TAP_ACTION, Prefs.KEY_BATTERY_DOUBLE_TAP_ACTION, Prefs.KEY_BATTERY_LONG_TAP_ACTION,
                Prefs.KEY_TIME_SINGLE_TAP_ACTION, Prefs.KEY_TIME_DOUBLE_TAP_ACTION, Prefs.KEY_TIME_LONG_TAP_ACTION,
                Prefs.KEY_STATUSBAR_SINGLE_TAP_ACTION, Prefs.KEY_STATUSBAR_DOUBLE_TAP_ACTION, Prefs.KEY_STATUSBAR_LONG_TAP_ACTION
        }) {
            intent.putExtra(key, action(key));
        }
        return intent;
    }

    static int hapticLabel(int value) {
        return switch (value) {
            case 0 -> R.string.haptic_off;
            case 1 -> R.string.haptic_subtle;
            case 3 -> R.string.haptic_strong;
            default -> R.string.haptic_normal;
        };
    }
}
