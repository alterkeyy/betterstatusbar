package dev.module.betterstatusbar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;

import dev.oneuiproject.oneui.widget.SwitchItemView;
import kotlin.Unit;

/** One snapshot for the hook, including when a change came from the log tab. */
final class ModulePreferences {
    private final Context context;
    final SharedPreferences values;

    ModulePreferences(Context context) {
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
        try {
            Settings.Secure.putInt(context.getContentResolver(), key, value);
        } catch (SecurityException ignored) {
            // Without the optional ADB grant the live update still works.
        }
        context.sendBroadcast(snapshot());
    }

    boolean putAction(String key, String action) {
        values.edit().putString(key, action).apply();
        boolean persisted;
        try {
            persisted = Settings.Secure.putString(context.getContentResolver(), key, action);
        } catch (SecurityException ignored) {
            persisted = false;
        }
        context.sendBroadcast(snapshot());
        return persisted;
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
