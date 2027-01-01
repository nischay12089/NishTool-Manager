package com.android.nishtools;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.Locale;

/**
 * Battery use since the charger was last unplugged, split by screen state: screen-on and screen-off
 * time and drain, and inside screen-off how long the CPU was in deep sleep (elapsedRealtime keeps
 * counting in suspend, uptimeMillis does not). Samples are taken on every screen/charger change and on
 * GameService's ticks, and kept in device-protected prefs so a service restart loses nothing.
 */
final class BatteryTracker {
    private static final String CHANNEL = "battery";
    private static final int NOTIFY_ID = 1;
    private static final String KEY_ENABLED = "tracking_enabled";
    private static BatteryTracker sInstance;

    private final Context ctx;
    private final SharedPreferences sp;
    private final BatteryManager bm;

    private boolean enabled;

    // totals since unplug
    private long onMs, offMs, deepMs, awakeMs;
    private long onUah, offUah; // charge used, from the fuel gauge's charge counter
    private int onLvl, offLvl; // percent drops, used when the charge counter is missing
    private long unplugWall;
    // last sample
    private long lastEl, lastUp, lastUah;
    private int lastLvl;
    private boolean screenOn, charging;
    private long capacityUah; // estimated full charge, for turning µAh into percent

    static synchronized BatteryTracker get(Context c) {
        if (sInstance == null) sInstance = new BatteryTracker(c.getApplicationContext());
        return sInstance;
    }

    private BatteryTracker(Context c) {
        ctx = c.createDeviceProtectedStorageContext();
        sp = ctx.getSharedPreferences("battery", Context.MODE_PRIVATE);
        bm = c.getSystemService(BatteryManager.class);
        enabled = sp.getBoolean(KEY_ENABLED, true);
        onMs = sp.getLong("onMs", 0); offMs = sp.getLong("offMs", 0);
        deepMs = sp.getLong("deepMs", 0); awakeMs = sp.getLong("awakeMs", 0);
        onUah = sp.getLong("onUah", 0); offUah = sp.getLong("offUah", 0);
        onLvl = sp.getInt("onLvl", 0); offLvl = sp.getInt("offLvl", 0);
        unplugWall = sp.getLong("unplugWall", System.currentTimeMillis());
        capacityUah = sp.getLong("capUah", 0);
        // elapsedRealtime restarts at boot: samples from an older boot only re-baseline
        boolean sameBoot = Math.abs(sp.getLong("bootWall", 0) - bootWall()) < 60_000;
        lastEl = sameBoot ? sp.getLong("lastEl", 0) : 0;
        lastUp = sp.getLong("lastUp", 0);
        lastUah = sp.getLong("lastUah", -1);
        lastLvl = sp.getInt("lastLvl", -1);
        screenOn = c.getSystemService(PowerManager.class).isInteractive();
        charging = isPluggedNow();
    }

    synchronized boolean isEnabled() {
        return enabled;
    }

    synchronized void setEnabled(boolean on) {
        if (enabled == on) return;
        enabled = on;
        sp.edit().putBoolean(KEY_ENABLED, on).apply();
        if (!on) {
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null) nm.cancel(NOTIFY_ID);
            return;
        }
        // Re-baseline on re-enable so time spent disabled is not counted as drain.
        lastEl = SystemClock.elapsedRealtime();
        lastUp = SystemClock.uptimeMillis();
        lastUah = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        lastLvl = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        screenOn = ctx.getSystemService(PowerManager.class).isInteractive();
        charging = isPluggedNow();
        save();
        publish();
    }

    /** Adds the time and charge since the last sample to the bucket for the state it was spent in. */
    synchronized void sample() {
        if (!enabled) return;
        long el = SystemClock.elapsedRealtime(), up = SystemClock.uptimeMillis();
        long uah = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        int lvl = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        long dEl = el - lastEl, dUp = up - lastUp;
        if (lastEl > 0 && dEl > 0 && dUp >= 0 && !charging) {
            long dUah = (uah > 0 && lastUah > 0) ? Math.max(0, lastUah - uah) : 0;
            int dLvl = (lvl >= 0 && lastLvl >= 0) ? Math.max(0, lastLvl - lvl) : 0;
            if (screenOn) {
                onMs += dEl; onUah += dUah; onLvl += dLvl;
            } else {
                offMs += dEl; offUah += dUah; offLvl += dLvl;
                deepMs += Math.max(0, dEl - dUp);
                awakeMs += Math.min(dEl, dUp);
            }
        }
        if (uah > 0 && lvl > 0) capacityUah = uah * 100L / lvl;
        lastEl = el; lastUp = up; lastUah = uah; lastLvl = lvl;
        save();
    }

    synchronized void onScreen(boolean on) {
        sample();
        screenOn = on;
    }

    synchronized void onPower(boolean plugged) {
        if (enabled) sample();
        charging = plugged;
        if (enabled && !plugged) { // a new discharge cycle starts
            onMs = offMs = deepMs = awakeMs = onUah = offUah = 0;
            onLvl = offLvl = 0;
            unplugWall = System.currentTimeMillis();
            save();
        }
    }

    /** "Now: 804 mA • 34.7° • 3h 43m" */
    synchronized String headline() {
        return "Now: " + nowMa() + " • " + tempText() + " • " + sinceText();
    }

    String nowMa() {
        long ua = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        return ua == Long.MIN_VALUE ? "n/a" : (Math.abs(ua) / 1000) + " mA";
    }

    String tempText() {
        return String.format(Locale.US, "%.1f°", tempC());
    }

    synchronized String sinceText() {
        return charging ? "charging" : dur(System.currentTimeMillis() - unplugWall);
    }

    synchronized String[] lines() {
        float onPct = pct(onUah, onLvl), offPct = pct(offUah, offLvl);
        long off = Math.max(1, deepMs + awakeMs);
        return new String[] {
                String.format(Locale.US, "Active: %.1f%%/h • Idle: %.1f%%/h", rate(onPct, onMs), rate(offPct, offMs)),
                String.format(Locale.US, "Screen On: %s • %.1f%% (%d mAh)", dur(onMs), onPct, onUah / 1000),
                String.format(Locale.US, "Screen Off: %s • %.1f%% (%d mAh)", dur(offMs), offPct, offUah / 1000),
                String.format(Locale.US, "Deep sleep: %s • %.1f%%", durS(deepMs), 100f * deepMs / off),
                String.format(Locale.US, "Awake: %s • %.1f%%", durS(awakeMs), 100f * awakeMs / off),
        };
    }

    /** The same totals as label/value pairs, for the Battery tab's table. */
    synchronized String[][] rows() {
        float onPct = pct(onUah, onLvl), offPct = pct(offUah, offLvl);
        long off = Math.max(1, deepMs + awakeMs);
        return new String[][] {
                { "Active drain", String.format(Locale.US, "%.1f%%/h", rate(onPct, onMs)) },
                { "Idle drain", String.format(Locale.US, "%.1f%%/h", rate(offPct, offMs)) },
                { "Screen on", String.format(Locale.US, "%s · %.1f%% · %d mAh", dur(onMs), onPct, onUah / 1000) },
                { "Screen off", String.format(Locale.US, "%s · %.1f%% · %d mAh", dur(offMs), offPct, offUah / 1000) },
                { "Deep sleep", String.format(Locale.US, "%s · %.1f%%", durS(deepMs), 100f * deepMs / off) },
                { "Awake", String.format(Locale.US, "%s · %.1f%%", durS(awakeMs), 100f * awakeMs / off) },
        };
    }

    int level() {
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    synchronized boolean isCharging() {
        return charging;
    }

    /** Posts or refreshes the silent notification. Needs POST_NOTIFICATIONS; quietly does nothing without it. */
    void publish() {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (!enabled) {
            nm.cancel(NOTIFY_ID);
            return;
        }
        if (!nm.areNotificationsEnabled()) return;
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Battery stats", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        String[] l = lines();
        Notification.InboxStyle style = new Notification.InboxStyle();
        for (String s : l) style.addLine(s);
        PendingIntent open = PendingIntent.getActivity(ctx, 0, new Intent(ctx, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(NOTIFY_ID, new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentTitle(headline())
                .setContentText(l[0])
                .setStyle(style)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build());
    }

    private float pct(long uah, int lvl) {
        return (capacityUah > 0 && uah > 0) ? 100f * uah / capacityUah : lvl;
    }

    private static float rate(float pct, long ms) {
        return ms < 60_000 ? 0f : pct * 3_600_000f / ms; // under a minute the rate is noise
    }

    private float tempC() {
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b == null ? 0f : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
    }

    private boolean isPluggedNow() {
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    static String dur(long ms) {
        long m = ms / 60_000;
        return m >= 60 ? (m / 60) + "h " + (m % 60) + "m" : m + "m";
    }

    static String durS(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? (s / 3600) + "h " + (s % 3600 / 60) + "m" : (s / 60) + "m " + (s % 60) + "s";
    }

    private void save() {
        sp.edit().putLong("onMs", onMs).putLong("offMs", offMs).putLong("deepMs", deepMs)
                .putLong("awakeMs", awakeMs).putLong("onUah", onUah).putLong("offUah", offUah)
                .putInt("onLvl", onLvl).putInt("offLvl", offLvl).putLong("unplugWall", unplugWall)
                .putLong("capUah", capacityUah).putLong("lastEl", lastEl).putLong("lastUp", lastUp)
                .putLong("lastUah", lastUah).putInt("lastLvl", lastLvl).putLong("bootWall", bootWall()).apply();
    }

    private static long bootWall() {
        return System.currentTimeMillis() - SystemClock.elapsedRealtime();
    }
}
