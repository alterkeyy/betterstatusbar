package dev.module.betterstatusbar;

import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.appcompat.widget.SeslProgressBar;
import androidx.appcompat.widget.SeslSeekBar;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;

import java.util.Arrays;

import dev.oneuiproject.oneui.widget.SeekBarPlus;
import dev.oneuiproject.oneui.widget.SwitchItemView;

public class SettingsFragment extends Fragment {
    private ModulePreferences prefs;
    private AlertDialog dialog;

    public SettingsFragment() {
        super(R.layout.fragment_settings);
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        prefs = new ModulePreferences(requireContext());
        prefs.bindSwitch(view.findViewById(R.id.sw_gesture), Prefs.KEY_GESTURE_ENABLED,
                Prefs.DEFAULT_GESTURE_ENABLED, null);
        prefs.bindSwitch(view.findViewById(R.id.sw_overlay), Prefs.KEY_OVERLAY_ENABLED,
                Prefs.DEFAULT_OVERLAY_ENABLED, null);

        SwitchItemView relative = view.findViewById(R.id.sw_relative);
        SeekBarPlus sensitivity = view.findViewById(R.id.slider_sensitivity);
        TextView sensitivityLabel = view.findViewById(R.id.txt_sensitivity_val);
        Runnable updateSensitivity = () -> {
            sensitivity.setEnabled(relative.isChecked());
            sensitivityLabel.setText(relative.isChecked()
                    ? getString(R.string.sensitivity_value, prefs.values.getInt(
                            Prefs.KEY_SWIPE_SENSITIVITY, Prefs.DEFAULT_SWIPE_SENSITIVITY))
                    : getString(R.string.sensitivity_disabled));
        };
        prefs.bindSwitch(relative, Prefs.KEY_RELATIVE_BRIGHTNESS,
                Prefs.DEFAULT_RELATIVE_BRIGHTNESS, updateSensitivity);
        bindSlider(sensitivity, Prefs.KEY_SWIPE_SENSITIVITY, Prefs.DEFAULT_SWIPE_SENSITIVITY,
                10, 500, 10, updateSensitivity);
        TextView haptic = view.findViewById(R.id.txt_haptic_val);
        bindSlider(view.findViewById(R.id.slider_haptic), Prefs.KEY_HAPTIC_INTENSITY,
                Prefs.DEFAULT_HAPTIC_INTENSITY, 0, 3, 1, () -> haptic.setText(ModulePreferences.hapticLabel(
                        prefs.values.getInt(Prefs.KEY_HAPTIC_INTENSITY, Prefs.DEFAULT_HAPTIC_INTENSITY))));

        bindAction(view, R.id.row_battery_single, R.string.tap_single, R.string.battery_single_tap, Prefs.KEY_BATTERY_SINGLE_TAP_ACTION);
        bindAction(view, R.id.row_battery_double, R.string.tap_double, R.string.battery_double_tap, Prefs.KEY_BATTERY_DOUBLE_TAP_ACTION);
        bindAction(view, R.id.row_battery_long, R.string.tap_long, R.string.battery_long_tap, Prefs.KEY_BATTERY_LONG_TAP_ACTION);
        bindAction(view, R.id.row_time_single, R.string.tap_single, R.string.time_single_tap, Prefs.KEY_TIME_SINGLE_TAP_ACTION);
        bindAction(view, R.id.row_time_double, R.string.tap_double, R.string.time_double_tap, Prefs.KEY_TIME_DOUBLE_TAP_ACTION);
        bindAction(view, R.id.row_time_long, R.string.tap_long, R.string.time_long_tap, Prefs.KEY_TIME_LONG_TAP_ACTION);
        bindAction(view, R.id.row_status_single, R.string.tap_single, R.string.statusbar_single_tap, Prefs.KEY_STATUSBAR_SINGLE_TAP_ACTION);
        bindAction(view, R.id.row_status_double, R.string.tap_double, R.string.statusbar_double_tap, Prefs.KEY_STATUSBAR_DOUBLE_TAP_ACTION);
        bindAction(view, R.id.row_status_long, R.string.tap_long, R.string.statusbar_long_tap, Prefs.KEY_STATUSBAR_LONG_TAP_ACTION);
        bindLanguage(view.findViewById(R.id.row_language));
    }

    private void bindSlider(SeekBarPlus bar, String key, int fallback, int min, int max,
                            int step, Runnable refresh) {
        bar.setMode(SeslProgressBar.MODE_EXPAND);
        bar.setMax((max - min) / step);
        bar.setProgress((prefs.values.getInt(key, fallback) - min) / step);
        refresh.run();
        bar.setOnSeekBarChangeListener(new SeslSeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeslSeekBar slider, int progress, boolean user) {
                if (user) {
                    prefs.putInt(key, min + progress * step);
                    refresh.run();
                }
            }
            @Override public void onStartTrackingTouch(SeslSeekBar slider) {}
            @Override public void onStopTrackingTouch(SeslSeekBar slider) {}
        });
    }

    private void bindLanguage(View row) {
        TextView label = row.findViewById(R.id.action_label);
        TextView value = row.findViewById(R.id.action_value);
        label.setText(R.string.language_title);
        String[] options = {getString(R.string.language_system_default),
                getString(R.string.language_chinese), getString(R.string.language_english)};
        String[] tags = {"", "zh", "en"};
        value.setText(options[languageIndex(tags)]);
        row.setOnClickListener(v -> dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.language_title)
                .setSingleChoiceItems(options, languageIndex(tags), (d, which) -> {
                    d.dismiss();
                    prefs.values.edit().putString(Prefs.KEY_LANGUAGE, tags[which]).apply();
                    value.setText(options[which]);
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(
                            which == 1 ? "zh-CN" : tags[which]));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private int languageIndex(String[] tags) {
        return Math.max(0, Arrays.asList(tags).indexOf(prefs.values.getString(Prefs.KEY_LANGUAGE, "")));
    }

    private void bindAction(View page, int rowId, int labelId, int titleId, String key) {
        View row = page.findViewById(rowId);
        TextView label = row.findViewById(R.id.action_label);
        TextView value = row.findViewById(R.id.action_value);
        label.setText(labelId);
        value.setText(Prefs.getActionLabel(requireContext(), prefs.action(key)));
        row.setOnClickListener(v -> {
            String[] choices = {"", Prefs.ACTION_SYSTEM_DARK_MODE, Prefs.ACTION_SYSTEM_POWER_SAVE,
                    Prefs.ACTION_SYSTEM_LOCK_SCREEN, Prefs.DEFAULT_ACTION_BATTERY_TAP, Prefs.DEFAULT_ACTION_TIME_TAP};
            String[] options = new String[choices.length + 1];
            for (int i = 0; i < choices.length; i++) {
                options[i] = Prefs.getActionLabel(requireContext(), choices[i]);
            }
            options[choices.length] = getString(R.string.action_custom_intent);
            int current = Arrays.asList(choices).indexOf(prefs.action(key));
            dialog = new AlertDialog.Builder(requireContext())
                    .setTitle(getString(R.string.select_action_title, getString(titleId)))
                    .setSingleChoiceItems(options, current < 0 ? choices.length : current, (d, which) -> {
                        d.dismiss();
                        if (which == choices.length) showCustomIntent(key, value);
                        else applyAction(key, choices[which], value);
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void showCustomIntent(String key, TextView value) {
        AppCompatEditText input = new AppCompatEditText(requireContext());
        String current = prefs.action(key);
        input.setText(current.startsWith("intent:") ? current : "intent:");
        input.setSelection(input.length());
        input.setSingleLine(true);
        input.setHint(R.string.action_custom_intent);
        LinearLayout container = new LinearLayout(requireContext());
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input, new LinearLayout.LayoutParams(-1, -2));

        dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.set_custom_intent_title)
                .setMessage(R.string.set_custom_intent_message)
                .setView(container)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        input.requestFocus();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String action = input.getText().toString().trim();
            if (!action.isEmpty() && !action.matches("intent:[^/\\s]+(/[^/\\s]+)?")) {
                input.setError(getString(R.string.invalid_format));
                return;
            }
            applyAction(key, action, value);
            dialog.dismiss();
        });
    }

    private void applyAction(String key, String action, TextView value) {
        if (!prefs.putAction(key, action)) {
            Toast.makeText(requireContext(), R.string.permission_missing, Toast.LENGTH_SHORT).show();
        }
        value.setText(Prefs.getActionLabel(requireContext(), action));
    }

    @Override public void onDestroyView() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
        super.onDestroyView();
    }
}
