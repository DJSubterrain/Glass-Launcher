package com.glasslauncher;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Lets the launcher lock the screen, open the notification tray and show recent apps. Android only allows
 * these through an accessibility service. The service does not read the screen: it ignores every event.
 */
public class GestureService extends AccessibilityService {
    static volatile GestureService instance;
    private RingOverlay ring;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        ring = new RingOverlay(this);
        ring.start();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        if (ring != null) {
            ring.configurationChanged();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        if (ring != null) {
            ring.stop();
            ring = null;
        }
        return super.onUnbind(intent);
    }
}
