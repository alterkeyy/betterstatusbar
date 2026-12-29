package dev.module.betterstatusbar;

import android.content.Intent;
import android.graphics.Insets;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.TextView;

import dev.oneuiproject.oneui.layout.ToolbarLayout;
import dev.oneuiproject.oneui.widget.BottomTabLayout;
import dev.oneuiproject.oneui.widget.SwitchItemView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class OneUiTest {
    @Test public void tabsRestoreSettingsAndRetainOnlyOneVisiblePage() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            assertTrue(activity.findViewById(R.id.toolbar_layout) instanceof ToolbarLayout);
            assertTrue(activity.findViewById(R.id.home_scroll).isShown());
            BottomTabLayout tabs = activity.findViewById(R.id.nav_view);
            assertEquals(3, tabs.getTabCount());
            tabs.setSelectedItem(R.id.navigation_settings);
            SwitchItemView relative = activity.findViewById(R.id.sw_relative);
            View sensitivity = activity.findViewById(R.id.slider_sensitivity);
            assertFalse(sensitivity.isEnabled());
            relative.performClick();
            assertTrue(sensitivity.isEnabled());
            tabs.setSelectedItem(R.id.navigation_log);
            assertFalse(relative.isShown());
            assertTrue(activity.findViewById(R.id.log_scroll).isShown());
            tabs.setSelectedItem(R.id.navigation_settings);
            assertSame(relative, activity.findViewById(R.id.sw_relative));
            controller.recreate();
            MainActivity restored = controller.get();
            assertTrue(restored.findViewById(R.id.settings_scroll).isShown());
            assertFalse(restored.findViewById(R.id.log_scroll).isShown());
            assertFalse(restored.findViewById(R.id.home_scroll).isShown());
            assertTrue(restored.findViewById(R.id.slider_sensitivity).isEnabled());
            assertEquals(3, restored.getSupportFragmentManager().getFragments().size());
        }
    }

    @Test @Config(qualifiers = "zh-rCN-night")
    public void shortcutOpensChineseSettingsAndRespectsSavedValues() {
        ModulePreferences prefs = new ModulePreferences(RuntimeEnvironment.getApplication());
        prefs.values.edit().putInt(Prefs.KEY_RELATIVE_BRIGHTNESS, 1)
                .putInt(Prefs.KEY_SWIPE_SENSITIVITY, 160).putInt(Prefs.KEY_OVERLAY_ENABLED, 0).apply();
        try (var controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            SettingsActivity activity = controller.get();
            SwitchItemView overlay = activity.findViewById(R.id.sw_overlay);
            assertFalse(overlay.isChecked());
            assertEquals("160%", ((TextView) activity.findViewById(R.id.txt_sensitivity_val)).getText().toString());
            activity.findViewById(R.id.sw_relative).performClick();
            assertFalse(activity.findViewById(R.id.slider_sensitivity).isEnabled());
            assertEquals("开启相对调节后可设置灵敏度",
                    ((TextView) activity.findViewById(R.id.txt_sensitivity_val)).getText().toString());
            assertEquals(160, prefs.values.getInt(Prefs.KEY_SWIPE_SENSITIVITY, 0));
        }
    }

    @Test public void changingLoggingPreservesGestureSettingsAndActionDefaults() {
        ModulePreferences prefs = new ModulePreferences(RuntimeEnvironment.getApplication());
        prefs.values.edit().putInt(Prefs.KEY_GESTURE_ENABLED, 0).putInt(Prefs.KEY_HAPTIC_INTENSITY, 3)
                .putString(Prefs.KEY_STATUSBAR_DOUBLE_TAP_ACTION, Prefs.ACTION_SYSTEM_LOCK_SCREEN).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            BottomTabLayout tabs = activity.findViewById(R.id.nav_view);
            tabs.setSelectedItem(R.id.navigation_log);
            activity.findViewById(R.id.sw_logging).performClick();
            ShadowApplication app = Shadow.extract(activity.getApplication());
            Intent updated = app.getBroadcastIntents().stream()
                    .filter(i -> Prefs.ACTION_PREFS_CHANGED.equals(i.getAction()))
                    .reduce((previous, latest) -> latest).orElseThrow();
            assertEquals("com.android.systemui", updated.getPackage());
            assertEquals(15, updated.getExtras().size());
            assertTrue(updated.getBooleanExtra(Prefs.KEY_LOGGING_ENABLED, false));
            assertFalse(updated.getBooleanExtra(Prefs.KEY_GESTURE_ENABLED, true));
            assertEquals(3, updated.getIntExtra(Prefs.KEY_HAPTIC_INTENSITY, -1));
            assertEquals(Prefs.DEFAULT_ACTION_BATTERY_TAP, updated.getStringExtra(Prefs.KEY_BATTERY_SINGLE_TAP_ACTION));
            assertEquals(Prefs.DEFAULT_ACTION_TIME_TAP, updated.getStringExtra(Prefs.KEY_TIME_SINGLE_TAP_ACTION));
            assertEquals(Prefs.ACTION_SYSTEM_LOCK_SCREEN, updated.getStringExtra(Prefs.KEY_STATUSBAR_DOUBLE_TAP_ACTION));
            tabs.setSelectedItem(R.id.navigation_settings);
            activity.findViewById(R.id.sw_gesture).performClick();
            assertTrue(prefs.snapshot().getBooleanExtra(Prefs.KEY_LOGGING_ENABLED, false));
            tabs.setSelectedItem(R.id.navigation_home);
            assertEquals(activity.getString(R.string.state_enabled),
                    ((TextView)activity.findViewById(R.id.stat_gestures)).getText().toString());
        }
    }

    @Test public void logsRefreshAfterWriteAndCanBeCleared() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            BottomTabLayout tabs = activity.findViewById(R.id.nav_view);
            tabs.setSelectedItem(R.id.navigation_log);
            View clear = activity.findViewById(R.id.btn_clear_logs);
            assertFalse(clear.isEnabled());
            new LogReceiver().onReceive(activity,
                    new Intent(Prefs.ACTION_GESTURE_LOG).putExtra(Prefs.EXTRA_LOG_MESSAGE, "Swipe test"));
            ShadowLooper.idleMainLooper();
            TextView output = activity.findViewById(R.id.txt_logs);
            assertTrue(output.getText().toString().contains("Swipe test"));
            clear.performClick();
            assertFalse(clear.isEnabled());
            assertEquals("", GestureLogger.getLogs(activity));
        }
    }

    @Test @Config(qualifiers = "w1024dp-h768dp-land")
    public void tabletDockIsCenteredAndKeepsNavigationInsets() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            ViewGroup screen = activity.findViewById(R.id.screen);
            View dock = activity.findViewById(R.id.floating_navigation);
            screen.dispatchApplyWindowInsets(new WindowInsets.Builder().setInsets(
                    WindowInsets.Type.systemBars(), Insets.of(34, 50, 12, 62)).build());
            int width = 2048, height = 1536;
            screen.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            screen.layout(0, 0, width, height);
            assertTrue(dock.getWidth() > 0);
            assertTrue(dock.getWidth() <= Math.round(318 * activity.getResources().getDisplayMetrics().density));
            assertTrue(dock.getBottom() < height - 62);
            assertEquals((width + 34 - 12) / 2f, (dock.getLeft() + dock.getRight()) / 2f, 1f);
            assertTrue(activity.findViewById(R.id.home_scroll).getPaddingBottom() > height - 62 - dock.getTop());
        }
    }
}
