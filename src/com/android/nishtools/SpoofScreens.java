package com.android.nishtools;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

/**
 * The Spoof tab: the Spoofing settings of Project Infinity X (a hub, Play Integrity Fix, TrickyStore with its target
 * apps, Game spoofing) with the same screens, wording and rules, drawn with this app's own views and colours.
 * The values it writes only take effect on a framework patched to read them.
 */
final class SpoofScreens {
    private static final int HUB = 0;
    private static final int PIF = 1;
    private static final int TRICKY = 2;
    private static final int TARGETS = 3;
    private static final int GAMES = 4;

    private static final int PICK_CONFIG = 101;
    private static final int PICK_KEYBOX = 102;
    private static final int PICK_TARGETS = 103;
    private static final int MAX_FILE = 1 << 20; // the picker offers every file type: a config or keybox is a few KB

    private static final int GOOD = 0;
    private static final int WARN = 1;
    private static final int BAD = 2;
    private static final int PLAIN = 3;

    /** Everything that holds on to attestation results; restarted when the keybox changes. */
    private static final List<String> GMS_FAMILY = List.of("com.android.vending", "com.google.android.gms.unstable",
            "com.google.android.gms", "com.google.android.gms.persistent", "com.google.android.gsf",
            "com.google.android.rkpdapp", "com.google.android.contactkeys", "com.google.android.safetycore");

    private final MainActivity a;
    private FrameLayout host;  // the tab's page: holds whichever screen is open
    private LinearLayout body; // that screen's content
    private int screen = HUB;
    private Dialog dialog;     // the last sheet opened here
    private boolean visible;
    private boolean backOn;
    private final OnBackInvokedCallback back = this::goBack;
    private boolean saidRestart;

    SpoofScreens(MainActivity a) {
        this.a = a;
    }

    // -------------------------------------------------------------------------
    // Moving between screens
    // -------------------------------------------------------------------------

    /** Builds the tab's page into a fresh root. Called again when the theme flips: the open screen stays open. */
    FrameLayout attach(FrameLayout root) {
        host = new FrameLayout(a);
        root.addView(host);
        show();
        return host;
    }

    private void show() {
        host.removeAllViews();
        a.pageList = null;
        if (screen == TARGETS) {
            buildTargets();
        } else {
            body = a.scroller(host);
            render();
        }
        a.padPages();
    }

    /** Redraws the open screen from the stored values, in place: the scroll position stays. */
    void render() {
        if (screen == TARGETS) return; // its list keeps its own state
        body.removeAllViews();
        if (screen == HUB) hub();
        else if (screen == PIF) pif();
        else if (screen == TRICKY) tricky();
        else games();
    }

    private void open(int which) {
        screen = which;
        show();
        a.enter(host.getChildAt(0));
        syncBack();
        if (which == TRICKY && xml != null
                && (report == null || System.currentTimeMillis() - report.at > KeyboxInspector.DAY)) check(false);
    }

    private void goBack() {
        open(screen == TARGETS ? TRICKY : HUB);
    }

    /** The Spoof tab was tapped while it is already open. */
    void home() {
        if (screen != HUB) open(HUB);
    }

    void setVisible(boolean on) {
        visible = on;
        syncBack();
    }

    /** Back returns to the screen above; from the hub, and from the other tabs, it leaves the app as usual. */
    private void syncBack() {
        boolean want = visible && screen != HUB;
        if (want == backOn) return;
        backOn = want;
        OnBackInvokedDispatcher d = a.getOnBackInvokedDispatcher();
        if (want) d.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, back);
        else d.unregisterOnBackInvokedCallback(back);
    }

    private void hub() {
        a.pageHeader(body, "Spoofing", null);
        LinearLayout list = vertical();
        row(list, R.drawable.ic_fingerprint, null, "Play Integrity Fix",
                "Manage PIF configuration and device fingerprints for basic integrity", null, v -> open(PIF));
        row(list, R.drawable.ic_key, null, "TrickyStore",
                "Manage keybox and target apps for attestation for strong integrity", null, v -> open(TRICKY));
        row(list, R.drawable.ic_tab_games, null, "Game spoofing", "Spoof device properties for specific games", null,
                v -> open(GAMES));
        shape(list);
        body.addView(list, wide());
    }

    // -------------------------------------------------------------------------
    // Settings, files and other apps
    // -------------------------------------------------------------------------

    private String get(String key) {
        return Settings.Secure.getString(a.getContentResolver(), key);
    }

    /** Writes a setting. Null when it worked, else why it did not. */
    private String save(String key, String value) {
        try {
            return Settings.Secure.putString(a.getContentResolver(), key, value) ? null : "Android refused the change";
        } catch (SecurityException e) {
            return "NishTools isn't allowed to change this. Grant it WRITE_SECURE_SETTINGS";
        } catch (RuntimeException e) {
            return "Failed: " + e.getMessage(); // for example, longer than a setting can be
        }
    }

    /** Shows why something failed; true when nothing did. */
    private boolean ok(String problem) {
        if (problem != null) a.toast(problem);
        return problem == null;
    }

    private void ui(Runnable r) {
        a.runOnUiThread(() -> {
            if (!a.isFinishing() && !a.isDestroyed()) r.run();
        });
    }

    private void pickFile(int code) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            a.startActivityForResult(i, code);
        } catch (ActivityNotFoundException e) {
            a.toast("No file picker on this device");
        }
    }

    /** A file chosen in the system picker. Read off the UI thread: it may live in a cloud drive. */
    void picked(int code, Uri uri) {
        new Thread(() -> {
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                byte[] data = in.readNBytes(MAX_FILE + 1);
                if (data.length > MAX_FILE) throw new IOException("the file is too big");
                String text = new String(data, StandardCharsets.UTF_8);
                ui(() -> {
                    if (code == PICK_CONFIG) importConfig(text);
                    else if (code == PICK_KEYBOX) importKeybox(text);
                    else if (code == PICK_TARGETS) importTargets(text);
                });
            } catch (IOException | RuntimeException e) {
                ui(() -> a.toast("Failed: " + (e.getMessage() == null ? "couldn't read the file" : e.getMessage())));
            }
        }).start();
    }

    /**
     * Closes apps so they start again with the new values. Needs FORCE_STOP_PACKAGES, which Android only gives to
     * the copy installed in /system; without it the change is saved but waits for the app's next start.
     */
    private void stop(Collection<String> packages) {
        ActivityManager am = a.getSystemService(ActivityManager.class);
        try {
            for (String p : packages) {
                ActivityManager.class.getMethod("forceStopPackage", String.class).invoke(am, p);
            }
        } catch (ReflectiveOperationException e) {
            if (!saidRestart) a.toast("Saved. Restart the app, or the phone, to apply it");
            saidRestart = true; // once is enough: toggling a list of apps would queue one each
        }
    }

    private boolean installed(String pkg) {
        try {
            a.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // Play Integrity Fix
    // -------------------------------------------------------------------------

    private String fetching;           // what is being fetched right now, or null
    private boolean configOpen = true; // "Active configuration" folds away

    private interface Edit {
        void on(JSONObject config) throws JSONException;
    }

    /** Changes the stored config. Null when it worked, else why it did not. */
    private String editConfig(Edit edit) {
        String raw = get(Spoof.PIF);
        if (raw == null || raw.trim().isEmpty()) return "No configuration loaded";
        try {
            JSONObject config = Spoof.parseConfig(raw);
            edit.on(config);
            return save(Spoof.PIF, config.toString(2));
        } catch (JSONException e) {
            return "Failed: " + e.getMessage();
        }
    }

    private void pif() {
        Map<String, String> c = Spoof.readConfig(get(Spoof.PIF));
        boolean has = !c.isEmpty();
        boolean idle = fetching == null;
        String model = c.getOrDefault("MODEL", "");
        String fingerprint = c.getOrDefault("FINGERPRINT", "");
        boolean canary = "CANARY".equalsIgnoreCase(
                c.getOrDefault("RELEASE", Spoof.fingerprintFields(fingerprint).get("RELEASE")));

        topBar("Spoofing");
        hero(R.drawable.ic_fingerprint, "Play Integrity Fix", !has ? "No configuration loaded"
                : model.isEmpty() ? "Configuration loaded" : "Spoofing " + model + (canary ? " · Canary" : ""));
        primary(pill("Fetch Pixel fingerprint", R.drawable.ic_cloud_download, true, idle, v -> pickChannel()));
        if (!idle) {
            TextView status = a.text(fetching, 13.0f, a.cOnSurface, false);
            status.setPadding(a.dp(16), a.dp(6), a.dp(16), a.dp(6));
            body.addView(status);
        }
        actions(pill("Import", R.drawable.ic_file_open, false, idle, v -> pickFile(PICK_CONFIG)),
                pill("Delete", R.drawable.ic_delete, false, idle && has, v -> confirm("Delete pif.json?",
                        "This configuration file will be permanently removed.", "Delete", true, () -> {
                            if (ok(save(Spoof.PIF, null))) a.toast("Deleted pif.json");
                            render();
                        })),
                pill("Reset", R.drawable.ic_history, false, idle && has, v -> confirm("Reset spoofing options?",
                        "All spoofing and logging options go back to their defaults. The fingerprint is kept.",
                        "Reset", false, () -> {
                            ok(editConfig(config -> {
                                Spoof.clearFlags(config);
                                Spoof.putDefaultFlags(config);
                            }));
                            render();
                        })));

        LinearLayout active = group("Active configuration", has);
        if (!has) {
            row(active, 0, null, "No configuration loaded", "Fetch a Pixel fingerprint or import a configuration file",
                    null, null);
        } else {
            String patch = c.getOrDefault("SECURITY_PATCH", "");
            long age = Spoof.ageDays(patch);
            if (!patch.isEmpty()) {
                row(active, R.drawable.ic_policy, null, canary ? "Canary build" : "Beta build",
                        "Security patch " + patch,
                        age < 0 ? null : chip(age + "d old", age <= 45 ? GOOD : age <= 90 ? WARN : BAD), null);
            }
            for (String key : Spoof.displayKeys(c)) {
                boolean derived = !fingerprint.isEmpty() && Spoof.FROM_FINGERPRINT.contains(key);
                row(active, 0, key, c.get(key), derived ? "Derived from FINGERPRINT" : null, null,
                        derived ? null : v -> editValue(key, c.get(key)));
            }
        }
        shape(active);

        LinearLayout apps = group("Settings", false);
        secureSwitch(apps, R.drawable.ic_photo, "Spoof Google Photos", "Unlimited original quality backup",
                Spoof.PHOTOS, true);
        secureSwitch(apps, R.drawable.ic_movie, "Spoof Netflix",
                "Spoof your device as Pixel model for Netflix to bypass DRM limitations", Spoof.NETFLIX, false);
        secureSwitch(apps, R.drawable.ic_chat, "Spoof Snapchat",
                "Spoof Snapchat as a Pixel XL to fix possible chat issues", Spoof.SNAPCHAT, false);
        shape(apps);

        LinearLayout options = group("Spoofing options", false);
        View[] sdkRow = new View[1]; // reports an SDK level only while the Play Store build is not spoofed
        for (String[] f : Spoof.FLAGS) {
            boolean on = Spoof.isOn(c.get(f[0]), f[3].equals("true"));
            LinearLayout r = switchRow(options, 0, f[1], f[2], on, want -> {
                if (!ok(editConfig(config -> config.put(f[0], String.valueOf(want))))) return false;
                if (f[0].equals("spoofVendingBuild")) enable(sdkRow[0], !want);
                return true;
            });
            enable(r, has);
            if (f[0].equals("spoofVendingSdk")) {
                sdkRow[0] = r;
                enable(r, has && !Spoof.isOn(c.get("spoofVendingBuild"), true));
            }
        }
        shape(options);

        LinearLayout logging = group("Logging", false);
        enable(switchRow(logging, R.drawable.ic_bug, "Debug logging", "Log every spoofed field to logcat",
                Spoof.isOn(c.get(Spoof.DEBUG), false),
                want -> ok(editConfig(config -> config.put(Spoof.DEBUG, String.valueOf(want))))), has);
        String level = c.getOrDefault(Spoof.VERBOSE, c.getOrDefault("VERBOSE_LOGS", "0"));
        int at = Spoof.VERBOSE_VALUES.indexOf(level);
        enable(row(logging, R.drawable.ic_subject, null, "Verbose logs", null,
                chip(at < 0 ? level : Spoof.VERBOSE_NAMES.get(at), PLAIN),
                v -> choose("Verbose logs", Spoof.VERBOSE_NAMES, null, at, i -> {
                    ok(editConfig(config -> {
                        config.remove("VERBOSE_LOGS"); // the engine reads both spellings and the later one wins
                        config.put(Spoof.VERBOSE, Spoof.VERBOSE_VALUES.get(i));
                    }));
                    render();
                })), has);
        shape(logging);

        footer("1. Tap \"Fetch Pixel fingerprint\", choose a channel and select a device.\n"
                + "2. If no devices are found, import a working PIF config from a trusted source. Config files are not "
                + "provided; you must find one yourself.\n"
                + "3. Recheck your Play Integrity status.\n\n"
                + "DroidGuard and the Play Store are restarted automatically when the configuration changes. Loading an "
                + "expired PIF config will cause strong integrity via TrickyStore to fail, even with a valid keybox.\n\n"
                + "Leave \"Spoof keystore provider\" off while a keybox is in use, since it bypasses keybox "
                + "attestation.");
    }

    private void editValue(String key, String value) {
        boolean print = key.equals("FINGERPRINT");
        edit(key, !print ? null : "Format: brand/product/device:release/id/incremental:type/tags. Brand, product, "
                + "device, release, ID, incremental, type and tags are taken from it.", value, "", print ? 3 : 1, v -> {
            String problem = Spoof.valueProblem(key, v);
            return problem != null ? problem : editConfig(config -> Spoof.setValue(config, key, v));
        }, null);
    }

    private void pickChannel() {
        choose("Select channel", List.of("Latest release", "Canary release"),
                List.of("Fingerprint from the current beta OTA", "Newest Canary build from the Android Flash Tool"), -1,
                i -> fetch("Fetching from Google…", () -> PifFetcher.devices(i == 1), this::pickDevice));
    }

    private void pickDevice(PifFetcher.Devices found) {
        if (found.list.isEmpty()) {
            a.toast("Failed: No devices found");
            return;
        }
        String current = Spoof.readConfig(get(Spoof.PIF)).get("DEVICE");
        List<String> names = new ArrayList<>();
        int at = -1;
        for (PifFetcher.Device d : found.list) {
            if (d.codename.equals(current)) at = names.size();
            names.add(d.model);
        }
        choose("Select device", names, null, at, i -> {
            PifFetcher.Device d = found.list.get(i);
            fetch("Generating configuration…", () -> PifFetcher.config(d, found), config -> useConfig(d, config));
        });
    }

    /** Stores a freshly made config, keeping the options that are already set. */
    private void useConfig(PifFetcher.Device d, JSONObject config) {
        Map<String, String> old = Spoof.readConfig(get(Spoof.PIF));
        try {
            for (String[] f : Spoof.FLAGS) if (old.containsKey(f[0])) config.put(f[0], old.get(f[0]));
            for (String k : List.of(Spoof.DEBUG, Spoof.VERBOSE)) if (old.containsKey(k)) config.put(k, old.get(k));
            Spoof.putDefaultFlags(config);
            if (!ok(save(Spoof.PIF, config.toString(2)))) return;
        } catch (JSONException e) {
            throw new IllegalStateException(e); // plain strings under constant names
        }
        a.toast("Fetched fingerprint for " + d.model);
        render();
        offerWipe();
    }

    /** Runs a network job with its status under the button; the result is dropped if the screen was left meanwhile. */
    private <T> void fetch(String status, Callable<T> job, Consumer<T> done) {
        if (fetching != null) return;
        fetching = status;
        render();
        new Thread(() -> {
            T result = null;
            String error = null;
            try {
                result = job.call();
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            T got = result;
            String why = error;
            ui(() -> {
                fetching = null;
                if (screen != PIF) return;
                render();
                if (!visible) return;
                if (why != null) a.toast("Failed: " + why);
                else done.accept(got);
            });
        }).start();
    }

    private void importConfig(String text) {
        try {
            JSONObject config = Spoof.parseConfig(text);
            if (config.length() == 0) throw new JSONException("Config file has no valid entries");
            String fingerprint = config.optString("FINGERPRINT");
            if (!fingerprint.isEmpty() && !Spoof.validFingerprint(fingerprint)) {
                throw new JSONException("Invalid fingerprint format");
            }
            if (!ok(save(Spoof.PIF, config.toString(2)))) return;
        } catch (JSONException e) {
            a.toast("Failed: " + e.getMessage());
            return;
        }
        a.toast("Imported as pif.json");
        render();
        offerWipe();
    }

    /** Only an installer or a platform-signed app may clear another app's data, so this leads to where it is done. */
    private void offerWipe() {
        confirm("Clear Play Store data?", "Integrity verdicts are cached by the Play Store. Clearing its data makes the "
                + "new configuration take effect right away, but signs the Play Store out and clears its download "
                + "queue.\n\nAndroid doesn't let NishTools do it for you: in the Play Store's app info, open Storage and "
                + "clear its data.", "Open app info", false, () -> a.startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:com.android.vending"))));
    }

    // -------------------------------------------------------------------------
    // TrickyStore
    // -------------------------------------------------------------------------

    private String xml; // the installed keybox, or null
    private KeyboxInspector.Report report;
    private boolean checking;
    private boolean wipeAfterCheck; // set by an import: ask about the Play Store once the keybox was checked

    private void tricky() {
        xml = KeyboxInspector.decode(get(Spoof.KEYBOX));
        report = xml == null ? null : KeyboxInspector.load(a, xml);
        Map<String, Spoof.Mode> targets = Spoof.parseTargets(get(Spoof.TARGETS));
        targets.keySet().removeIf(p -> !installed(p));

        topBar("Spoofing");
        hero(R.drawable.ic_key, "TrickyStore", xml == null ? "No keybox installed"
                : "Keybox installed · " + configured(targets.size(), "app"));
        primary(pill(xml == null ? "Import keybox" : "Replace keybox", R.drawable.ic_file_open, true, true,
                v -> pickFile(PICK_KEYBOX)));
        actions(pill("Check status", R.drawable.ic_restore, false, xml != null && !checking, v -> check(true)),
                pill("Delete", R.drawable.ic_delete, false, xml != null, v -> confirm("Delete keybox?",
                        "The keybox will be permanently removed.", "Delete", true, this::deleteKeybox)));

        if (xml != null) {
            LinearLayout keybox = group("Keybox", false);
            keyboxRows(keybox);
            shape(keybox);
        }

        LinearLayout target = group("Target configuration", false);
        row(target, R.drawable.ic_apps, null, "Manage target apps", targets.isEmpty() ? "No target apps configured"
                : configured(targets.size(), "app"), null, v -> {
            query = "";
            showSystem = false;
            open(TARGETS);
        });
        row(target, R.drawable.ic_upload, null, "Import target list", "Import target.txt from a file", null,
                v -> pickFile(PICK_TARGETS));
        row(target, R.drawable.ic_tab_tune, null, "Verification mode", modeSummary(targets.values()), null, null);
        String patch = get(Spoof.PATCH) == null ? "" : get(Spoof.PATCH).trim();
        row(target, R.drawable.ic_policy, null, "Security patch date", patch.isEmpty() ? "Not set (using device default)"
                        : Spoof.isDevicePatch(patch) ? "Device patch level (no override)"
                        : patch.contains("\n") || patch.startsWith("{") ? "Custom per-partition or per-app levels" : patch,
                Spoof.ageDays(patch) >= 365 ? chip("12+ months old", WARN) : null, v -> editPatch(patch));
        shape(target);

        footer("1. Obtain a valid keybox XML from a trusted source. Keyboxes are not provided; you must find one "
                + "yourself.\n"
                + "2. Tap \"Import keybox\" and load the file. Its revocation status is checked with Google right away "
                + "and again every 24 hours while you visit this screen.\n"
                + "3. Google Play Services, the Play Store and other common targets are added automatically. Open "
                + "\"Manage target apps\" to change them.\n"
                + "4. Set target mode to \"Leaf\" if your device has a working TEE, otherwise leave it as Auto.\n"
                + "5. Recheck your Play Integrity status.\n\n"
                + "If Google revokes a keybox, it may still allow passing up to device integrity even though strong "
                + "integrity will fail.");
    }

    private void keyboxRows(LinearLayout box) {
        String chip = "Not checked";
        String summary = "Not checked yet. Tap to check now";
        int tone = PLAIN;
        if (checking) {
            chip = "Checking";
            summary = "Checking with Google…";
        } else if (report != null) {
            String why = report.reason.isEmpty() ? "-" : report.reason;
            switch (report.status) {
                case VALID:
                    chip = "Valid";
                    tone = GOOD;
                    summary = "Not revoked, and every certificate chain leads to a Google attestation root";
                    break;
                case EXPIRING_SOON:
                    chip = "Expiring";
                    tone = WARN;
                    summary = "Valid, but a certificate expires on " + why;
                    break;
                case REVOKED:
                    chip = "Revoked";
                    tone = BAD;
                    summary = "Revoked by Google (reason: " + why + ")";
                    break;
                case SUSPENDED:
                    chip = "Suspended";
                    tone = BAD;
                    summary = "Suspended by Google (reason: " + why + ")";
                    break;
                case EXPIRED:
                    chip = "Expired";
                    tone = BAD;
                    summary = "A certificate expired on " + why;
                    break;
                case CHAIN_INVALID:
                    chip = "Invalid chain";
                    tone = BAD;
                    summary = "The certificate chain does not verify (" + why + ")";
                    break;
                case UNTRUSTED_ROOT:
                    chip = "Unknown root";
                    tone = WARN;
                    summary = "The chain does not lead to a Google attestation root";
                    break;
                default:
                    chip = "Unverified";
                    summary = "Google could not be reached. The status will be checked again later";
            }
            summary += "\nLast checked " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(report.at);
        }
        enable(row(box, R.drawable.ic_tab_shield, null, "Google revocation status", summary, chip(chip, tone),
                v -> check(true)), !checking);

        List<KeyboxInspector.Key> keys = Collections.emptyList();
        try {
            keys = KeyboxInspector.keys(xml);
        } catch (Exception e) {
            // said in the row below
        }
        Set<String> algorithms = new LinkedHashSet<>();
        int longest = 0;
        for (KeyboxInspector.Key k : keys) {
            algorithms.add(k.algorithm);
            longest = Math.max(longest, k.chain.size());
        }
        row(box, R.drawable.ic_key, null, "Keys", keys.isEmpty() ? "Keybox could not be read"
                : String.join(" · ", algorithms) + " · chain of " + longest + " certificates", null, null);
        long expiry = KeyboxInspector.firstExpiry(keys);
        if (expiry < 0) return;
        long left = Math.floorDiv(expiry - System.currentTimeMillis(), KeyboxInspector.DAY);
        row(box, R.drawable.ic_calendar, null, "Certificate expiry",
                "Earliest leaf certificate expires on " + KeyboxInspector.date(expiry),
                chip(left < 0 ? "Expired" : left + "d left", left < 0 ? BAD : left <= 14 ? WARN : GOOD), null);
    }

    private static String configured(int n, String what) {
        return n + " " + what + (n == 1 ? "" : "s") + " configured";
    }

    private static String modeSummary(Collection<Spoof.Mode> modes) {
        List<String> parts = new ArrayList<>();
        for (Spoof.Mode m : Spoof.Mode.values()) {
            int n = Collections.frequency(modes, m);
            if (n > 0) parts.add(n + " " + m.label.toLowerCase(Locale.ROOT));
        }
        return parts.isEmpty() ? "No target apps configured" : String.join(" · ", parts);
    }

    private void importKeybox(String text) {
        String x = KeyboxInspector.decode(text);
        String problem = x == null ? "not a keybox XML file" : KeyboxInspector.problem(x);
        if (problem != null) {
            a.toast("Keybox rejected: " + problem);
            return;
        }
        if (!ok(save(Spoof.KEYBOX, KeyboxInspector.encode(x)))) return;
        stop(GMS_FAMILY);
        a.toast("Keybox imported successfully");
        wipeAfterCheck = true;
        checking = false; // a check of the keybox this one replaces no longer counts
        screen = TRICKY;  // Android may have recreated the app behind the file picker
        show();
        syncBack();
        check(true);
    }

    private void deleteKeybox() {
        if (!ok(save(Spoof.KEYBOX, ""))) return;
        KeyboxInspector.forget(a);
        checking = false;
        stop(GMS_FAMILY);
        a.toast("Keybox deleted");
        render();
    }

    private void check(boolean byUser) {
        if (checking || xml == null) return;
        checking = true;
        render();
        String checked = xml;
        KeyboxInspector.Report before = report;
        new Thread(() -> {
            KeyboxInspector.Report now = KeyboxInspector.inspect(a, checked);
            // not reaching Google says nothing new: a keybox known to be bad stays bad
            boolean keep = now.status == KeyboxInspector.Status.UNVERIFIED && before != null && before.status.bad();
            if (!keep) KeyboxInspector.save(a, checked, now);
            ui(() -> {
                if (!checked.equals(xml)) return; // replaced or deleted meanwhile
                checking = false;
                report = keep ? before : now;
                if (screen == TRICKY) render();
                if (visible && screen == TRICKY) checked(report.status, before, byUser);
            });
        }).start();
    }

    private void checked(KeyboxInspector.Status s, KeyboxInspector.Report before, boolean byUser) {
        if (dialog != null && dialog.isShowing()) return;
        if (s.bad() && (byUser || before == null || before.status != s)) {
            flagged(s);
        } else if (wipeAfterCheck) {
            wipeAfterCheck = false;
            offerWipe();
        } else if (byUser && s == KeyboxInspector.Status.VALID) {
            a.toast("Not revoked, and every certificate chain leads to a Google attestation root");
        }
    }

    private void flagged(KeyboxInspector.Status s) {
        String why = report.reason;
        String title;
        String message;
        switch (s) {
            case REVOKED:
                title = "Keybox revoked";
                message = "Google has revoked this keybox. Strong integrity will fail with it; device integrity may still "
                        + "pass. Import a different keybox to restore strong integrity.";
                break;
            case SUSPENDED:
                title = "Keybox suspended";
                message = "Google has suspended this keybox. Strong integrity will fail while it is suspended. Import a "
                        + "different keybox to restore strong integrity.";
                break;
            case EXPIRED:
                title = "Keybox expired";
                message = "A certificate in this keybox expired on " + why + ". Attestation with it will fail.";
                break;
            case EXPIRING_SOON:
                title = "Keybox expiring soon";
                message = "A certificate in this keybox expires on " + why + ". It keeps working until then.";
                break;
            case CHAIN_INVALID:
                title = "Invalid certificate chain";
                message = "The keybox certificate chain does not verify (" + why + "). The file may be corrupted or "
                        + "tampered with.";
                break;
            default:
                title = "Unrecognized keybox root";
                message = "This keybox chains to a root that is not a Google hardware attestation root. Strong integrity "
                        + "will most likely fail.";
        }
        dialog(title, message(message), "Delete", () -> {
            wipeAfterCheck = false;
            deleteKeybox();
        }, "Keep", () -> {
            if (wipeAfterCheck) offerWipe();
            wipeAfterCheck = false;
        }, "Import another", false, () -> {
            wipeAfterCheck = false;
            pickFile(PICK_KEYBOX);
            return true;
        });
    }

    private void editPatch(String current) {
        edit("Security patch date", "A date (YYYY-MM-DD or YYYY-MM), a template like YYYY-MM-05 that follows the current "
                        + "month, or \"no\" to report the device's own patch. Use system / vendor / boot / all lines with "
                        + "optional [package] sections to set them separately.", current,
                "2026-07-05, YYYY-MM-05, no or system=…", 10,
                v -> v.isEmpty() || Spoof.validPatch(v) ? save(Spoof.PATCH, v)
                        : "Invalid patch level. Use a date, a YYYY-MM-DD template, or \"no\"",
                current.isEmpty() ? null : () -> {
                    ok(save(Spoof.PATCH, ""));
                    render();
                });
    }

    private void importTargets(String text) {
        String list = text.replace("\uFEFF", "").trim();
        String problem = Spoof.targetsProblem(list);
        if (problem != null) {
            a.toast("Target list rejected near: " + problem);
            return;
        }
        if (ok(save(Spoof.TARGETS, list))) a.toast("Target list imported");
        render();
    }

    // -------------------------------------------------------------------------
    // TrickyStore: Manage target apps
    // -------------------------------------------------------------------------

    private static final class App {
        final String pkg;
        final String label;
        final Drawable icon;
        final boolean system;
        boolean on;
        Spoof.Mode mode;

        App(String pkg, String label, Drawable icon, boolean system, Spoof.Mode mode) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.system = system;
            this.on = mode != null;
            this.mode = mode == null ? Spoof.Mode.AUTO : mode;
        }
    }

    private List<App> apps = new ArrayList<>();
    private final List<App> shown = new ArrayList<>(); // apps matching the search
    private Map<String, Spoof.Mode> hidden = new LinkedHashMap<>(); // targets not in the list, kept when saving
    private boolean showSystem;
    private String query = "";
    private int loads;
    private TextView targetCount;
    private final List<View> targetPills = new ArrayList<>();
    private View targetSpinner;
    private View targetEmpty;
    private BaseAdapter targetAdapter;

    private void buildTargets() {
        body = vertical();
        host.addView(body);
        topBar("TrickyStore");
        targetCount = hero(R.drawable.ic_shield, "Manage target apps", " ");

        EditText search = a.field("Search apps", query);
        Drawable glass = icon(R.drawable.ic_search, a.cOnSurfaceVar);
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(glass, null, null, null);
        search.setCompoundDrawablePadding(a.dp(12));
        search.setBackground(a.rounded(rowFill(), 28));
        search.setMinHeight(a.dp(52));
        search.addTextChangedListener(onText(t -> {
            query = t;
            filter();
        }));
        body.addView(search, gap(12));

        targetPills.clear();
        View system = pill("System apps", showSystem ? R.drawable.ic_check : R.drawable.ic_tab_device, showSystem, true,
                v -> {
                    showSystem = !showSystem;
                    show();
                });
        system.setSelected(showSystem);
        actions(system, pill("Select all", R.drawable.ic_done_all, false, true, v -> {
            for (App x : shown) x.on = true;
            saveTargets(Collections.emptySet());
        }));
        actions(pill("Add user apps", R.drawable.ic_add_circle, false, true, v -> {
            int n = 0;
            for (App x : apps) {
                if (x.system || x.on) continue;
                x.on = true;
                n++;
            }
            if (saveTargets(Collections.emptySet())) a.toast("Added " + n + (n == 1 ? " app" : " apps"));
        }), pill("Reset", R.drawable.ic_history, false, true, v -> resetTargets()));

        FrameLayout area = new FrameLayout(a);
        ListView list = new ListView(a);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(a.dp(2));
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setVerticalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(a.dp(24));
        list.setItemsCanFocus(true);
        targetAdapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return shown.size();
            }

            @Override
            public Object getItem(int i) {
                return shown.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View old, ViewGroup parent) {
                return targetRow(shown.get(i), i);
            }
        };
        list.setAdapter(targetAdapter);
        area.addView(list);
        targetSpinner = new ProgressBar(a);
        area.addView(targetSpinner, new FrameLayout.LayoutParams(a.dp(48), a.dp(48), Gravity.CENTER));
        targetEmpty = empty(R.drawable.ic_shield, "No target apps configured", "No apps match your search");
        area.addView(targetEmpty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        lp.topMargin = a.dp(12);
        body.addView(area, lp);
        a.pageList = list;
        loadTargets();
    }

    private void loadTargets() {
        int load = ++loads;
        boolean withSystem = showSystem;
        for (View p : targetPills) enable(p, false);
        targetSpinner.setVisibility(View.VISIBLE);
        targetEmpty.setVisibility(View.GONE);
        new Thread(() -> {
            String raw = get(Spoof.TARGETS);
            if (raw == null) save(Spoof.TARGETS, raw = Spoof.DEFAULT_TARGETS);
            Map<String, Spoof.Mode> targets = Spoof.parseTargets(raw);
            Set<String> usual = Spoof.parseTargets(Spoof.DEFAULT_TARGETS).keySet();
            // apps that were uninstalled leave the list; the usual targets stay for when they are installed
            if (targets.keySet().removeIf(p -> !usual.contains(p) && !installed(p))) {
                save(Spoof.TARGETS, Spoof.writeTargets(targets));
            }
            List<App> found = new ArrayList<>();
            PackageManager pm = a.getPackageManager();
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                Spoof.Mode mode = targets.get(ai.packageName);
                boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (Spoof.XPOSED.contains(ai.packageName)) continue;
                if (mode == null && ((ai.flags & ApplicationInfo.FLAG_HAS_CODE) == 0 // overlays
                        || system && (!withSystem || isNoise(ai.packageName)))) continue;
                found.add(new App(ai.packageName, ai.loadLabel(pm).toString(), ai.loadIcon(pm), system, mode));
            }
            found.sort(Comparator.comparing((App x) -> !x.on).thenComparing(x -> x.label.toLowerCase(Locale.getDefault())));
            for (App x : found) targets.remove(x.pkg);
            ui(() -> {
                if (load != loads || screen != TARGETS) return;
                apps = found;
                hidden = targets;
                for (View p : targetPills) enable(p, true);
                targetSpinner.setVisibility(View.GONE);
                filter();
            });
        }).start();
    }

    private static boolean isNoise(String pkg) {
        for (String s : Spoof.SYSTEM_NOISE) if (pkg.contains(s)) return true;
        return false;
    }

    private void filter() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (App x : apps) {
            if (x.label.toLowerCase(Locale.ROOT).contains(q) || x.pkg.toLowerCase(Locale.ROOT).contains(q)) shown.add(x);
        }
        targetAdapter.notifyDataSetChanged();
        targetEmpty.setVisibility(shown.isEmpty() && targetSpinner.getVisibility() != View.VISIBLE
                ? View.VISIBLE : View.GONE);
        int n = 0;
        for (App x : apps) if (x.on) n++;
        for (String p : hidden.keySet()) if (installed(p)) n++;
        targetCount.setText(n == 0 ? "No target apps configured" : configured(n, "app"));
    }

    // shortcut: rows are rebuilt instead of recycled, like the app picker; recycle them if long lists ever stutter
    private View targetRow(App x, int i) {
        LinearLayout cell = vertical();
        cell.setBackground(surface(i == 0 ? 24 : 4, i == shown.size() - 1 ? 24 : 4));
        Switch sw = switchView(x.on);
        LinearLayout r = appRow(x.icon, x.label, x.pkg + (x.system ? " · system" : ""), sw);
        r.setStateDescription(x.on ? "On" : "Off");
        r.setOnClickListener(v -> {
            x.on = !x.on;
            saveTargets(Set.of(x.pkg));
        });
        cell.addView(r);
        if (x.on) {
            Spoof.Mode[] modes = Spoof.Mode.values();
            String[] labels = new String[modes.length];
            for (int k = 0; k < modes.length; k++) labels[k] = modes[k].label;
            View bar = a.segmented(cell, labels, new int[] { x.mode.ordinal() }, k -> {
                x.mode = modes[k];
                saveTargets(Set.of(x.pkg));
            });
            ((LinearLayout.LayoutParams) bar.getLayoutParams()).bottomMargin = a.dp(14);
        }
        return cell;
    }

    /** Stores the switched-on apps and restarts the given ones; if that fails, the list goes back to what is stored. */
    private boolean saveTargets(Set<String> restart) {
        Map<String, Spoof.Mode> all = new LinkedHashMap<>(hidden);
        for (App x : apps) if (x.on) all.put(x.pkg, x.mode);
        boolean saved = ok(save(Spoof.TARGETS, Spoof.writeTargets(all)));
        if (saved) {
            stop(restart);
            filter();
        } else {
            loadTargets();
        }
        return saved;
    }

    private void resetTargets() {
        Map<String, Spoof.Mode> usual = Spoof.parseTargets(Spoof.DEFAULT_TARGETS);
        Set<String> changed = new HashSet<>(hidden.keySet());
        for (App x : apps) if (x.on) changed.add(x.pkg);
        for (String p : usual.keySet()) if (!changed.remove(p)) changed.add(p); // only what joins or leaves the list
        changed.removeIf(p -> !installed(p));
        if (!ok(save(Spoof.TARGETS, Spoof.DEFAULT_TARGETS))) return;
        stop(changed);
        loadTargets();
    }

    // -------------------------------------------------------------------------
    // Game spoofing
    // -------------------------------------------------------------------------

    private void games() {
        Spoof.Games g = Spoof.parseGames(get(Spoof.GAMES));
        topBar("Spoofing");
        hero(R.drawable.ic_tab_games, "Game spoofing", !g.enabled ? "Disabled"
                : g.apps.isEmpty() ? "No games configured" : configured(g.apps.size(), "game"), g.enabled, on -> {
            g.enabled = on;
            if (!saveGames(g, g.apps.keySet())) return false;
            body.postDelayed(this::render, 220); // once the switch has moved
            return true;
        });
        primary(pill("Add game", R.drawable.ic_add, true, true, v -> a.openSingleAppPicker("Select app",
                new HashSet<>(g.apps.keySet()), false, app -> pickProfile(app.packageName, app.label))));
        if (g.apps.isEmpty()) {
            body.addView(empty(R.drawable.ic_tab_games, "No games configured", "Tap \"Add game\" to get started"),
                    gap(16));
        } else {
            LinearLayout list = group("Configured games", false);
            List<String> packages = new ArrayList<>(g.apps.keySet());
            packages.sort(Comparator.comparing(p -> labelOf(p).toLowerCase(Locale.getDefault())));
            for (String pkg : packages) gameCard(list, pkg, g.apps.get(pkg), g.enabled);
            shape(list);
        }
        footer("The selected game sees the chosen device identity in its Build fields. Games are restarted when their "
                + "configuration changes. Some games use this to unlock higher frame rates or graphics settings.");
    }

    private boolean saveGames(Spoof.Games g, Collection<String> restart) {
        try {
            if (!ok(save(Spoof.GAMES, g.write()))) return false;
        } catch (JSONException e) {
            throw new IllegalStateException(e); // package names and strings only
        }
        stop(restart);
        return true;
    }

    /** Sets one game's fields, or removes the game when there are none. */
    private void setGame(String pkg, Map<String, String> props) {
        Spoof.Games g = Spoof.parseGames(get(Spoof.GAMES));
        if (props.isEmpty()) g.apps.remove(pkg);
        else g.apps.put(pkg, props);
        saveGames(g, Set.of(pkg));
        render();
    }

    private String labelOf(String pkg) {
        PackageManager pm = a.getPackageManager();
        try {
            return pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private Drawable iconOf(String pkg) {
        try {
            return a.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return a.getPackageManager().getDefaultActivityIcon();
        }
    }

    private void gameCard(LinearLayout list, String pkg, Map<String, String> props, boolean enabled) {
        String label = labelOf(pkg);
        int profile = Spoof.profileOf(props);
        LinearLayout card = vertical();
        card.addView(appRow(iconOf(pkg), label, pkg,
                chip(profile < 0 ? "Custom" : Spoof.PROFILES[profile][0], profile < 0 ? PLAIN : GOOD)));
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> e : props.entrySet()) parts.add(e.getKey() + "=" + e.getValue());
        TextView values = a.text(String.join("  ·  ", parts), 12.0f, a.cOnSurfaceVar, false);
        values.setPadding(a.dp(16), 0, a.dp(16), 0);
        card.addView(values);
        LinearLayout buttons = pillRow(
                pill("Edit", R.drawable.ic_edit, false, true, v -> editProps(pkg, label, props)),
                pill("Profile", R.drawable.ic_swap, false, true, v -> pickProfile(pkg, label)),
                pill("Remove", R.drawable.ic_delete, false, true, v -> confirm("Remove game?",
                        "Remove " + label + " from game spoofing?", "Remove", true,
                        () -> setGame(pkg, Collections.emptyMap()))));
        buttons.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(16));
        card.addView(buttons);
        card.setOnClickListener(v -> editProps(pkg, label, props));
        if (!enabled) fade(card, 0.6f); // still editable, only not in use
        list.addView(card, wide());
    }

    private void pickProfile(String pkg, String label) {
        Map<String, String> current = Spoof.parseGames(get(Spoof.GAMES)).apps.get(pkg);
        List<String> names = new ArrayList<>();
        List<String> subs = new ArrayList<>();
        for (int i = 0; i < Spoof.PROFILES.length; i++) {
            names.add(Spoof.PROFILES[i][0]);
            subs.add(String.join(" · ", new LinkedHashSet<>(Spoof.profile(i).values())));
        }
        int custom = names.size();
        names.add("Custom…");
        subs.add(null);
        int at = current == null ? -1 : Spoof.profileOf(current) < 0 ? custom : Spoof.profileOf(current);
        choose("Select device profile", names, subs, at, i -> {
            if (i < custom) setGame(pkg, Spoof.profile(i));
            else editProps(pkg, label, current == null ? Collections.emptyMap() : current);
        });
    }

    private void editProps(String pkg, String label, Map<String, String> props) {
        List<String[]> rows = new ArrayList<>();
        for (Map.Entry<String, String> e : props.entrySet()) rows.add(new String[] { e.getKey(), e.getValue() });
        if (rows.isEmpty()) rows.add(new String[] { Spoof.GAME_FIELDS.get(0).name, "" });

        LinearLayout content = vertical();
        content.setPadding(a.dp(20), 0, a.dp(12), 0);
        TextView hint = a.text("Pick field names such as MODEL, MANUFACTURER, BRAND or DEVICE. Empty rows are ignored.",
                14.0f, a.cOnSurfaceVar, false);
        hint.setPadding(0, 0, a.dp(8), a.dp(8));
        content.addView(hint);
        LinearLayout fields = vertical();
        content.addView(fields, wide());
        TextView error = a.text("", 13.0f, a.cError, false);
        Button add = a.button("Add field", MainActivity.BTN_TEXT, a.cOnSurface, null);
        content.addView(add);
        content.addView(error);

        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            fields.removeAllViews();
            error.setText("");
            for (String[] r : rows) fields.addView(propRow(r, rows, draw[0], error), wide());
            enable(add, !unusedFields(rows, null).isEmpty());
        };
        add.setOnClickListener(v -> {
            rows.add(new String[] { unusedFields(rows, null).get(0).name, "" });
            draw[0].run();
        });
        draw[0].run();

        ScrollView sv = new ScrollView(a);
        sv.addView(content);
        dialog("Edit " + label, sv, null, null, "Cancel", null, "Save", false, () -> {
            String problem = Spoof.gamePropsProblem(rows);
            if (problem != null) {
                error.setText(problem);
                sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
                return false;
            }
            Map<String, String> kept = new LinkedHashMap<>();
            for (String[] r : rows) if (!r[0].isEmpty() && !r[1].trim().isEmpty()) kept.put(r[0], r[1].trim());
            setGame(pkg, kept);
            return true;
        });
    }

    /** The fields no other row uses. */
    private static List<Spoof.Field> unusedFields(List<String[]> rows, String[] except) {
        List<Spoof.Field> free = new ArrayList<>(Spoof.GAME_FIELDS);
        for (String[] r : rows) if (r != except) free.removeIf(f -> f.name.equals(r[0]));
        return free;
    }

    private View propRow(String[] r, List<String[]> rows, Runnable redraw, TextView error) {
        LinearLayout line = new LinearLayout(a);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, a.dp(4), 0, a.dp(8));
        LinearLayout col = vertical();
        Spoof.Field field = Spoof.gameField(r[0]);
        TextView name = a.text(r[0], 14.0f, a.cOnSurface, true);
        name.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, icon(R.drawable.ic_expand, a.cOnSurfaceVar), null);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMinHeight(a.dp(48));
        name.setPadding(a.dp(16), 0, a.dp(12), 0);
        name.setBackground(ripple(a.veil(0.07f), 16, 16));
        name.setContentDescription("Field: " + r[0]);
        name.setOnClickListener(v -> {
            List<Spoof.Field> free = unusedFields(rows, r);
            String[] labels = new String[free.size()];
            for (int i = 0; i < labels.length; i++) labels[i] = free.get(i).name + "  (" + free.get(i).owner + ")";
            a.showGlass(new AlertDialog.Builder(a).setTitle("Field").setItems(labels, (d, i) -> {
                r[0] = free.get(i).name;
                redraw.run();
            }));
        });
        col.addView(name, wide());
        EditText value = a.field(field == null ? "Value" : field.example, r[1]);
        value.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        value.setMinHeight(a.dp(48));
        value.setContentDescription("Value for " + r[0]);
        value.addTextChangedListener(onText(t -> {
            r[1] = t;
            error.setText("");
        }));
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = a.dp(4);
        col.addView(value, lp);
        line.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        ImageView remove = new ImageView(a);
        remove.setImageDrawable(icon(R.drawable.ic_close, a.cOnSurfaceVar));
        remove.setScaleType(ImageView.ScaleType.CENTER);
        remove.setContentDescription("Remove " + r[0]);
        remove.setBackground(ripple(Color.TRANSPARENT, 24, 24));
        remove.setOnClickListener(v -> {
            rows.remove(r);
            redraw.run();
        });
        line.addView(remove, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        return line;
    }

    // -------------------------------------------------------------------------
    // Building blocks. Sizes are Infinity X's: 2dp between rows, 24dp outer and 4dp inner corners.
    // -------------------------------------------------------------------------

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private static LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams gap(int topDp) {
        LinearLayout.LayoutParams lp = wide();
        lp.topMargin = a.dp(topDp);
        return lp;
    }

    private Drawable icon(int res, int color) {
        Drawable d = a.getDrawable(res).mutate();
        d.setTint(color);
        return d;
    }

    private ImageView iconView(int res, int color, LinearLayout parent, int sizeDp, int endDp) {
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(icon(res, color));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(a.dp(sizeDp), a.dp(sizeDp));
        lp.setMarginEnd(a.dp(endDp));
        parent.addView(iv, lp);
        return iv;
    }

    /** Denser than the app's glass cards: these rows are mostly small text, which needs 4.5:1 over any wallpaper. */
    private int rowFill() {
        return MainActivity.withAlpha(a.cSurface, a.night ? 0.76f : 0.7f);
    }

    private Drawable surface(int topDp, int bottomDp) {
        return ripple(rowFill(), topDp, bottomDp);
    }

    private Drawable ripple(int fill, int topDp, int bottomDp) {
        float t = a.dp(topDp);
        float b = a.dp(bottomDp);
        float[] corners = { t, t, t, t, b, b, b, b };
        GradientDrawable pane = new GradientDrawable();
        pane.setColor(fill);
        pane.setCornerRadii(corners);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadii(corners);
        return new RippleDrawable(ColorStateList.valueOf(MainActivity.withAlpha(a.cOnSurface, 0.1f)), pane, mask);
    }

    /** Turns a finished group's rows into one block: big corners outside, small ones and a hairline gap between. */
    private void shape(LinearLayout box) {
        int n = box.getChildCount();
        for (int i = 0; i < n; i++) {
            View v = box.getChildAt(i);
            v.setBackground(surface(i == 0 ? 24 : 4, i == n - 1 ? 24 : 4));
            ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin = i == 0 ? 0 : a.dp(2);
        }
    }

    private static void enable(View v, boolean on) {
        v.setEnabled(on);
        fade(v, on ? 1.0f : 0.38f);
    }

    /** Fades what a pane holds, not the pane: the wallpaper would show through the text. */
    private static void fade(View v, float alpha) {
        if (!(v instanceof ViewGroup)) {
            v.setAlpha(alpha);
            return;
        }
        for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) ((ViewGroup) v).getChildAt(i).setAlpha(alpha);
    }

    private void topBar(String parent) {
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(a.dp(48));
        bar.setPadding(a.dp(8), 0, a.dp(16), 0);
        bar.setBackground(ripple(Color.TRANSPARENT, 24, 24));
        iconView(R.drawable.ic_back, a.cOnSurface, bar, 24, 12);
        bar.addView(a.text(parent, 16.0f, a.cOnSurface, true));
        bar.setContentDescription("Back to " + parent);
        bar.setOnClickListener(v -> goBack());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = a.dp(16);
        lp.bottomMargin = a.dp(8);
        body.addView(bar, lp);
    }

    private TextView hero(int iconRes, String title, String subtitle) {
        return hero(iconRes, title, subtitle, null, null);
    }

    /** The card at the top of a screen: round icon, name, state, and a master switch when there is one. */
    private TextView hero(int iconRes, String title, String subtitle, Boolean on, Predicate<Boolean> change) {
        LinearLayout card = new LinearLayout(a);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(a.dp(16), a.dp(20), a.dp(16), a.dp(20));
        card.setBackground(surface(24, 24));
        boolean lit = on == null || on;
        ImageView iv = iconView(iconRes, lit ? a.cOnPrimary : a.cOnSurfaceVar, card, 48, 16);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(a.rounded(lit ? a.cPrimary : a.veil(0.1f), 24));
        LinearLayout col = vertical();
        TextView name = a.text(title, 22.0f, a.cOnSurface, false);
        MainActivity.bold(name);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView state = a.text(subtitle, 14.0f, a.cOnSurfaceVar, false);
        col.addView(state);
        card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        if (on != null) addSwitch(card, on, change);
        body.addView(card, wide());
        return state;
    }

    /** A titled block of rows. Fill it, then call shape(). A folding one remembers whether it is open. */
    private LinearLayout group(String title, boolean folds) {
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(a.dp(4), a.dp(8), a.dp(4), a.dp(8));
        TextView label = a.text(title, 14.0f, a.cPrimary, true);
        head.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        body.addView(head, gap(16));
        LinearLayout box = vertical();
        body.addView(box, wide());
        if (!folds) return box;
        ImageView arrow = iconView(R.drawable.ic_expand, a.cOnSurfaceVar, head, 24, 0);
        arrow.setRotation(configOpen ? 180.0f : 0.0f);
        box.setVisibility(configOpen ? View.VISIBLE : View.GONE);
        head.setMinimumHeight(a.dp(48));
        head.setBackground(ripple(Color.TRANSPARENT, 12, 12));
        head.setStateDescription(configOpen ? "Expanded" : "Collapsed");
        head.setOnClickListener(v -> {
            configOpen = !configOpen;
            arrow.animate().rotation(configOpen ? 180.0f : 0.0f).setDuration(200L).start();
            box.setVisibility(configOpen ? View.VISIBLE : View.GONE);
            head.setStateDescription(configOpen ? "Expanded" : "Collapsed");
        });
        return box;
    }

    /** One row: icon, an optional name above the main text, a summary under it, and something at the end. */
    private LinearLayout row(LinearLayout box, int iconRes, String over, String title, String summary, View end,
            View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(a.dp(64));
        r.setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14));
        if (iconRes != 0) iconView(iconRes, a.cOnSurfaceVar, r, 24, 16);
        LinearLayout col = vertical();
        if (over != null) col.addView(a.text(over, 12.0f, a.cOnSurfaceVar, true));
        col.addView(a.text(title, 16.0f, a.cOnSurface, over == null));
        if (summary != null) col.addView(a.text(summary, 14.0f, a.cOnSurfaceVar, false));
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        if (end != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(a.dp(12));
            r.addView(end, lp);
        }
        if (click != null) r.setOnClickListener(click);
        box.addView(r, wide());
        return r;
    }

    private LinearLayout switchRow(LinearLayout box, int iconRes, String title, String summary, boolean on,
            Predicate<Boolean> change) {
        LinearLayout r = row(box, iconRes, null, title, summary, null, null);
        addSwitch(r, on, change);
        return r;
    }

    private void secureSwitch(LinearLayout box, int iconRes, String title, String summary, String key, boolean unset) {
        switchRow(box, iconRes, title, summary, Spoof.isOn(get(key), unset), on -> ok(save(key, on ? "1" : "0")));
    }

    /** Puts a switch at the end of a row; the whole row flips it, but only once the change went through. */
    private void addSwitch(LinearLayout r, boolean on, Predicate<Boolean> change) {
        Switch sw = switchView(on);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(a.dp(12));
        r.addView(sw, lp);
        r.setStateDescription(on ? "On" : "Off");
        r.setOnClickListener(v -> {
            boolean want = !sw.isChecked();
            if (!change.test(want)) return;
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            sw.setChecked(want);
            r.setStateDescription(want ? "On" : "Off");
        });
    }

    /** The app's switch with a tick or a cross on its thumb. Shows a state only: the row around it takes the taps. */
    private Switch switchView(boolean on) {
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[] { android.R.attr.state_checked }, thumb(a.cOnPrimary, R.drawable.ic_check, a.cPrimary));
        thumb.addState(new int[0], thumb(a.cOnSurfaceVar, R.drawable.ic_close, a.cBg));
        Switch sw = new Switch(a);
        sw.setTrackDrawable(a.m3Track());
        sw.setThumbDrawable(thumb);
        sw.setSwitchMinWidth(a.dp(56));
        sw.setChecked(on);
        sw.setClickable(false);
        sw.setFocusable(false);
        sw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return sw;
    }

    private Drawable thumb(int color, int iconRes, int iconColor) {
        LayerDrawable d = (LayerDrawable) a.disc(color, 24);
        int mark = d.addLayer(icon(iconRes, iconColor));
        d.setLayerSize(mark, a.dp(16), a.dp(16));
        d.setLayerGravity(mark, Gravity.CENTER);
        return d;
    }

    private LinearLayout appRow(Drawable icon, String label, String sub, View end) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(a.dp(64));
        r.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(icon);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(a.dp(40), a.dp(40));
        ip.setMarginEnd(a.dp(16));
        r.addView(iv, ip);
        LinearLayout col = vertical();
        TextView[] lines = { a.text(label, 16.0f, a.cOnSurface, true), a.text(sub, 12.0f, a.cOnSurfaceVar, false) };
        for (TextView t : lines) {
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(t);
        }
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.setMarginStart(a.dp(12));
        r.addView(end, ep);
        return r;
    }

    private TextView chip(String label, int tone) {
        int ink = tone == GOOD ? a.cSuccess : tone == WARN ? a.cTertiary : tone == BAD ? a.cError : a.cOnSurface;
        TextView t = a.text(label, 12.0f, ink, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setMaxWidth(a.dp(160));
        t.setPadding(a.dp(10), a.dp(4), a.dp(10), a.dp(4));
        t.setBackground(a.rounded(tone == PLAIN ? a.veil(0.1f) : MainActivity.withAlpha(ink, 0.16f), 12));
        return t;
    }

    /** A pill button with an icon. The main one of a screen is filled; the rest are quiet. */
    private View pill(String label, int iconRes, boolean filled, boolean enabled, View.OnClickListener click) {
        LinearLayout p = new LinearLayout(a);
        int ink = filled ? a.cOnPrimary : a.cOnSurface;
        p.setGravity(Gravity.CENTER);
        p.setPadding(a.dp(8), 0, a.dp(8), 0); // three of them still fit side by side on a narrow phone
        p.setMinimumHeight(a.dp(48));
        p.setBackground(ripple(filled ? a.cPrimary : a.veil(0.12f), 24, 24));
        iconView(iconRes, ink, p, 18, 6);
        TextView t = a.text(label, 14.0f, ink, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        p.addView(t);
        p.setStateListAnimator(a.pressScale(0.96f));
        p.setOnClickListener(click);
        enable(p, enabled);
        if (screen == TARGETS) targetPills.add(p);
        return p;
    }

    /** The screen's main button: taller, full width; it spins while its work runs. */
    private void primary(View pill) {
        LinearLayout p = (LinearLayout) pill;
        p.setMinimumHeight(a.dp(56));
        p.setBackground(ripple(a.cPrimary, 28, 28));
        ((TextView) p.getChildAt(1)).setTextSize(16.0f);
        LinearLayout.LayoutParams ip = (LinearLayout.LayoutParams) p.getChildAt(0).getLayoutParams();
        ip.width = ip.height = a.dp(24);
        ip.setMarginEnd(a.dp(8));
        if (!p.isEnabled()) {
            ProgressBar spin = new ProgressBar(a);
            spin.setIndeterminateTintList(ColorStateList.valueOf(a.cOnPrimary));
            p.removeViewAt(0);
            p.addView(spin, 0, ip);
        }
        body.addView(p, gap(16));
    }

    private LinearLayout pillRow(View... pills) {
        LinearLayout line = new LinearLayout(a);
        for (int i = 0; i < pills.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            if (i > 0) lp.setMarginStart(a.dp(8));
            line.addView(pills[i], lp);
        }
        return line;
    }

    private void actions(View... pills) {
        body.addView(pillRow(pills), gap(8));
    }

    private void footer(String text) {
        LinearLayout f = vertical();
        f.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16));
        f.setBackground(surface(24, 24));
        iconView(R.drawable.ic_tab_info, a.cOnSurfaceVar, f, 20, 0);
        TextView t = a.text(text, 14.0f, a.cOnSurfaceVar, false);
        t.setPadding(0, a.dp(8), 0, 0);
        f.addView(t);
        body.addView(f, gap(24));
    }

    private View empty(int iconRes, String title, String text) {
        LinearLayout e = vertical();
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(a.dp(32), a.dp(32), a.dp(32), a.dp(32));
        e.setBackground(surface(24, 24));
        iconView(iconRes, a.cOnSurfaceVar, e, 48, 0);
        TextView t = a.text(title, 16.0f, a.cOnSurface, true);
        t.setPadding(0, a.dp(8), 0, a.dp(8));
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        e.addView(t);
        TextView s = a.text(text, 14.0f, a.cOnSurfaceVar, false);
        s.setGravity(Gravity.CENTER_HORIZONTAL);
        e.addView(s);
        return e;
    }

    private static TextWatcher onText(Consumer<String> changed) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                changed.accept(s.toString());
            }
        };
    }

    // -------------------------------------------------------------------------
    // Sheets
    // -------------------------------------------------------------------------

    /**
     * A sheet with a title, its content and buttons: an optional destructive one on the left, then cancel and the main
     * one, which closes the sheet when it returns true. onCancel also covers back and a tap outside.
     */
    private void dialog(String title, View content, String left, Runnable onLeft, String cancel, Runnable onCancel,
            String main, boolean danger, BooleanSupplier onMain) {
        Dialog[] d = new Dialog[1];
        LinearLayout wrap = vertical();
        wrap.addView(a.sheetTitle(title));
        wrap.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(16));
        if (left != null) {
            bar.addView(a.button(left, MainActivity.BTN_TEXT, a.cError, v -> {
                d[0].dismiss();
                onLeft.run();
            }));
        }
        bar.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1.0f));
        bar.addView(a.button(cancel, MainActivity.BTN_TONAL, a.cOnSurface, v -> d[0].cancel()));
        Button b = a.button(main, danger ? MainActivity.BTN_TEXT : MainActivity.BTN_FILLED, a.cError, v -> {
            if (onMain.getAsBoolean()) d[0].dismiss();
        });
        b.setId(android.R.id.button1);
        bar.addView(b, MainActivity.gapBefore(b, a.dp(8)));
        wrap.addView(bar);
        d[0] = a.sheet(wrap);
        if (onCancel != null) d[0].setOnCancelListener(x -> onCancel.run());
        dialog = d[0];
    }

    private TextView message(String text) {
        TextView t = a.text(text, 14.0f, a.cOnSurfaceVar, false);
        t.setPadding(a.dp(20), 0, a.dp(20), a.dp(8));
        return t;
    }

    private void confirm(String title, String message, String yes, boolean danger, Runnable onYes) {
        dialog(title, message(message), null, null, "Cancel", null, yes, danger, () -> {
            onYes.run();
            return true;
        });
    }

    /** One choice of several, confirmed with Select. subs may be null, or hold null for a choice without a note. */
    private void choose(String title, List<String> names, List<String> subs, int selected, IntConsumer pick) {
        RadioGroup options = new RadioGroup(a);
        options.setPadding(a.dp(12), 0, a.dp(12), 0);
        for (int i = 0; i < names.size(); i++) {
            String sub = subs == null ? null : subs.get(i);
            SpannableString label = new SpannableString(sub == null ? names.get(i) : names.get(i) + "\n" + sub);
            if (sub != null) {
                int from = names.get(i).length() + 1;
                label.setSpan(new RelativeSizeSpan(0.8125f), from, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                label.setSpan(new ForegroundColorSpan(a.cOnSurfaceVar), from, label.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            RadioButton b = new RadioButton(a);
            b.setId(i + 1);
            b.setText(label);
            b.setTextSize(16.0f);
            b.setTextColor(a.cOnSurface);
            b.setButtonTintList(ColorStateList.valueOf(a.cPrimary));
            b.setMinHeight(a.dp(48));
            b.setPadding(a.dp(12), a.dp(8), a.dp(8), a.dp(8));
            b.setBackground(ripple(Color.TRANSPARENT, 16, 16));
            options.addView(b, new RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (selected >= 0) options.check(selected + 1);
        ScrollView sv = new ScrollView(a);
        sv.addView(options);
        dialog(title, sv, null, null, "Cancel", null, "Select", false, () -> {
            pick.accept(options.getCheckedRadioButtonId() - 1);
            return true;
        });
        View select = dialog.findViewById(android.R.id.button1);
        enable(select, selected >= 0);
        options.setOnCheckedChangeListener((g, id) -> enable(select, true));
        if (selected >= 0) sv.post(() -> sv.scrollTo(0, options.getChildAt(selected).getTop()));
    }

    /** Edits one text. check stores it and returns null, or returns what is wrong, shown under the field. */
    private void edit(String title, String note, String value, String hint, int lines, Function<String, String> check,
            Runnable onDelete) {
        LinearLayout content = vertical();
        if (note != null) content.addView(message(note));
        EditText field = a.field(hint, "");
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (lines > 1 ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        field.setSingleLine(lines == 1);
        field.setMaxLines(lines);
        field.setText(value);
        field.setSelection(field.length());
        LinearLayout.LayoutParams lp = gap(4);
        lp.leftMargin = lp.rightMargin = a.dp(20);
        content.addView(field, lp);
        TextView error = a.text("", 13.0f, a.cError, false);
        error.setPadding(a.dp(24), a.dp(6), a.dp(24), 0);
        content.addView(error);
        field.addTextChangedListener(onText(t -> error.setText("")));
        dialog(title, content, onDelete == null ? null : "Delete", onDelete, "Cancel", null, "OK", false, () -> {
            String problem = check.apply(field.getText().toString().trim());
            if (problem != null) {
                error.setText(problem);
                return false;
            }
            render();
            return true;
        });
        field.requestFocus();
        field.post(() -> a.getSystemService(InputMethodManager.class).showSoftInput(field, 0));
    }
}
