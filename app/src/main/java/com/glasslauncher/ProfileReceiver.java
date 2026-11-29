package com.glasslauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Wakes up when a profile is due to switch (and after a restart or an update), so the launcher is up to date when it is opened. */
public final class ProfileReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        LPrefs.bump(c);                 // the launcher draws itself again, with the new profile, when it is next shown
        Profiles.scheduleAlarm(c);
    }
}
