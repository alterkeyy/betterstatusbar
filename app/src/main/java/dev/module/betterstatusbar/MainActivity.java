package dev.module.betterstatusbar;

import android.content.res.Configuration;
import android.graphics.Insets;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

import dev.oneuiproject.oneui.layout.ToolbarLayout;
import dev.oneuiproject.oneui.widget.BottomTabLayout;

public class MainActivity extends AppCompatActivity {
    private static final String PAGE = "page";
    private static final String EXPANDED = "expanded";
    private ToolbarLayout toolbar;
    private FloatingNavigation navigation;
    private BottomTabLayout tabs;
    private int currentPage;

    int initialPage() {
        return R.id.navigation_home;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        getWindow().setNavigationBarContrastEnforced(false);
        setContentView(R.layout.activity_main);

        View screen = findViewById(R.id.screen);
        screen.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsets.CONSUMED;
        });
        toolbar = findViewById(R.id.toolbar_layout);
        navigation = findViewById(R.id.floating_navigation);
        tabs = findViewById(R.id.nav_view);
        navigation.attachBackdrop(toolbar);

        int page = state == null ? initialPage() : state.getInt(PAGE, initialPage());
        tabs.setSelectedItem(page);
        showPage(page);
        if (state != null && !state.getBoolean(EXPANDED, true)) {
            toolbar.setExpanded(false, false);
        }
        tabs.setOnMenuItemClickListener(item -> {
            showPage(item.getItemId());
            return true;
        });
    }

    private void showPage(int page) {
        FragmentManager manager = getSupportFragmentManager();
        if (page == currentPage || manager.isStateSaved()) return;
        String tag = getResources().getResourceEntryName(page);
        Fragment target = manager.findFragmentByTag(tag);
        boolean home = page == R.id.navigation_home;
        boolean settings = page == R.id.navigation_settings;
        FragmentTransaction change = manager.beginTransaction().setReorderingAllowed(true);
        for (Fragment old : manager.getFragments()) {
            if (old != target && old.getId() == R.id.fragment_container && !old.isHidden()) {
                change.hide(old).setMaxLifecycle(old, Lifecycle.State.STARTED);
            }
        }
        if (target == null) {
            target = home ? new HomeFragment() : settings ? new SettingsFragment() : new LogFragment();
            change.add(R.id.fragment_container, target, tag);
        } else {
            change.show(target);
        }
        change.setMaxLifecycle(target, Lifecycle.State.RESUMED).commitNow();
        currentPage = page;
        toolbar.setTitle(getString(home ? R.string.app_name :
                settings ? R.string.settings_title : R.string.log_title));
        Configuration config = getResources().getConfiguration();
        // During Activity.onCreate the FragmentManager hasn't created the first view yet.
        View pageView = target.getView();
        toolbar.setExpanded(config.screenHeightDp >= 640 && config.fontScale <= 1.3f
                && (pageView == null || !pageView.canScrollVertically(-1)), false);
        navigation.select(tabs.findTab(page).getPosition());
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(PAGE, currentPage);
        outState.putBoolean(EXPANDED, toolbar.isExpanded());
        super.onSaveInstanceState(outState);
    }
}
