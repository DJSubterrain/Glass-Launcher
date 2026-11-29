package com.glasslauncher;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * An optional way to lock the screen without the accessibility switch. It asks for one power only:
 * to lock the screen. It cannot wipe the phone, change the password or read anything.
 */
public class LockAdmin extends DeviceAdminReceiver {

    private static ComponentName name(Context c) {
        return new ComponentName(c, LockAdmin.class);
    }

    private static DevicePolicyManager dpm(Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static boolean active(Context c) {
        DevicePolicyManager d = dpm(c);
        return d != null && d.isAdminActive(name(c));
    }

    /** Locks the screen now. False when the person has not turned the admin on. */
    static boolean lock(Context c) {
        DevicePolicyManager d = dpm(c);
        if (d == null || !d.isAdminActive(name(c))) {
            return false;
        }
        try {
            d.lockNow();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Android's own screen that asks the person to allow it. */
    static Intent enableIntent(Context c) {
        return new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, name(c))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, Strings.tr(c,
                        "Lets the launcher lock the screen when you double tap. It cannot wipe the phone or read anything."));
    }

    static void remove(Context c) {
        DevicePolicyManager d = dpm(c);
        if (d != null && d.isAdminActive(name(c))) {
            d.removeActiveAdmin(name(c));
        }
    }
}
