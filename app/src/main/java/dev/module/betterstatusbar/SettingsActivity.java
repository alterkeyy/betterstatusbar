package dev.module.betterstatusbar;

/** Keep the existing exported settings shortcut on the same UI and preference path. */
public class SettingsActivity extends MainActivity {
    @Override int initialPage() {
        return R.id.navigation_settings;
    }
}
