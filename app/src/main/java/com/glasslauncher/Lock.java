package com.glasslauncher;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.widget.Toast;

/** Asks for the fingerprint, face or screen lock before something private is shown. */
final class Lock {
    private Lock() { }

    static final int REQ_UNLOCK = 88;
    private static Runnable pending;

    /** Runs ok only after the person has proved who they are. */
    static void require(Activity a, Runnable ok) {
        KeyguardManager km = (KeyguardManager) a.getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) {
            Toast.makeText(a, "Set a screen lock (PIN, pattern, password or fingerprint) in Android settings first, "
                    + "so hidden apps can be protected.", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                BiometricPrompt prompt = new BiometricPrompt.Builder(a)
                        .setTitle("Hidden apps")
                        .setSubtitle("Confirm it's you")
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                        .build();
                prompt.authenticate(new CancellationSignal(), a.getMainExecutor(),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                                ok.run();
                            }
                        });
                return;
            } catch (RuntimeException e) {
                // fall through to the screen lock screen below
            }
        }
        Intent in = km.createConfirmDeviceCredentialIntent("Hidden apps", "Confirm it's you");
        if (in == null) {
            Toast.makeText(a, "Could not ask for your screen lock.", Toast.LENGTH_LONG).show();
            return;
        }
        pending = ok;
        a.startActivityForResult(in, REQ_UNLOCK);
    }

    /** Call from onActivityResult; returns true when the result was ours. */
    static boolean onResult(int req, int result) {
        if (req != REQ_UNLOCK) {
            return false;
        }
        Runnable r = pending;
        pending = null;
        if (result == Activity.RESULT_OK && r != null) {
            r.run();
        }
        return true;
    }
}
