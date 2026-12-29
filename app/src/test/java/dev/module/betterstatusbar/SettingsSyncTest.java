package dev.module.betterstatusbar;

import android.Manifest;
import android.app.Application;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContextWrapper;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSettings;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SettingsSyncTest {
    private Application app;
    private ShadowApplication shadow;
    private ModulePreferences prefs;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        shadow = Shadow.extract(app);
        prefs = new ModulePreferences(app, Runnable::run);
    }

    private ModulePreferences.SyncState state(boolean retry) {
        AtomicReference<ModulePreferences.SyncState> result = new AtomicReference<>();
        prefs.checkPersistence(retry, result::set);
        ShadowLooper.idleMainLooper();
        return result.get();
    }

    @Test public void afterGrantRetryMigratesAllExistingSettingsWithoutChangingLanguage() {
        shadow.denyPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        prefs.values.edit().putInt(Prefs.KEY_RELATIVE_BRIGHTNESS, 1)
                .putInt(Prefs.KEY_SWIPE_SENSITIVITY, 240)
                .putInt(Prefs.KEY_LOGGING_ENABLED, 1)
                .putString(Prefs.KEY_TIME_LONG_TAP_ACTION, Prefs.ACTION_SYSTEM_LOCK_SCREEN)
                .putString(Prefs.KEY_LANGUAGE, "zh").apply();
        assertEquals(ModulePreferences.SyncState.NEEDS_PERMISSION, state(true));
        ContentResolver resolver = app.getContentResolver();
        assertNull(Settings.Secure.getString(resolver, Prefs.KEY_SWIPE_SENSITIVITY));
        shadow.grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        assertEquals(ModulePreferences.SyncState.OUT_OF_SYNC, state(false));
        assertEquals(ModulePreferences.SyncState.SAVED, state(true));
        assertEquals(1, Settings.Secure.getInt(resolver, Prefs.KEY_RELATIVE_BRIGHTNESS, -1));
        assertEquals(240, Settings.Secure.getInt(resolver, Prefs.KEY_SWIPE_SENSITIVITY, -1));
        assertEquals(1, Settings.Secure.getInt(resolver, Prefs.KEY_LOGGING_ENABLED, -1));
        assertEquals(Prefs.ACTION_SYSTEM_LOCK_SCREEN, Settings.Secure.getString(resolver, Prefs.KEY_TIME_LONG_TAP_ACTION));
        assertEquals(Prefs.DEFAULT_ACTION_BATTERY_TAP, Settings.Secure.getString(resolver, Prefs.KEY_BATTERY_SINGLE_TAP_ACTION));
        assertNull(Settings.Secure.getString(resolver, Prefs.KEY_LANGUAGE));
        assertEquals("zh", prefs.values.getString(Prefs.KEY_LANGUAGE, ""));
        assertEquals(ModulePreferences.SyncState.SAVED, state(false));
        Settings.Secure.putInt(resolver, Prefs.KEY_LOGGING_ENABLED, 0);
        assertEquals(ModulePreferences.SyncState.OUT_OF_SYNC, state(false));
        shadow.denyPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        assertEquals(ModulePreferences.SyncState.NEEDS_PERMISSION, state(false));
    }

    @Implements(Settings.Secure.class)
    public static class RejectWrites extends ShadowSettings.ShadowSecure {
        @Implementation protected static boolean putInt(ContentResolver resolver, String key, int value) {
            if (key.equals(Prefs.KEY_RELATIVE_BRIGHTNESS)) return false;
            return ShadowSettings.ShadowSecure.putInt(resolver, key, value);
        }

        @Implementation protected static boolean putString(ContentResolver resolver, String key, String value) {
            if (key.equals(Prefs.KEY_TIME_LONG_TAP_ACTION)) throw new SecurityException("denied");
            return ShadowSettings.ShadowSecure.putString(resolver, key, value);
        }
    }

    @Test @Config(shadows = RejectWrites.class)
    public void failedWritesPreserveLocalAndLiveValuesWithoutReportingSuccess() {
        shadow.grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        prefs.putInt(Prefs.KEY_RELATIVE_BRIGHTNESS, 1);
        prefs.putAction(Prefs.KEY_TIME_LONG_TAP_ACTION, Prefs.ACTION_SYSTEM_LOCK_SCREEN);
        assertEquals(ModulePreferences.SyncState.FAILED, state(true));
        assertTrue(prefs.snapshot().getBooleanExtra(Prefs.KEY_RELATIVE_BRIGHTNESS, false));
        assertEquals(Prefs.ACTION_SYSTEM_LOCK_SCREEN, prefs.action(Prefs.KEY_TIME_LONG_TAP_ACTION));
        assertNull(Settings.Secure.getString(app.getContentResolver(), Prefs.KEY_TIME_LONG_TAP_ACTION));
        assertEquals(ModulePreferences.SyncState.OUT_OF_SYNC, state(false));
    }

    @Test public void relativeAndFullNamesLaunchTheSameDeclaredActivity() {
        AtomicReference<Intent> started = new AtomicReference<>();
        ContextWrapper context = new ContextWrapper(app) {
            @Override public void startActivity(Intent intent) { started.set(intent); }
        };
        StatusBarActionManager manager = new StatusBarActionManager();
        for (String name : new String[]{".SettingsActivity", SettingsActivity.class.getName()}) {
            manager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.SINGLE_TAP,
                    "intent:" + app.getPackageName() + "/" + name);
            assertTrue(manager.handleGesture(context, new View(app), StatusBarGestureDetector.GestureType.SINGLE_TAP));
            assertEquals(new ComponentName(app, SettingsActivity.class), started.get().getComponent());
        }
        manager.updateAction(StatusBarActionManager.Area.BACKGROUND, StatusBarGestureDetector.GestureType.SINGLE_TAP,
                "intent:android.settings.SETTINGS");
        assertTrue(manager.handleGesture(context, new View(app), StatusBarGestureDetector.GestureType.SINGLE_TAP));
        assertEquals(Settings.ACTION_SETTINGS, started.get().getAction());
    }

    @Test public void malformedComponentsAreRejectedBeforeSavingOrLaunching() {
        for (String bad : new String[]{"intent:", "intent:/", "intent:pkg/", "intent:pkg/.",
                "intent:/.Page", "intent:pkg/.Page/Extra", "intent:x..y/.Page", "intent:a b"}) {
            assertNull(bad, StatusBarActionManager.parseAction(bad));
        }
    }
}
