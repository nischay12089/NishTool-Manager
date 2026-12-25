package com.android.nishtools;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The spoof_* Settings.Secure values: their names, formats and rules. Ported from the Settings app of Project
 * Infinity X, which writes them, and checked against its framework engines, which read them.
 */
final class Spoof {
    static final String PIF = "spoof_pif_config";
    static final String PHOTOS = "spoof_pif_photos";
    static final String NETFLIX = "spoof_pif_netflix";
    static final String SNAPCHAT = "spoof_pif_snapchat";
    static final String KEYBOX = "spoof_trickystore_keybox";
    static final String PATCH = "spoof_trickystore_patch";
    static final String TARGETS = "spoof_trickystore_target";
    static final String GAMES = "spoof_gameprops_config";

    private Spoof() {
    }

    static boolean isOn(String value, boolean unset) {
        return value == null || value.isEmpty() ? unset : "1".equals(value) || "true".equalsIgnoreCase(value);
    }

    // -------------------------------------------------------------------------
    // Play Integrity Fix: one JSON object holding the Build fields and these options
    // -------------------------------------------------------------------------

    /** Key, title, summary, default. The names are the engine's own; anything else is taken for a Build field. */
    static final String[][] FLAGS = {
            { "spoofBuild", "Spoof build fields", "Apply the config's Build fields to DroidGuard", "true" },
            { "spoofProps", "Spoof system properties",
                    "Override fingerprint, security patch and other ro.* properties for DroidGuard", "true" },
            { "spoofProvider", "Spoof keystore provider",
                    "Block DroidGuard from reading key attestation certificates. "
                            + "Usually left off when a valid keybox is installed", "false" },
            { "spoofSignature", "Spoof ROM signature",
                    "Report a stock platform signature for the android package", "false" },
            { "spoofVendingBuild", "Spoof Play Store build",
                    "Apply the config's Build fields to the Play Store", "true" },
            { "spoofVendingSdk", "Spoof Play Store SDK level",
                    "Report SDK 32 to the Play Store. Only used when Play Store build spoofing is off", "false" },
    };
    static final String DEBUG = "DEBUG";
    static final String VERBOSE = "verboseLogs";
    static final List<String> VERBOSE_NAMES = List.of("Off", "Basic", "Detailed", "Full");
    static final List<String> VERBOSE_VALUES = List.of("0", "1", "2", "100");

    /** What a fingerprint spells out, in order: brand/product/device:release/id/incremental:type/tags. */
    static final List<String> FROM_FINGERPRINT =
            List.of("BRAND", "PRODUCT", "DEVICE", "RELEASE", "ID", "INCREMENTAL", "TYPE", "TAGS");
    private static final List<String> DISPLAY_ORDER = List.of("MODEL", "MANUFACTURER", "BRAND", "PRODUCT", "DEVICE",
            "FINGERPRINT", "SECURITY_PATCH", "ID", "RELEASE", "DEVICE_INITIAL_SDK_INT");
    private static final Pattern FINGERPRINT = Pattern.compile(
            "[^/:\\s]+/[^/:\\s]+/[^/:\\s]+:[^/:\\s]+/[^/:\\s]+/[^/:\\s]+:[^/:\\s]+/[^/:\\s]+");
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    /** A PIF file: a JSON object, or key=value lines with # and // comments. */
    static JSONObject parseConfig(String raw) throws JSONException {
        String s = raw == null ? "" : raw.replace("\uFEFF", "").trim();
        if (s.startsWith("{")) return new JSONObject(s);
        JSONObject o = new JSONObject();
        for (String l : s.split("\\R")) {
            String line = l.trim();
            int eq = line.indexOf('=');
            // identifier-like names only: a wrongly picked XML file must not pass for a config
            if (eq <= 0 || !line.substring(0, eq).trim().matches("[\\w.*-]+")) continue;
            o.put(line.substring(0, eq).trim(), line.substring(eq + 1).split("#", 2)[0].trim());
        }
        return o;
    }

    /** The stored config as ordered pairs; empty when there is none or it cannot be read. */
    static Map<String, String> readConfig(String raw) {
        try {
            return strings(parseConfig(raw));
        } catch (JSONException e) {
            return Collections.emptyMap();
        }
    }

    private static Map<String, String> strings(JSONObject o) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            m.put(k, o.optString(k));
        }
        return m;
    }

    /** The fields worth a row: the usual ones first, then any others; the options have their own switches. */
    static List<String> displayKeys(Map<String, String> config) {
        List<String> others = new ArrayList<>();
        for (String k : config.keySet()) {
            if (!DISPLAY_ORDER.contains(k) && !k.startsWith("spoof") && !k.equals(DEBUG) && !k.equals(VERBOSE)
                    && !k.equals("VERBOSE_LOGS")) others.add(k);
        }
        Collections.sort(others);
        List<String> keys = new ArrayList<>(DISPLAY_ORDER);
        keys.retainAll(config.keySet());
        keys.addAll(others);
        return keys;
    }

    static boolean validFingerprint(String s) {
        return FINGERPRINT.matcher(s.trim()).matches();
    }

    static Map<String, String> fingerprintFields(String fingerprint) {
        String[] parts = fingerprint.trim().split("[/:]");
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(parts.length, FROM_FINGERPRINT.size()); i++) {
            if (!parts[i].isEmpty()) m.put(FROM_FINGERPRINT.get(i), parts[i]);
        }
        return m;
    }

    /** Why a field cannot take this value, or null when it can. */
    static String valueProblem(String key, String value) {
        if (value.isEmpty()) return "Value cannot be empty";
        if ((key.equals("DEVICE_INITIAL_SDK_INT") || key.equals("SDK_INT")) && !value.matches("-?\\d{1,9}")) {
            return "Must be a whole number";
        }
        if (key.equals("SECURITY_PATCH") && !DATE.matcher(value).matches()) {
            return "Invalid patch level. Use YYYY-MM-DD";
        }
        return key.equals("FINGERPRINT") && !validFingerprint(value) ? "Invalid fingerprint format" : null;
    }

    /** Sets one field. A fingerprint also sets everything it spells out, and the device's launch SDK. */
    static void setValue(JSONObject config, String key, String value) throws JSONException {
        config.put(key, value);
        if (!key.equals("FINGERPRINT")) return;
        Map<String, String> parts = fingerprintFields(value);
        for (Map.Entry<String, String> e : parts.entrySet()) config.put(e.getKey(), e.getValue());
        config.put("DEVICE_INITIAL_SDK_INT", PifFetcher.initialSdk(parts.get("DEVICE")));
    }

    static void putDefaultFlags(JSONObject config) throws JSONException {
        for (String[] f : FLAGS) if (!config.has(f[0])) config.put(f[0], f[3]);
        if (!config.has(DEBUG)) config.put(DEBUG, "false");
    }

    static void clearFlags(JSONObject config) {
        for (String[] f : FLAGS) config.remove(f[0]);
        config.remove(DEBUG);
        config.remove(VERBOSE);
        config.remove("VERBOSE_LOGS"); // the engine reads either spelling
    }

    /** Days since a yyyy-MM-dd date, never negative; -1 when it is not such a date. */
    static long ageDays(String date) {
        if (date == null || !DATE.matcher(date.trim()).matches()) return -1;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            return Math.max(0, (System.currentTimeMillis() - f.parse(date.trim()).getTime()) / 86_400_000L);
        } catch (ParseException e) {
            return -1;
        }
    }

    // -------------------------------------------------------------------------
    // TrickyStore: target apps and patch level
    // -------------------------------------------------------------------------

    /** How one app's attestation is handled; the mark follows its package name in the stored list. */
    enum Mode {
        AUTO("Auto", ""), LEAF_HACK("Leaf", "?"), GENERATE("Cert", "!"), SKIP("Skip", "-");

        final String label;
        final String mark;

        Mode(String label, String mark) {
            this.label = label;
            this.mark = mark;
        }
    }

    /** TrickyStoreService.DEFAULT_TARGET_LIST */
    static final String DEFAULT_TARGETS = String.join("\n", "android", "com.android.vending", "com.google.android.gsf",
            "com.google.android.gms", "com.google.android.contactkeys", "com.google.android.ims",
            "com.google.android.safetycore", "com.google.android.apps.walletnfcrel",
            "com.google.android.apps.nbu.paisa.user", "com.revolut.revolut!", "io.github.qwq233.keyattestation?",
            "io.github.vvb2060.keyattestation?", "io.github.vvb2060.mahoshojo?", "icu.nullptr.nativetest?",
            "com.reveny.nativecheck?", "com.zhenxi.hunter?", "com.android.nativetest?", "io.liankong.riskdetector?",
            "luna.safe.luna?", "com.eltavine.duckdetector?", "com.rem01gaming.disclosure?", "wu.keyChain.test?",
            "com.kikyps.crackme?", "com.chunqiunativecheck?");
    /** TrickyStoreService.XPOSED_PACKAGES: never offered as targets */
    static final Set<String> XPOSED = Set.of("com.topjohnwu.lsplant.manager", "me.weishu.exposed",
            "org.lsposed.manager", "io.github.lsposed.manager", "de.robv.android.xposed.installer",
            "org.meowcat.edxposed.manager", "com.solohsu.android.edxp.manager", "io.va.exposed");
    /** System packages that never attest, left out of the app list. */
    static final String[] SYSTEM_NOISE = { ".auto_generated", ".appsearch", ".backup", ".carrier", ".cellbroadcast",
            ".cts", ".federated", ".ims", ".overlay", ".qti", ".qualcomm", ".resources", ".systemui.clocks",
            ".systemui.plugin", ".theme", ".iconpack" };

    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*");
    private static final Pattern TARGET_LINE = Pattern.compile(PACKAGE + "\\s*[?!-]?");
    private static final Pattern PATCH_DATE = Pattern.compile("(\\d{4})-?(\\d{2})(?:-?(\\d{2}))?");
    private static final Pattern PATCH_TEMPLATE = Pattern.compile("YYYY-MM-(\\d{2})");
    private static final List<String> PATCH_KEYS = List.of("system", "vendor", "boot", "all");

    /** The target list: one package per line with its mode mark, or a JSON array of {package, mode}. */
    static Map<String, Mode> parseTargets(String raw) {
        Map<String, Mode> m = new LinkedHashMap<>();
        String s = raw == null ? "" : raw.trim();
        if (s.startsWith("[")) {
            try {
                JSONArray list = new JSONArray(s);
                for (int i = 0; i < list.length(); i++) {
                    JSONObject o = list.optJSONObject(i);
                    if (o == null || o.optString("package").isEmpty()) continue;
                    m.put(o.optString("package"), modeNamed(o.optString("mode")));
                }
            } catch (JSONException e) {
                return m;
            }
            return m;
        }
        for (String l : s.split("\\R")) {
            String line = l.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            Mode mode = Mode.AUTO;
            for (Mode x : Mode.values()) if (!x.mark.isEmpty() && line.endsWith(x.mark)) mode = x;
            String pkg = line.substring(0, line.length() - mode.mark.length()).trim();
            if (!pkg.isEmpty()) m.put(pkg, mode);
        }
        return m;
    }

    private static Mode modeNamed(String name) {
        try {
            return Mode.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Mode.AUTO;
        }
    }

    static String writeTargets(Map<String, Mode> targets) {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Mode> e : targets.entrySet()) lines.add(e.getKey() + e.getValue().mark);
        return String.join("\n", lines);
    }

    /** The first thing wrong with an imported target list, or null when it is fine. */
    static String targetsProblem(String s) {
        if (s.isEmpty()) return "-";
        if (s.startsWith("[")) {
            try {
                JSONArray list = new JSONArray(s);
                for (int i = 0; i < list.length(); i++) {
                    JSONObject o = list.getJSONObject(i);
                    if (!PACKAGE.matcher(o.getString("package")).matches()) return o.getString("package");
                    String mode = o.optString("mode");
                    if (!mode.isEmpty() && !modeNamed(mode).name().equalsIgnoreCase(mode)) return "mode: " + mode;
                }
                return null;
            } catch (JSONException e) {
                return e.getMessage();
            }
        }
        for (String l : s.split("\\R")) {
            String line = l.trim();
            if (!line.isEmpty() && !line.startsWith("#") && !TARGET_LINE.matcher(line).matches()) return line;
        }
        return null;
    }

    /** "no" and "prop" both mean: report the device's own patch level. */
    static boolean isDevicePatch(String s) {
        return s.trim().equalsIgnoreCase("no") || s.trim().equalsIgnoreCase("prop");
    }

    private static boolean isPatchValue(String raw) {
        String s = raw.trim();
        if (isDevicePatch(s)) return true;
        Matcher t = PATCH_TEMPLATE.matcher(s);
        if (t.matches()) return inRange(t.group(1), 31);
        Matcher d = PATCH_DATE.matcher(s);
        return d.matches() && inRange(d.group(2), 12) && (d.group(3) == null || inRange(d.group(3), 31));
    }

    private static boolean inRange(String number, int max) {
        int n = Integer.parseInt(number);
        return n >= 1 && n <= max;
    }

    /** One value for everything, or system / vendor / boot / all lines with optional [package] sections, or JSON. */
    static boolean validPatch(String raw) {
        String s = raw.trim();
        if (s.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(s);
                List<String> values = patchValues(o);
                JSONObject packages = o.optJSONObject("packages");
                if (packages != null) {
                    for (Iterator<String> it = packages.keys(); it.hasNext(); ) {
                        JSONObject p = packages.optJSONObject(it.next());
                        if (p != null) values.addAll(patchValues(p));
                    }
                }
                for (String v : values) if (!isPatchValue(v)) return false;
                return !values.isEmpty();
            } catch (JSONException e) {
                return false;
            }
        }
        for (String l : s.split("\\R")) {
            String line = l.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]")) {
                if (line.length() == 2) return false;
                continue;
            }
            int eq = line.indexOf('=');
            if (eq >= 0 && !PATCH_KEYS.contains(line.substring(0, eq).trim().toLowerCase(Locale.ROOT))) return false;
            if (!isPatchValue(line.substring(eq + 1))) return false;
        }
        return true;
    }

    private static List<String> patchValues(JSONObject o) {
        List<String> values = new ArrayList<>();
        for (String k : PATCH_KEYS) if (!o.optString(k).isEmpty()) values.add(o.optString(k));
        return values;
    }

    // -------------------------------------------------------------------------
    // Game spoofing: {"enabled": true, "games": {"<package>": {"MODEL": "..."}}}
    // -------------------------------------------------------------------------

    /** A Build field a game can be shown, with an example and, where the format matters, a pattern. */
    static final class Field {
        final String name;
        final String owner;
        final String example;
        private final Pattern pattern;

        Field(String name, String owner, String example, String pattern) {
            this.name = name;
            this.owner = owner;
            this.example = example;
            this.pattern = pattern == null ? null : Pattern.compile(pattern);
        }

        boolean accepts(String value) {
            return value.chars().noneMatch(Character::isISOControl)
                    && (pattern == null || pattern.matcher(value).matches());
        }
    }

    static final List<Field> GAME_FIELDS = List.of(
            new Field("MODEL", "Build", "SM-S928B", null),
            new Field("MANUFACTURER", "Build", "samsung", null),
            new Field("BRAND", "Build", "samsung", null),
            new Field("DEVICE", "Build", "e3q", null),
            new Field("PRODUCT", "Build", "e3qxxx", null),
            new Field("BOARD", "Build", "pineapple", null),
            new Field("HARDWARE", "Build", "qcom", null),
            new Field("SOC_MANUFACTURER", "Build", "QTI", null),
            new Field("SOC_MODEL", "Build", "SM8650", null),
            new Field("FINGERPRINT", "Build", "brand/product/device:release/id/incremental:type/tags",
                    FINGERPRINT.pattern()),
            new Field("ID", "Build", "UP1A.231005.007", "\\S+"),
            new Field("DISPLAY", "Build", "UP1A.231005.007", null),
            new Field("TYPE", "Build", "user", "user|userdebug|eng"),
            new Field("TAGS", "Build", "release-keys", "\\S+"),
            new Field("RELEASE", "Build.VERSION", "14", "\\d+(\\.\\d+){0,2}"),
            new Field("INCREMENTAL", "Build.VERSION", "S928BXXU1AWLA", "\\S+"),
            new Field("SECURITY_PATCH", "Build.VERSION", "2024-01-01", DATE.pattern()));

    static Field gameField(String name) {
        for (Field f : GAME_FIELDS) if (f.name.equals(name)) return f;
        return null;
    }

    /** Ready-made devices: name, brand (also the manufacturer), model. */
    static final String[][] PROFILES = {
            { "ROG Phone 8 Pro", "asus", "ASUS_AI2401_A" },
            { "Galaxy S24 Ultra", "samsung", "SM-S928B" },
            { "Xiaomi 13 Pro", "Xiaomi", "2210132C" },
            { "OnePlus 9 Pro", "OnePlus", "LE2101" },
            { "Black Shark 4", "blackshark", "2SM-X706B" },
            { "Lenovo Y700", "Lenovo", "Lenovo TB-9707F" },
    };

    static Map<String, String> profile(int i) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("BRAND", PROFILES[i][1]);
        m.put("MANUFACTURER", PROFILES[i][1]);
        m.put("MODEL", PROFILES[i][2]);
        return m;
    }

    /** The profile these fields come from (older configs lack BRAND), or -1 for a custom set. */
    static int profileOf(Map<String, String> props) {
        for (int i = 0; i < PROFILES.length; i++) {
            Map<String, String> p = profile(i);
            if (p.equals(props)) return i;
            p.remove("BRAND");
            if (p.equals(props)) return i;
        }
        return -1;
    }

    /** Why an edited set of fields cannot be saved, or null when it can. Rows with an empty side are ignored. */
    static String gamePropsProblem(List<String[]> rows) {
        Map<String, String> seen = new HashMap<>();
        for (String[] r : rows) {
            if (r[0].isEmpty() || r[1].trim().isEmpty()) continue;
            if (gameField(r[0]) == null) {
                return r[0] + " isn't a supported field. Pick one from the list or remove the row.";
            }
            if (seen.put(r[0], r[1]) != null) return "Each field can only be set once";
        }
        for (Map.Entry<String, String> e : seen.entrySet()) {
            if (!gameField(e.getKey()).accepts(e.getValue().trim())) return e.getKey() + " has an invalid value";
        }
        return null;
    }

    static final class Games {
        boolean enabled;
        final Map<String, Map<String, String>> apps = new LinkedHashMap<>();
        private JSONObject other = new JSONObject(); // keys these screens do not show, such as debug: kept as they are

        String write() throws JSONException {
            JSONObject games = new JSONObject();
            for (Map.Entry<String, Map<String, String>> e : apps.entrySet()) {
                games.put(e.getKey(), new JSONObject(e.getValue()));
            }
            return other.put("enabled", enabled).put("games", games).toString(2);
        }
    }

    static Games parseGames(String raw) {
        Games g = new Games();
        if (raw == null || raw.trim().isEmpty()) return g;
        try {
            JSONObject o = new JSONObject(raw);
            JSONObject games = o.optJSONObject("games");
            for (Iterator<String> it = games == null ? Collections.emptyIterator() : games.keys(); it.hasNext(); ) {
                String pkg = it.next();
                if (games.optJSONObject(pkg) != null) g.apps.put(pkg, strings(games.optJSONObject(pkg)));
            }
            g.enabled = o.optBoolean("enabled");
            g.other = o;
        } catch (JSONException e) {
            return new Games();
        }
        return g;
    }
}
