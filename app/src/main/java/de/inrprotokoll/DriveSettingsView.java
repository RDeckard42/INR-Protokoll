package de.inrprotokoll;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Keeps the existing settings layout in sync with background backup results. */
final class DriveSettingsView extends LinearLayout {
    private final TextView status;
    private final View retry;
    private final View disconnect;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> refresh();

    DriveSettingsView(android.content.Context context, TextView status, View retry, View disconnect) {
        super(context);
        setOrientation(VERTICAL);
        this.status = status;
        this.retry = retry;
        this.disconnect = disconnect;
        refresh();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        DriveBackup.settings(getContext()).registerOnSharedPreferenceChangeListener(listener);
        refresh();
    }

    @Override protected void onDetachedFromWindow() {
        DriveBackup.settings(getContext()).unregisterOnSharedPreferenceChangeListener(listener);
        super.onDetachedFromWindow();
    }

    private void refresh() {
        boolean connected = DriveBackup.enabled(getContext());
        status.setText(DriveBackup.status(getContext()));
        retry.setVisibility(connected ? VISIBLE : GONE);
        disconnect.setVisibility(connected ? VISIBLE : GONE);
    }
}
