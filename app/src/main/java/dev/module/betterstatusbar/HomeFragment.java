package dev.module.betterstatusbar;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

public class HomeFragment extends Fragment {
    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        TextView version = view.findViewById(R.id.status_subtitle);
        version.setText(getString(R.string.version_info, BuildConfig.VERSION_NAME,
                getString(BuildConfig.DEBUG ? R.string.build_type_debug : R.string.build_type_release)));
        view.findViewById(R.id.btn_github).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/alterkeyy/betterstatusbar/issues")));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(requireContext(), R.string.no_browser, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override public void onResume() {
        super.onResume();
        View view = requireView();
        SharedPreferences prefs = new ModulePreferences(requireContext()).values;
        TextView gestures = view.findViewById(R.id.stat_gestures);
        TextView haptics = view.findViewById(R.id.stat_haptics);
        gestures.setText(prefs.getInt(Prefs.KEY_GESTURE_ENABLED, Prefs.DEFAULT_GESTURE_ENABLED) == 1
                ? R.string.state_enabled : R.string.state_disabled);
        haptics.setText(ModulePreferences.hapticLabel(
                prefs.getInt(Prefs.KEY_HAPTIC_INTENSITY, Prefs.DEFAULT_HAPTIC_INTENSITY)));

        boolean active = ModuleStatusChecker.isModuleActive();
        ImageView icon = view.findViewById(R.id.status_icon);
        TextView title = view.findViewById(R.id.status_title);
        TextView detail = view.findViewById(R.id.status_detail);
        icon.setImageResource(active ? R.drawable.ic_check_circle : R.drawable.ic_info);
        icon.setColorFilter(requireContext().getColor(active ? R.color.active : R.color.inactive));
        title.setText(active ? R.string.status_activated : R.string.status_not_activated);
        detail.setText(active ? getString(R.string.framework_version,
                ModuleStatusChecker.getModuleFramework(), ModuleStatusChecker.getModuleFrameworkVersion(),
                ModuleStatusChecker.getModuleApiVersion()) : getString(R.string.inactive_hint));
    }
}
