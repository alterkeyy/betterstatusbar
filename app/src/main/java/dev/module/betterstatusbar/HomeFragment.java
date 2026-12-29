package dev.module.betterstatusbar;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

public class HomeFragment extends Fragment {
    private AlertDialog grantDialog;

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
        ModulePreferences preferences = new ModulePreferences(requireContext());
        checkPersistence(view, preferences, false);
        SharedPreferences prefs = preferences.values;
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

    private void checkPersistence(View view, ModulePreferences preferences, boolean retry) {
        TextView detail = view.findViewById(R.id.persistence_detail);
        Button button = view.findViewById(R.id.sync_settings);
        button.setEnabled(false);
        detail.setText(retry ? R.string.persistence_saving : R.string.persistence_checking);
        preferences.checkPersistence(retry, state -> {
            if (getView() != view) return;
            detail.setText(switch (state) {
                case NEEDS_PERMISSION -> R.string.persistence_denied;
                case OUT_OF_SYNC -> R.string.persistence_pending;
                case SAVED -> R.string.persistence_saved;
                case FAILED -> R.string.persistence_failed;
            });
            boolean needsGrant = state == ModulePreferences.SyncState.NEEDS_PERMISSION;
            button.setText(needsGrant ? R.string.grant_help : R.string.sync_settings);
            button.setEnabled(true);
            button.setOnClickListener(v -> {
                if (needsGrant) showGrantHelp(view, preferences);
                else checkPersistence(view, preferences, true);
            });
        });
    }

    private void showGrantHelp(View view, ModulePreferences preferences) {
        grantDialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.grant_help)
                .setMessage(getString(R.string.grant_message, ModulePreferences.GRANT_COMMAND))
                .setNeutralButton(R.string.copy_command, (dialog, which) -> {
                    ClipboardManager clipboard = requireContext().getSystemService(ClipboardManager.class);
                    clipboard.setPrimaryClip(ClipData.newPlainText("ADB", ModulePreferences.GRANT_COMMAND));
                })
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.sync_settings,
                        (dialog, which) -> checkPersistence(view, preferences, true))
                .show();
    }

    @Override public void onDestroyView() {
        if (grantDialog != null) grantDialog.dismiss();
        grantDialog = null;
        super.onDestroyView();
    }
}
