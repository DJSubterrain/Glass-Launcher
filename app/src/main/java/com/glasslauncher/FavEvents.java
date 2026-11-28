package com.glasslauncher;

import android.view.View;

/** What the arc and the panel tell the home screen. */
interface FavEvents {
    /** A shortcut was tapped. */
    void onRun(String key, View from);

    /** The view opened or closed. */
    void onOpenChanged(boolean open);

    /** The person opened it themselves (by swiping the panel's handle). */
    void onUserOpen();
}
