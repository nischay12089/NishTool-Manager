/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: 2026 Nischay (nischay12089)
 * SPDX-License-Identifier: Apache-2.0
 *
 * Derived from NotGameTurbo (github.com/AdarshGrewal/android_packages_apps_NotGameTurbo), ported to Java and modified.
 */
package com.android.nishtools;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.Log;
import android.view.Display;

import org.json.JSONObject;

/**
 * Port of NotGameTurbo's GameModeService + TouchOrientationService: polls the foreground app every
 * 2 s and drives the touch HAL. On entering a game: tuning, game mode on, super report, panel
 * rotation (re-sent on every rotation). On leaving: super report off, game mode off. Tuning is not
 * reset on leave, same as the original.
 */
public final class GameService extends Service {
    private static final String TAG = "NishGame";
    private static final long POLL_MS = 2000;
    private static final long BATTERY_MS = 15_000; // notification refresh while the screen is on

    private HandlerThread thread;
    private Handler handler;
    private UsageStatsManager usage;
    private String lastForeground;
    private String active;
    private int appliedRev = -1;

    private BatteryTracker battery;
    private boolean screenOn = true;

    private final Runnable batteryTick = new Runnable() {
        @Override
        public void run() {
            if (!battery.isEnabled()) {
                battery.publish(); // ensures any stale notification is cleared
                return;
            }
            battery.sample();
            battery.publish();
            if (screenOn) handler.postDelayed(this, BATTERY_MS);
        }
    };

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(a) || Intent.ACTION_SCREEN_OFF.equals(a)) {
                screenOn = Intent.ACTION_SCREEN_ON.equals(a);
                battery.onScreen(screenOn);
            } else {
                battery.onPower(Intent.ACTION_POWER_CONNECTED.equals(a));
            }
            handler.removeCallbacks(batteryTick);
            handler.post(batteryTick); // publishes now; keeps ticking only while the screen is on
        }
    };

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            update();
            handler.postDelayed(this, POLL_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        usage = getSystemService(UsageStatsManager.class);
        thread = new HandlerThread("NishGame");
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(poll);
        battery = BatteryTracker.get(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(events, f, null, handler, Context.RECEIVER_NOT_EXPORTED);
        handler.post(batteryTick);
        Log.i(TAG, "started");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(poll);
        handler.removeCallbacks(batteryTick);
        unregisterReceiver(events);
        handler.post(() -> { if (active != null) leave(); });
        thread.quitSafely();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        handler.post(() -> { if (active != null) sendRotation(); });
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void update() {
        ThermalConfig cfg = ThermalConfig.get(this);
        String fg = foreground();
        if (fg == null) fg = lastForeground;
        lastForeground = fg;
        JSONObject touch = fg == null ? null : cfg.touchFor(fg);
        if (touch == null) {
            if (active != null) leave();
            return;
        }
        int rev = cfg.rev();
        if (fg.equals(active) && rev == appliedRev) return; // same game, settings unchanged
        boolean entering = active == null;
        active = fg;
        appliedRev = rev;
        Log.i(TAG, (entering ? "enter " : "update ") + fg);
        applyTuning(touch);
        if (entering) TouchFeature.set(TouchFeature.GAME_MODE, 1);
        TouchFeature.set(TouchFeature.SUPER_REPORT, touch.optBoolean("super", true) ? 1 : 0);
        if (entering) sendRotation();
    }

    private void leave() {
        Log.i(TAG, "leave " + active);
        active = null;
        TouchFeature.set(TouchFeature.SUPER_REPORT, 0);
        TouchFeature.set(TouchFeature.GAME_MODE, 0);
    }

    private static void applyTuning(JSONObject t) {
        if (t.optBoolean("expert", false)) {
            TouchFeature.set(TouchFeature.EXPERT_MODE, t.optInt("preset", ThermalConfig.EXPERT_DEF));
            return;
        }
        for (int mode : ThermalConfig.TUNE_MODES) TouchFeature.set(mode, t.optInt("t" + mode, ThermalConfig.TUNE_DEF));
    }

    private void sendRotation() {
        Display d = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        if (d != null) TouchFeature.set(TouchFeature.PANEL_ORIENTATION, d.getRotation());
    }

    /** Last app resumed in the past 10 s (NotGameTurbo's window); null when nothing changed. */
    private String foreground() {
        long now = System.currentTimeMillis();
        UsageEvents events = usage.queryEvents(now - 10_000, now);
        if (events == null) return null;
        UsageEvents.Event e = new UsageEvents.Event();
        String pkg = null;
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) pkg = e.getPackageName();
        }
        return pkg;
    }
}
