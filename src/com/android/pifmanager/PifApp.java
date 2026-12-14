package com.android.pifmanager;

import android.app.Application;
import android.content.Intent;

/** PifManager is persistent: system_server creates this at boot, which starts the game-touch service. */
public final class PifApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        startService(new Intent(this, GameService.class));
    }
}
