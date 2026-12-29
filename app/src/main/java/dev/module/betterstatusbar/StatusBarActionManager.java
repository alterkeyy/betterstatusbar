package dev.module.betterstatusbar;

import android.app.UiModeManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

public class StatusBarActionManager {
    private static final String TAG = "StatusBarActionManager";

    public enum Area {
        BATTERY,
        TIME,
        BACKGROUND
    }

    public static class ParsedAction {
        public final String intentAction;
        public final String pkg;
        public final String cls;
        public final String systemAction;

        public ParsedAction(String intentAction, String pkg, String cls, String systemAction) {
            this.intentAction = intentAction;
            this.pkg = pkg;
            this.cls = cls;
            this.systemAction = systemAction;
        }

        public boolean isSystem() {
            return systemAction != null;
        }

        public boolean isIntent() {
            return intentAction != null || (pkg != null && cls != null);
        }
    }

    private final Map<String, String> mActions = new HashMap<>();

    public void updateAction(Area area, StatusBarGestureDetector.GestureType gesture, String action) {
        mActions.put(getMapKey(area, gesture), action);
    }

    private String getMapKey(Area area, StatusBarGestureDetector.GestureType gesture) {
        return area.name() + "_" + gesture.name();
    }

    public boolean handleGesture(Context context, View view, StatusBarGestureDetector.GestureType gesture) {
        Area area = identifyArea(view);
        String action = mActions.get(getMapKey(area, gesture));
        
        if (action == null || action.isEmpty()) {
            return false;
        }

        return performAction(context, action);
    }

    private Area identifyArea(View view) {
        View current = view;
        while (current != null) {
            String name = current.getClass().getName();
            if (name.contains("BatteryMeterView")) {
                return Area.BATTERY;
            } else if (name.contains("Clock")) {
                return Area.TIME;
            }
            
            android.view.ViewParent parent = current.getParent();
            if (parent instanceof View) {
                current = (View) parent;
            } else {
                current = null;
            }
        }
        return Area.BACKGROUND;
    }

    private static boolean isQualifiedName(String value) {
        boolean start = true;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (start ? !Character.isJavaIdentifierStart(c)
                    : c != '.' && !Character.isJavaIdentifierPart(c)) return false;
            start = c == '.';
        }
        return !start;
    }

    public static ParsedAction parseAction(String action) {
        if (action == null) {
            return null;
        }

        if (action.startsWith("intent:")) {
            String intentStr = action.substring(7);
            if (intentStr.isEmpty() || intentStr.chars().anyMatch(Character::isWhitespace)) return null;
            int separator = intentStr.indexOf('/');
            if (separator >= 0) {
                String pkg = intentStr.substring(0, separator);
                String cls = intentStr.substring(separator + 1);
                String name = cls.startsWith(".") ? cls.substring(1) : cls;
                if (!isQualifiedName(pkg) || !isQualifiedName(name)) return null;
                return new ParsedAction(null, pkg, cls, null);
            } else {
                return new ParsedAction(intentStr, null, null, null);
            }
        } else if (action.startsWith("system:")) {
            return new ParsedAction(null, null, null, action.substring(7));
        }

        return null;
    }

    private boolean performAction(Context context, String action) {
        try {
            ParsedAction pa = parseAction(action);
            if (pa == null) return false;

            if (pa.isSystem()) {
                return performSystemAction(context, pa.systemAction);
            }

            Intent intent;
            if (pa.pkg != null && pa.cls != null) {
                intent = new Intent().setComponent(ComponentName.createRelative(pa.pkg, pa.cls));
            } else {
                intent = new Intent(pa.intentAction);
            }
            
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            Log.d(TAG, "performed action: " + action);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "failed to perform action " + action, t);
            return false;
        }
    }

    boolean performSystemAction(Context context, String systemAction) {
        try {
            if ("toggle_dark_mode".equals(systemAction)) {
                UiModeManager uiModeManager = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
                if (uiModeManager == null) return false;
                int currentMode = uiModeManager.getNightMode();
                int newMode = (currentMode == UiModeManager.MODE_NIGHT_YES) ? UiModeManager.MODE_NIGHT_NO : UiModeManager.MODE_NIGHT_YES;
                uiModeManager.setNightMode(newMode);
                return true;
            } else if ("toggle_power_save".equals(systemAction)) {
                PowerManager powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                if (powerManager == null) return false;
                boolean isEnabled = powerManager.isPowerSaveMode();
                boolean success = false;

                // 1. Try Settings.Global (standard for many ROMs to trigger battery saver)
                try {
                    android.provider.Settings.Global.putInt(context.getContentResolver(), "low_power", !isEnabled ? 1 : 0);
                    success = true;
                } catch (Throwable e) {
                    Log.e(TAG, "Settings.Global failed for low_power", e);
                }

                // 2. Try reflection (SystemApi, more direct if supported)
                String[] methodNames = {"setPowerSaveMode", "setPowerSaveModeEnabled"};
                for (String methodName : methodNames) {
                    try {
                        java.lang.reflect.Method m = powerManager.getClass().getMethod(methodName, boolean.class);
                        m.invoke(powerManager, !isEnabled);
                        success = true;
                        break;
                    } catch (Throwable ignored) {}
                }
                
                return success;
            } else if ("lock_screen".equals(systemAction)) {
                PowerManager powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                if (powerManager == null) return false;
                try {
                    java.lang.reflect.Method goToSleep = powerManager.getClass().getMethod("goToSleep", long.class);
                    goToSleep.invoke(powerManager, SystemClock.uptimeMillis());
                    return true;
                } catch (Throwable e) {
                    Log.e(TAG, "reflection failed for goToSleep", e);
                    return false;
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "failed to perform system action " + systemAction, t);
        }
        return false;
    }
}
