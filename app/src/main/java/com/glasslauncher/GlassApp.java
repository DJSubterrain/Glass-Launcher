package com.glasslauncher;

import android.app.Application;

public class GlassApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DebugLog.install(this);
    }
}
