package dev.module.betterstatusbar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;

public class LogFragment extends Fragment {
    public LogFragment() {
        super(R.layout.fragment_log);
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshLogs();
        }
    };

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        new ModulePreferences(requireContext()).bindSwitch(view.findViewById(R.id.sw_logging),
                Prefs.KEY_LOGGING_ENABLED, Prefs.DEFAULT_LOGGING_ENABLED, null);
        view.findViewById(R.id.btn_clear_logs).setOnClickListener(v -> {
            GestureLogger.clearLogs(requireContext());
            refreshLogs();
        });
    }

    private void refreshLogs() {
        View view = requireView();
        TextView output = view.findViewById(R.id.txt_logs);
        String logs = GestureLogger.getLogs(requireContext());
        boolean empty = logs.isEmpty();
        view.findViewById(R.id.btn_clear_logs).setEnabled(!empty);
        output.setGravity(empty ? Gravity.CENTER : Gravity.START);
        output.setTypeface(empty ? Typeface.DEFAULT : Typeface.MONOSPACE);
        output.setTextColor(requireContext().getColor(empty ? R.color.secondary_text : R.color.main_text));
        output.setText(empty ? getString(R.string.log_empty) : logs);
        NestedScrollView scroll = view.findViewById(R.id.log_scroll);
        if (!empty) scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    @Override public void onResume() {
        super.onResume();
        requireContext().registerReceiver(receiver, new IntentFilter(LogReceiver.LOG_UPDATED),
                Context.RECEIVER_NOT_EXPORTED);
        refreshLogs();
    }

    @Override public void onPause() {
        requireContext().unregisterReceiver(receiver);
        super.onPause();
    }
}
