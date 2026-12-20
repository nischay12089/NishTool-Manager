package com.android.nishtools;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * App state (config.json) and the scene.json it generates for the thermal daemon. Both live in
 * device-protected files/, i.e. /data/user_de/0/com.android.nishtools/files/, which the daemon
 * (mi_thermald: root, mlstrustedsubject, may read privapp_data_file) reads directly. Shared by the
 * activity and the service in one process, so every method is synchronized.
 */
final class ThermalConfig {
    private static final String TAG = "PifThermal";
    private static final String VENDOR_SCENE = "/vendor/etc/scene.json";

    /** Global profiles: id, label, and the top-level scene.json fields each one writes (see scene.rs). */
    static final String[] PROFILE_IDS = {"auto", "balanced", "performance", "battery", "nolimits", "gaming"};
    static final String[] PROFILE_LABELS = {
            "Auto (follow system power mode)", "Balanced", "Performance", "Battery saver",
            "No limits (sconfig 6)", "Gaming (sconfig 18 tgame)"};

    /** sconfig ids that have a profile file in thermal-map (docs/SCONFIGS.md); others fall back to backup. */
    static final int[] SCONFIGS = {0, 1, 5, 6, 7, 9, 10, 11, 14, 15, 16, 18, 19, 20, 25, 26, 27, 50, 57, 61,
            500, 501, 700, 701, 703};
    static final String[] SCONFIG_NAMES = {"normal", "huanji", "phone", "nolimits", "class0", "arvr",
            "navigation", "video", "videochat", "camera", "4k", "tgame", "mgame", "yuanshen", "xingtie",
            "highfps", "charge", "per-normal", "per-class0", "per-video", "hp-normal", "hp-mgame", "cgame",
            "cclassvideo", "recharge"};

    /** NotGameTurbo's manual tuning sliders: mode, label, max (min 0, default 2). */
    static final int[] TUNE_MODES = {TouchFeature.UP_THRESHOLD, TouchFeature.TOLERANCE,
            TouchFeature.AIM_SENSITIVITY, TouchFeature.TAP_STABILITY, TouchFeature.EDGE_FILTER};
    static final String[] TUNE_LABELS = {"Touch-up threshold", "Jitter tolerance", "Aim sensitivity",
            "Tap stability", "Edge rejection"};
    static final int[] TUNE_MAX = {4, 4, 4, 4, 3};
    static final int TUNE_DEF = 2;
    /** Expert mode (6) replaces the five sliders with one preset, 1..3, default 1. */
    static final int EXPERT_MIN = 1, EXPERT_MAX = 3, EXPERT_DEF = 1;
    /** Built-in scenes whose apps get game touch by default. */
    private static final List<String> GAME_SCENES = List.of("game", "genshin", "starrail");

    private static ThermalConfig instance;

    private final File dir;
    private final JSONObject base;
    private String profile = "auto";
    private boolean autoGames = true;
    /** Charging: battery current cap in mA (0 = none) and stop-at-% (100 = off), applied by the daemon. */
    private int chargeMaxMa = 0;
    private int chargeLimit = 100;
    /** "Top speed": no flat cap, and the daemon charges by the No limits profile's charge-current table. */
    private boolean chargeTopSpeed = false;
    private JSONObject apps = new JSONObject();
    private int rev;

    static synchronized ThermalConfig get(Context ctx) {
        if (instance == null) instance = new ThermalConfig(ctx.getApplicationContext());
        return instance;
    }

    private ThermalConfig(Context ctx) {
        // Device-protected: fixed path the daemon reads, readable before the first unlock.
        dir = ctx.createDeviceProtectedStorageContext().getFilesDir();
        base = loadBase(ctx);
        try {
            JSONObject c = new JSONObject(read(new File(dir, "config.json")));
            profile = c.optString("profile", profile);
            autoGames = c.optBoolean("autoGames", autoGames);
            chargeMaxMa = c.optInt("chargeMaxMa", chargeMaxMa);
            chargeLimit = c.optInt("chargeLimit", chargeLimit);
            chargeTopSpeed = c.optBoolean("chargeTopSpeed", chargeTopSpeed);
            apps = c.optJSONObject("apps") != null ? c.getJSONObject("apps") : apps;
        } catch (IOException | JSONException e) {
            Log.i(TAG, "no saved config, using defaults");
        }
    }

    /** The vendor's live table when readable, else the copy bundled at build time. */
    private static JSONObject loadBase(Context ctx) {
        try {
            return new JSONObject(read(new File(VENDOR_SCENE)));
        } catch (IOException | JSONException e) {
            Log.i(TAG, VENDOR_SCENE + " unreadable, using the bundled copy");
        }
        try (InputStream in = ctx.getAssets().open("scene.json")) {
            return new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("bundled scene.json is broken", e);
        }
    }

    synchronized int rev() { return rev; }
    synchronized String profile() { return profile; }
    synchronized boolean autoGames() { return autoGames; }

    synchronized void setProfile(String p) { profile = p; save(); }
    synchronized void setAutoGames(boolean on) { autoGames = on; save(); }
    /**
     * Charging speed presets: battery-side current at about 3.9 V; 0 = no cap (the charger's full speed).
     * "Top speed" shares its 0 = no-cap current with "90 W", but the daemon also charges by the stock No limits
     * profile's charge-current table (full current to a warmer skin temperature), whatever profile is active -
     * hence the separate {@link #SPEED_TOP} flag. See charge.rs in Nish-thermalizer.
     */
    static final int[] SPEED_MA = {3800, 8400, 0, 0};
    static final boolean[] SPEED_TOP = {false, false, false, true};
    static final String[] SPEED_LABELS = {"15 W", "33 W", "90 W", "Top speed"};

    static int speedIndex(int ma, boolean topSpeed) {
        for (int i = 0; i < SPEED_MA.length; i++) if (SPEED_MA[i] == ma && SPEED_TOP[i] == topSpeed) return i;
        return -1;
    }

    static String speedLabel(int ma, boolean topSpeed) {
        int i = speedIndex(ma, topSpeed);
        return i >= 0 ? SPEED_LABELS[i] : String.format(java.util.Locale.US, "%.1f A", ma / 1000f);
    }

    synchronized int chargeMaxMa() { return chargeMaxMa; }
    synchronized int chargeLimit() { return chargeLimit; }
    synchronized boolean chargeTopSpeed() { return chargeTopSpeed; }
    /** A custom current (the Settings slider): no preset, so also drops "Top speed". */
    synchronized void setChargeMaxMa(int ma) { chargeMaxMa = ma; chargeTopSpeed = false; save(); }
    synchronized void setChargeLimit(int pct) { chargeLimit = pct; save(); }
    /** A preset pick (the Quick Settings tile, or a preset segment in Settings). */
    synchronized void setCharge(int ma, boolean topSpeed) { chargeMaxMa = ma; chargeTopSpeed = topSpeed; save(); }

    /** Per-app entry copy, or null. Keys: scene, touch, super, expert, preset, t&lt;mode&gt;. */
    synchronized JSONObject app(String pkg) {
        JSONObject a = apps.optJSONObject(pkg);
        try {
            return a == null ? null : new JSONObject(a.toString());
        } catch (JSONException e) {
            return null;
        }
    }

    /** Per-app keys the Game touch tab owns; the Thermal tab owns only "scene". */
    static final List<String> TOUCH_KEYS = List.of("touch", "super", "expert", "preset", "t2", "t3", "t4", "t5", "t7");

    /**
     * Each tab edits its own keys of one shared entry: drop {@code drop}, merge {@code set}, and remove the
     * entry once it has neither a scene pin nor a touch setting.
     */
    synchronized void updateApp(String pkg, JSONObject set, Iterable<String> drop) {
        try {
            JSONObject a = apps.optJSONObject(pkg);
            if (a == null) a = new JSONObject();
            for (String k : drop) a.remove(k);
            for (Iterator<String> it = set.keys(); it.hasNext(); ) {
                String k = it.next();
                a.put(k, set.get(k));
            }
            if (a.optString("scene", "").isEmpty() && !a.has("touch")) apps.remove(pkg);
            else apps.put(pkg, a);
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
        save();
    }

    /** Apps with a scene pin (Thermal tab). */
    synchronized List<String> scenePackages() {
        List<String> out = new ArrayList<>();
        for (Iterator<String> it = apps.keys(); it.hasNext(); ) {
            String k = it.next();
            if (!apps.optJSONObject(k).optString("scene", "").isEmpty()) out.add(k);
        }
        return out;
    }

    /** Apps with their own touch setting (Game touch tab). */
    synchronized List<String> touchPackages() {
        List<String> out = new ArrayList<>();
        for (Iterator<String> it = apps.keys(); it.hasNext(); ) {
            String k = it.next();
            if (apps.optJSONObject(k).has("touch")) out.add(k);
        }
        return out;
    }

    /** Names of the built-in scenes, in match order. */
    synchronized List<String> sceneNames() {
        List<String> out = new ArrayList<>();
        JSONArray s = base.optJSONArray("scenes");
        for (int i = 0; s != null && i < s.length(); i++) out.add(s.optJSONObject(i).optString("name"));
        return out;
    }

    /** The built-in scene the daemon would pick for pkg (same match rules as scene.rs), or null. */
    synchronized String builtinScene(String pkg) {
        String exact = pkg.split(":", 2)[0];
        String lower = exact.toLowerCase();
        JSONArray s = base.optJSONArray("scenes");
        for (int i = 0; s != null && i < s.length(); i++) {
            JSONObject r = s.optJSONObject(i);
            if (contains(r.optJSONArray("packages"), exact, false)
                    || contains(r.optJSONArray("keywords"), lower, true)) return r.optString("name");
        }
        return null;
    }

    private static boolean contains(JSONArray a, String s, boolean substring) {
        for (int i = 0; a != null && i < a.length(); i++) {
            String v = a.optString(i);
            if (substring ? s.contains(v.toLowerCase()) : s.equals(v)) return true;
        }
        return false;
    }

    /** Touch settings to apply for pkg, or null when game touch is off for it. */
    synchronized JSONObject touchFor(String pkg) {
        JSONObject a = app(pkg);
        // only an explicit touch setting overrides the game list: a scene-only pin must not switch touch off
        if (a != null && a.has("touch")) return a.optBoolean("touch") ? a : null;
        String scene = builtinScene(pkg); // null for unmatched apps; List.of().contains(null) throws
        return autoGames && scene != null && GAME_SCENES.contains(scene) ? new JSONObject() : null;
    }

    // ---- persistence ----

    private void save() {
        rev++;
        try {
            JSONObject c = new JSONObject();
            c.put("profile", profile);
            c.put("autoGames", autoGames);
            c.put("chargeMaxMa", chargeMaxMa);
            c.put("chargeLimit", chargeLimit);
            c.put("chargeTopSpeed", chargeTopSpeed);
            c.put("apps", apps);
            write(new File(dir, "config.json"), c.toString(2));
            JSONObject scene = buildScene();
            File sceneFile = new File(dir, "scene.json");
            // Nothing to override: remove ours so the daemon follows the vendor table again.
            if (scene == null) sceneFile.delete();
            else write(sceneFile, scene.toString(1));
        } catch (IOException | JSONException e) {
            Log.e(TAG, "saving config failed", e);
        }
    }

    /** base + the user's per-app pins first (first match wins in the daemon) + the profile fields. */
    private JSONObject buildScene() throws JSONException {
        JSONObject out = new JSONObject(base.toString());
        out.remove("_comment");
        JSONArray scenes = new JSONArray();
        for (String pkg : scenePackages()) {
            String pin = apps.getJSONObject(pkg).optString("scene", "");
            JSONObject rule = pinRule(pin);
            if (rule == null) continue;
            rule.put("name", "user:" + pkg);
            rule.put("packages", new JSONArray().put(pkg));
            scenes.put(rule);
        }
        boolean pinned = scenes.length() > 0;
        JSONArray b = base.getJSONArray("scenes");
        for (int i = 0; i < b.length(); i++) scenes.put(b.get(i));
        out.put("scenes", scenes);

        boolean charging = chargeMaxMa > 0 || chargeLimit < 100 || chargeTopSpeed;
        if (charging) {
            JSONObject ch = new JSONObject();
            if (chargeMaxMa > 0) ch.put("max_ma", chargeMaxMa);
            if (chargeLimit < 100) ch.put("limit", chargeLimit);
            if (chargeTopSpeed) ch.put("top_speed", true);
            out.put("charge", ch);
        }
        switch (profile) {
            case "balanced": case "performance": case "battery": out.put("power_mode", profile); break;
            case "nolimits": out.put("force_sconfig", 6); break;
            case "gaming": out.put("force_sconfig", 18); break;
            case "auto": if (!pinned && !charging) return null; break;
            default: // "sconfig:N"
                out.put("force_sconfig", Integer.parseInt(profile.substring("sconfig:".length())));
        }
        return out;
    }

    /** "" = no pin; a built-in scene name copies its variants; "sconfig:N" is a fixed id. */
    private JSONObject pinRule(String pin) throws JSONException {
        if (pin.isEmpty()) return null;
        if (pin.startsWith("sconfig:")) {
            return new JSONObject().put("sconfig", Integer.parseInt(pin.substring("sconfig:".length())));
        }
        JSONArray b = base.getJSONArray("scenes");
        for (int i = 0; i < b.length(); i++) {
            JSONObject r = b.getJSONObject(i);
            if (!pin.equals(r.optString("name"))) continue;
            JSONObject v = new JSONObject();
            for (String k : new String[] {"sconfig", "performance", "optimize", "battery_saver"}) {
                if (r.has(k)) v.put(k, r.get(k));
            }
            return v;
        }
        return null; // scene vanished from the vendor table: drop the pin rather than break the file
    }

    static String sconfigLabel(int id) {
        for (int i = 0; i < SCONFIGS.length; i++) if (SCONFIGS[i] == id) return id + " (" + SCONFIG_NAMES[i] + ")";
        return String.valueOf(id);
    }

    private static String read(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            in.transferTo(b);
            return b.toString(StandardCharsets.UTF_8);
        }
    }

    /** tmp + rename, so the daemon's mtime watch never sees a half-written file. */
    private static void write(File f, String text) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        if (!tmp.renameTo(f)) throw new IOException("rename " + tmp + " failed");
    }
}
