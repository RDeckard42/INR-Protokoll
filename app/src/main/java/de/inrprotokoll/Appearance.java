package de.inrprotokoll;

import android.content.res.Configuration;

enum Appearance {
    SYSTEM("Systemeinstellung"),
    LIGHT("Hell"),
    DARK("Dunkel");

    final String label;

    Appearance(String label) {
        this.label = label;
    }

    boolean isDark(Configuration config) {
        return this == DARK || (this == SYSTEM
                && (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
    }
}
