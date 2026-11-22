package com.glasslauncher;

import android.content.ComponentName;

/** An app that can be launched. */
final class AppInfo {
    final String label;
    final String lower;
    final ComponentName cn;

    AppInfo(String label, ComponentName cn) {
        this.label = label;
        this.lower = label.toLowerCase();
        this.cn = cn;
    }
}
