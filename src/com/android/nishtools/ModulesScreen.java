package com.android.nishtools;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Native frosted-glass Integrity screen matching NishTools' Monitor/Battery/Thermal UI.
 * Talks exclusively to /dev/socket/nish_ctl (u:r:nishd:s0) and /system/libexec/nish/nish_ops.sh.
 * Zero Magisk/KSU scripts, zero /data/adb, zero WebView.
 */
final class ModulesScreen {
    private static final String OPS = "/system/bin/nish_ops.sh";
    private static final String ST = "/data/local/ns/st_data";

    private static final int REQ_IMPORT_KEYBOX = 501;
    private static final int REQ_IMPORT_PIF = 502;
    private static final int MAX_IMPORT_BYTES = 512 * 1024;

    private final MainActivity a;
    private boolean syncing;

    private TextView stTee, stHook, stDaemon, stSummary;
    private TextView rowPifFetchSub, rowDeletePifSub, rowTargetSub, rowPatchSub, rowMmManualSub, rowRkpStatus;

    private Switch swSpoofPatch;
    private Switch swRkpEnabled, swRkpStrongBox, swRkpFallback;
    private Switch swSpoofBuild, swSpoofProps, swSpoofProvider, swSpoofVending, swSpoofVendingId;
    private Switch swMmEnabled, swMmRecycle;

    private String curPatchDate = "auto";
    private String curMmManual = "";
    private String curPifDevice = "";
    private boolean hasPif = false;
    private boolean pifFetching = false;
    private final Map<String, String> curPifFlags = new HashMap<>();

    ModulesScreen(MainActivity a) {
        this.a = a;
    }

    void build(LinearLayout page) {
        // --- Status Card ---
        LinearLayout stat = a.statCard(page);
        stat.setPadding(a.dp(8), a.dp(18), a.dp(8), a.dp(16));

        TextView cardTitle = a.text("Status", 17.0f, a.cOnSurface, true);
        cardTitle.setPadding(a.dp(12), 0, 0, a.dp(12));
        stat.addView(cardTitle);

        LinearLayout row = new LinearLayout(a);
        stat.addView(row);
        stTee = a.dashStat(row, "TEE", 24);
        stHook = a.dashStat(row, "Prop Hook", 24);
        stDaemon = a.dashStat(row, "nishd", 24);

        stSummary = a.text("Checking native services...", 13.0f, a.cOnSurfaceVar, false);
        stSummary.setPadding(a.dp(12), a.dp(14), a.dp(12), a.dp(10));
        stat.addView(stSummary);

        LinearLayout btnRow = new LinearLayout(a);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btnRow.setPadding(a.dp(12), a.dp(4), a.dp(12), 0);

        Button btnRecycle = a.button("Recycle GMS", MainActivity.BTN_TONAL, a.cOnSurface,
                v -> runOp("Recycling GMS...", "recycle", "Play Integrity recycled"));
        Button btnRefresh = a.button("Refresh All", MainActivity.BTN_FILLED, a.cOnPrimary,
                v -> runOp("Refreshing keybox & PIF...", "refresh", "Integrity refreshed"));
        btnRow.addView(btnRecycle);
        btnRow.addView(btnRefresh, MainActivity.gapBefore(btnRefresh, a.dp(8)));
        stat.addView(btnRow);

        // --- Play Integrity Fix (PIF) ---
        a.section(page, "Play Integrity Fix");
        LinearLayout pifCard = a.card(page);
        rowPifFetchSub = a.row(pifCard, R.drawable.ic_fingerprint, "Fetch Pixel fingerprint", "Choose Beta or Canary Pixel fingerprint from Google", a.cOnSurface,
                v -> pickPifChannel());
        a.row(pifCard, R.drawable.ic_file_open, "Import PIF config", "Load pif.prop or pif.json file", a.cOnSurface,
                v -> pickFile(REQ_IMPORT_PIF));
        rowDeletePifSub = a.row(pifCard, R.drawable.ic_delete, "Delete PIF config", "Remove pif.prop to revert to stock build fingerprint & props", a.cError,
                v -> confirmDeletePif());
        swSpoofBuild = bindFlag(pifCard, "Spoof Build fields", "Apply PIF Build.* fields in GMS / DroidGuard", "spoofBuild");
        swSpoofProps = bindFlag(pifCard, "Spoof system properties", "Hook ro.* reads in GMS / DroidGuard", "spoofProps");
        swSpoofVending = bindFlag(pifCard, "Spoof Play Store", "Apply PIF fingerprint to Play Store", "spoofVendingFinger");
        swSpoofVendingId = bindFlag(pifCard, "Spoof Play Store brand/device/model", "Also show PIF Brand, Device & Model in Play Store", "spoofVendingIdentity");
        swSpoofProvider = bindFlag(pifCard, "Spoof keystore provider", "Keep OFF when nish_teesim is active", "spoofProvider");

        // --- Keybox & Attestation ---
        a.section(page, "Keybox & Attestation");
        LinearLayout attCard = a.card(page);
        a.row(attCard, R.drawable.ic_cloud_download, "Fetch Strong keybox", "Download fresh keybox and match OEM", a.cOnSurface,
                v -> runOp("Fetching keybox...", "fetch_keybox", "Keybox updated"));
        a.row(attCard, R.drawable.ic_upload, "Import keybox.xml", "Use your own keybox file", a.cOnSurface,
                v -> pickFile(REQ_IMPORT_KEYBOX));
        rowTargetSub = a.row(attCard, R.drawable.ic_apps, "Target apps", "Loading...", a.cOnSurface,
                v -> openTargetPicker());
        rowPatchSub = a.row(attCard, R.drawable.ic_calendar, "Security patch level", "auto", a.cOnSurface,
                v -> openPatchSheet());
        swSpoofPatch = a.toggle(attCard, "Sync system security patch prop", "Also apply resetprop to ro.build.version.security_patch");
        swSpoofPatch.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) runCmd("sh " + OPS + " set spoof_patch_props " + (checked ? "1" : "0"), null);
        });
        a.row(attCard, R.drawable.ic_restore, "Reset to defaults", "Restore default keybox, PIF, and targets", a.cError,
                v -> confirmReset());

        // --- On-Device RKP Keybox Generator (Qualcomm KeyMint TA) ---
        a.section(page, "RKP Keybox Generator");
        LinearLayout rkpCard = a.card(page);
        swRkpEnabled = a.toggle(rkpCard, "On-device RKP generator", "Mint private Google-signed RKP keybox via KeyMint TA");
        swRkpEnabled.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) runCmd("sh " + OPS + " set rkp_gen_enabled " + (checked ? "1" : "0"), null);
        });
        swRkpStrongBox = a.toggle(rkpCard, "StrongBox security level", "Request StrongBox TA (level 2) instead of TEE (level 1)");
        swRkpStrongBox.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) runCmd("sh " + OPS + " set rkp_gen_strongbox " + (checked ? "1" : "0"), null);
        });
        swRkpFallback = a.toggle(rkpCard, "Mirror fallback", "Fall back to remote mirror if KeyMint TA rejects CSR");
        swRkpFallback.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) runCmd("sh " + OPS + " set rkp_gen_fallback " + (checked ? "1" : "0"), null);
        });
        rowRkpStatus = a.row(rkpCard, R.drawable.ic_cloud_download, "Mint RKP keybox now", "Checking KeyMint TA...", a.cOnSurface,
                v -> runOp("Minting private RKP keybox...", "mint_rkp", "Private RKP keybox minted"));

        // --- Manufacturer Matcher ---
        a.section(page, "Manufacturer Matcher");
        LinearLayout mmCard = a.card(page);
        swMmEnabled = a.toggle(mmCard, "Match manufacturer", "Align Build.MANUFACTURER with RKP keybox OEM");
        swMmEnabled.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) runCmd("sh " + OPS + " set_mm enabled " + (checked ? "1" : "0"), null);
        });
        swMmRecycle = a.toggle(mmCard, "Auto-recycle detectors", "Restart detectors when keybox OEM changes");
        swMmRecycle.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) runCmd("sh " + OPS + " set_mm recycle_auto " + (checked ? "1" : "0"), null);
        });
        rowMmManualSub = a.row(mmCard, R.drawable.ic_edit, "Manual manufacturer", "Auto (follow keybox OEM)", a.cOnSurface,
                v -> openManualMfrSheet());
        a.row(mmCard, R.drawable.ic_swap, "Apply matcher now", "Re-parse keybox certificate and update OEM", a.cOnSurface,
                v -> runOp("Applying Manufacturer Matcher...", "match", "Matcher applied"));
    }

    private Switch bindFlag(LinearLayout card, String title, String sub, String flagKey) {
        Switch sw = a.toggle(card, title, sub);
        sw.setOnCheckedChangeListener((btn, checked) -> {
            if (!syncing) {
                runCmd("sh " + OPS + " set_flag " + flagKey + " " + (checked ? "1" : "0"),
                        flagKey + " = " + (checked ? "1" : "0"));
            }
        });
        return sw;
    }

    void refresh() {
        if (stDaemon == null) return;
        a.runAsync(() -> {
            BridgeClient.Result r = BridgeClient.exec("sh " + OPS + " status");
            Map<String, String> m = new HashMap<>();
            if (r.ok()) {
                for (String line : r.stdout.split("\n")) {
                    int eq = line.indexOf('=');
                    if (eq > 0) m.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                }
            }
            a.runOnUiThread(() -> applyState(r.ok(), m, r.stderr));
        });
    }

    private void applyState(boolean online, Map<String, String> m, String err) {
        if (stDaemon == null) return;
        stDaemon.setText(online ? "Online" : "Offline");
        stDaemon.setTextColor(online ? a.cSuccess : a.cError);

        if (!online) {
            stTee.setText("–");
            stTee.setTextColor(a.cOnSurfaceVar);
            stHook.setText("–");
            stHook.setTextColor(a.cOnSurfaceVar);
            stSummary.setText(err == null || err.isEmpty() ? "nishd daemon offline" : "nishd: " + err.trim());
            return;
        }

        boolean teeOn = "1".equals(m.get("tee"));
        boolean hookOn = "1".equals(m.get("hook"));
        stTee.setText(teeOn ? "Active" : "Off");
        stTee.setTextColor(teeOn ? a.cSuccess : a.cError);
        stHook.setText(hookOn ? "Active" : "Off");
        stHook.setTextColor(hookOn ? a.cSuccess : a.cTertiary);

        String model = firstNonEmpty(m.get("pif_MODEL"), m.get("pif_ro.product.model"), "");
        String patch = firstNonEmpty(m.get("pif_SECURITY_PATCH"), m.get("pif_ro.build.version.security_patch"), "–");
        curPifDevice = firstNonEmpty(m.get("pif_DEVICE"), m.get("pif_ro.product.device"), "");
        hasPif = "1".equals(m.get("pif_present")) || !model.isEmpty();
        String realMfr = firstNonEmpty(m.get("mms_real_mfr"), "–");
        String appMfr = firstNonEmpty(m.get("mms_applied"), realMfr);
        String kbType = firstNonEmpty(m.get("mms_kb_type"), "keybox").toUpperCase();
        String oemPart = realMfr.equals(appMfr) ? appMfr : (realMfr + " → " + appMfr);
        String pifPart = hasPif
                ? ((model.isEmpty() ? "Loaded" : model) + " (" + patch + ")")
                : "Stock (no pif.prop)";
        stSummary.setText("PIF: " + pifPart + " · OEM: " + oemPart + " [" + kbType + "]");
        if (rowDeletePifSub != null) {
            rowDeletePifSub.setText(hasPif
                    ? "Remove pif.prop to revert to stock build fingerprint & props"
                    : "No pif.prop loaded (using stock build fingerprint)");
        }

        rowTargetSub.setText(firstNonEmpty(m.get("targets"), "0") + " apps in target.txt");
        curPatchDate = firstNonEmpty(m.get("cfg_patch_date"), "auto");
        rowPatchSub.setText(curPatchDate.isEmpty() ? "auto" : curPatchDate);
        curMmManual = firstNonEmpty(m.get("mmc_manufacturer"), "");
        rowMmManualSub.setText(curMmManual.isEmpty() ? "Auto (follow keybox OEM)" : curMmManual);

        boolean taReady = "1".equals(m.get("rkp_ta_avail"));
        String rkpLast = firstNonEmpty(m.get("cfg_rkp_last_result"), "");
        String rkpSub = taReady ? "KeyMint TA ready" : "KeyMint TA not installed";
        if (!rkpLast.isEmpty()) rkpSub += " · " + rkpLast;
        rowRkpStatus.setText(rkpSub);

        syncing = true;
        try {
            swSpoofPatch.setChecked("1".equals(m.get("cfg_spoof_patch_props")));
            swRkpEnabled.setChecked(!"0".equals(m.get("cfg_rkp_gen_enabled")));
            swRkpStrongBox.setChecked("1".equals(m.get("cfg_rkp_gen_strongbox")));
            swRkpFallback.setChecked(!"0".equals(m.get("cfg_rkp_gen_fallback")));
            boolean bOn = flagOn(m.get("pif_spoofBuild"), true);
            boolean pOn = flagOn(m.get("pif_spoofProps"), true);
            boolean vOn = flagOn(m.get("pif_spoofVendingFinger"), true);
            boolean viOn = flagOn(m.get("pif_spoofVendingIdentity"), true);
            boolean prOn = flagOn(m.get("pif_spoofProvider"), false);
            boolean mmOn = !"0".equals(m.get("mmc_enabled"));
            curPifFlags.put("spoofBuild", bOn ? "1" : "0");
            curPifFlags.put("spoofProps", pOn ? "1" : "0");
            curPifFlags.put("spoofVendingFinger", vOn ? "1" : "0");
            curPifFlags.put("spoofVendingIdentity", viOn ? "1" : "0");
            curPifFlags.put("spoofProvider", prOn ? "1" : "0");
            swSpoofBuild.setChecked(bOn);
            swSpoofProps.setChecked(pOn);
            swSpoofVending.setChecked(vOn);
            swSpoofVendingId.setChecked(viOn);
            swSpoofProvider.setChecked(prOn);
            setFlagEnabled(swSpoofBuild, hasPif);
            setFlagEnabled(swSpoofProps, hasPif);
            setFlagEnabled(swSpoofVending, hasPif);
            setFlagEnabled(swSpoofVendingId, hasPif);
            setFlagEnabled(swSpoofProvider, hasPif);
            swMmEnabled.setChecked(mmOn);
            swMmRecycle.setChecked(!"0".equals(m.get("mmc_recycle_auto")));
        } finally {
            syncing = false;
        }
    }

    private static boolean flagOn(String v, boolean def) {
        if (v == null || v.isEmpty()) return def;
        return "1".equals(v) || "true".equalsIgnoreCase(v);
    }

    private static String firstNonEmpty(String... vals) {
        for (String v : vals) if (v != null && !v.isEmpty()) return v;
        return "";
    }

    private void runOp(String startMsg, String op, String doneMsg) {
        a.toast(startMsg);
        runCmd("sh " + OPS + " " + op, doneMsg);
    }

    private void runCmd(String cmd, String okToast) {
        a.runAsync(() -> {
            BridgeClient.Result r = BridgeClient.exec(cmd);
            a.runOnUiThread(() -> {
                if (r.ok()) {
                    if (okToast != null) a.toast(okToast);
                } else {
                    String msg = r.stderr.trim();
                    a.toast("Error: " + (msg.isEmpty() ? "exit " + r.errno : msg));
                }
                refresh();
            });
        });
    }

    private void pickFile(int reqCode) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            a.startActivityForResult(i, reqCode);
        } catch (ActivityNotFoundException e) {
            a.toast("No file picker installed");
        }
    }

    void onFilePicked(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode != REQ_IMPORT_KEYBOX && requestCode != REQ_IMPORT_PIF) return;
        Uri uri = data.getData();
        a.runAsync(() -> {
            String content = readTextUri(uri);
            if (content == null || content.trim().isEmpty()) {
                a.runOnUiThread(() -> a.toast("Could not read file"));
                return;
            }
            if (requestCode == REQ_IMPORT_KEYBOX) {
                if (!content.contains("<AndroidAttestation") && !content.contains("<Keybox")) {
                    a.runOnUiThread(() -> a.toast("Not a valid keybox.xml"));
                    return;
                }
                String cmd = "printf '%s' " + BridgeClient.shQuote(content) + " > " + ST + "/keybox.xml && "
                        + "chmod 644 " + ST + "/keybox.xml && rm -rf " + ST + "/persistent_keys && "
                        + "sh " + OPS + " match && sh " + OPS + " recycle";
                BridgeClient.Result r = BridgeClient.exec(cmd);
                a.runOnUiThread(() -> {
                    a.toast(r.ok() ? "Keybox imported" : "Import failed: " + r.stderr.trim());
                    refresh();
                });
            } else {
                String propText;
                try {
                    propText = normalizePifImport(content);
                } catch (Exception e) {
                    a.runOnUiThread(() -> a.toast("Invalid PIF file: " + e.getMessage()));
                    return;
                }
                String cmd = "printf '%s' " + BridgeClient.shQuote(propText) + " > " + ST + "/pif.prop && "
                        + "chmod 644 " + ST + "/pif.prop && sh " + OPS + " set pif_deleted '' && "
                        + "sh " + OPS + " sync_patch && sh " + OPS + " recycle";
                BridgeClient.Result r = BridgeClient.exec(cmd);
                a.runOnUiThread(() -> {
                    a.toast(r.ok() ? "PIF imported" : "Import failed: " + r.stderr.trim());
                    refresh();
                });
            }
        });
    }

    private String readTextUri(Uri uri) {
        try (InputStream is = a.getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n, total = 0;
            while ((n = is.read(buf)) > 0) {
                total += n;
                if (total > MAX_IMPORT_BYTES) return null;
                baos.write(buf, 0, n);
            }
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private void openTargetPicker() {
        a.runAsync(() -> {
            BridgeClient.Result r = BridgeClient.exec("cat " + ST + "/target.txt 2>/dev/null");
            Set<String> current = new LinkedHashSet<>();
            if (r.ok()) {
                for (String line : r.stdout.split("\n")) {
                    String s = line.trim();
                    if (s.isEmpty() || s.startsWith("#")) continue;
                    if (s.endsWith("!") || s.endsWith("?")) s = s.substring(0, s.length() - 1);
                    if (!s.isEmpty()) current.add(s);
                }
            }
            a.runOnUiThread(() -> a.openMultiAppPicker("Target apps", current, true, picked -> {
                List<String> sorted = new ArrayList<>(picked);
                Collections.sort(sorted);
                StringBuilder sb = new StringBuilder();
                for (String p : sorted) sb.append(p).append('\n');
                String cmd = "printf '%s' " + BridgeClient.shQuote(sb.toString()) + " > " + ST + "/target.txt && "
                        + "chmod 644 " + ST + "/target.txt && sh " + OPS + " recycle";
                a.toast("Saving target.txt...");
                runCmd(cmd, "Saved " + sorted.size() + " targets");
            }));
        });
    }

    private void openPatchSheet() {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(a.sheetTitle("Security patch level"));

        TextView hint = a.text("Enter YYYY-MM-DD (e.g. 2026-12-05) or tap Auto to follow PIF.", 13.5f, a.cOnSurfaceVar, false);
        hint.setPadding(a.dp(20), 0, a.dp(20), a.dp(12));
        body.addView(hint);

        EditText et = a.field("YYYY-MM-DD", "auto".equals(curPatchDate) ? "" : curPatchDate);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.setMargins(a.dp(20), 0, a.dp(20), a.dp(16));
        body.addView(et, flp);

        final Dialog[] dlg = new Dialog[1];
        LinearLayout footer = new LinearLayout(a);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(a.dp(20), 0, a.dp(20), a.dp(16));
        footer.addView(a.button("Auto", MainActivity.BTN_TEXT, a.cOnSurfaceVar, v -> {
            dlg[0].dismiss();
            runCmd("sh " + OPS + " sync_patch auto", "Security patch set to auto");
        }));
        Button save = a.button("Save", MainActivity.BTN_FILLED, a.cOnPrimary, v -> {
            String val = et.getText().toString().trim();
            if (!val.isEmpty() && !val.matches("\\d{4}-\\d{2}-\\d{2}")) {
                a.toast("Use YYYY-MM-DD format");
                return;
            }
            dlg[0].dismiss();
            runCmd("sh " + OPS + " sync_patch " + BridgeClient.shQuote(val.isEmpty() ? "auto" : val),
                    "Security patch updated");
        });
        footer.addView(save, MainActivity.gapBefore(save, a.dp(8)));
        body.addView(footer);
        dlg[0] = a.sheet(body);
    }

    private void openManualMfrSheet() {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(a.sheetTitle("Manual manufacturer"));

        TextView hint = a.text("Override Build.MANUFACTURER (e.g. OnePlus, Google, Xiaomi), or tap Auto.", 13.5f, a.cOnSurfaceVar, false);
        hint.setPadding(a.dp(20), 0, a.dp(20), a.dp(12));
        body.addView(hint);

        EditText et = a.field("Manufacturer", curMmManual);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.setMargins(a.dp(20), 0, a.dp(20), a.dp(16));
        body.addView(et, flp);

        final Dialog[] dlg = new Dialog[1];
        LinearLayout footer = new LinearLayout(a);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(a.dp(20), 0, a.dp(20), a.dp(16));
        footer.addView(a.button("Auto", MainActivity.BTN_TEXT, a.cOnSurfaceVar, v -> {
            dlg[0].dismiss();
            runCmd("sh " + OPS + " set_mm manufacturer ''", "Manufacturer set to auto");
        }));
        Button save = a.button("Apply", MainActivity.BTN_FILLED, a.cOnPrimary, v -> {
            String val = et.getText().toString().trim();
            dlg[0].dismiss();
            runCmd("sh " + OPS + " set_mm manufacturer " + BridgeClient.shQuote(val), "Manufacturer updated");
        });
        footer.addView(save, MainActivity.gapBefore(save, a.dp(8)));
        body.addView(footer);
        dlg[0] = a.sheet(body);
    }

    private static void setFlagEnabled(Switch sw, boolean enabled) {
        if (sw == null) return;
        sw.setEnabled(enabled);
        if (sw.getParent() instanceof View) {
            View row = (View) sw.getParent();
            row.setEnabled(enabled);
            row.setAlpha(enabled ? 1.0f : 0.45f);
        }
    }

    private void pickPifChannel() {
        if (pifFetching) {
            a.toast("Already fetching from Google...");
            return;
        }
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(a.sheetTitle("Select channel"));

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(a.dp(8), 0, a.dp(8), a.dp(12));
        final Dialog[] dlg = new Dialog[1];
        a.row(list, R.drawable.ic_cloud_download, "Latest release", "Fingerprint from the current Pixel Beta OTA", a.cOnSurface, v -> {
            dlg[0].dismiss();
            fetchPifDevices(false);
        });
        a.row(list, R.drawable.ic_fingerprint, "Canary release", "Newest Canary build from the Android Flash Tool", a.cOnSurface, v -> {
            dlg[0].dismiss();
            fetchPifDevices(true);
        });
        body.addView(list);
        dlg[0] = a.sheet(body);
    }

    private void fetchPifDevices(boolean canary) {
        pifFetching = true;
        if (rowPifFetchSub != null) rowPifFetchSub.setText("Fetching from Google…");
        a.runAsync(() -> {
            PifFetcher.Devices found = null;
            String err = null;
            try {
                found = PifFetcher.devices(canary, a.getApplicationInfo().sourceDir);
            } catch (Exception e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            PifFetcher.Devices got = found;
            String why = err;
            a.runOnUiThread(() -> {
                pifFetching = false;
                if (rowPifFetchSub != null) rowPifFetchSub.setText("Choose Beta or Canary Pixel fingerprint from Google");
                if (why != null) {
                    a.toast("Failed: " + why);
                    return;
                }
                if (got == null || got.list.isEmpty()) {
                    a.toast("Failed: No devices found");
                    return;
                }
                pickPifDevice(got);
            });
        });
    }

    private void pickPifDevice(PifFetcher.Devices found) {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(a.sheetTitle("Select device"));

        ScrollView scroll = new ScrollView(a);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(a.dp(8), 0, a.dp(8), a.dp(12));
        scroll.addView(list);

        final Dialog[] dlg = new Dialog[1];
        for (PifFetcher.Device d : found.list) {
            boolean active = d.codename.equals(curPifDevice);
            int icon = active ? R.drawable.ic_check : R.drawable.ic_fingerprint;
            int color = active ? a.cPrimary : a.cOnSurface;
            String sub = d.codename + (active ? " · active" : "");
            a.row(list, icon, d.model, sub, color, v -> {
                dlg[0].dismiss();
                fetchPifForDevice(d, found);
            });
        }
        int maxH = Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.58f);
        body.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        dlg[0] = a.sheet(body);
    }

    private void fetchPifForDevice(PifFetcher.Device device, PifFetcher.Devices from) {
        pifFetching = true;
        if (rowPifFetchSub != null) rowPifFetchSub.setText("Generating configuration for " + device.model + "…");
        a.runAsync(() -> {
            JSONObject cfg = null;
            String err = null;
            try {
                cfg = PifFetcher.config(device, from, a.getApplicationInfo().sourceDir);
            } catch (Exception e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            if (err != null || cfg == null) {
                String why = err != null ? err : "empty config";
                a.runOnUiThread(() -> {
                    pifFetching = false;
                    if (rowPifFetchSub != null) rowPifFetchSub.setText("Choose Beta or Canary Pixel fingerprint from Google");
                    a.toast("Failed: " + why);
                });
                return;
            }
            String propText = jsonToPifProp(cfg, true);
            String cmd = "printf '%s' " + BridgeClient.shQuote(propText) + " > " + ST + "/pif.prop && "
                    + "chmod 644 " + ST + "/pif.prop && sh " + OPS + " set pif_deleted '' && "
                    + "sh " + OPS + " sync_patch && sh " + OPS + " recycle";
            BridgeClient.Result r = BridgeClient.exec(cmd);
            a.runOnUiThread(() -> {
                pifFetching = false;
                if (rowPifFetchSub != null) rowPifFetchSub.setText("Choose Beta or Canary Pixel fingerprint from Google");
                if (r.ok()) {
                    a.toast("Fetched fingerprint for " + device.model);
                } else {
                    String msg = r.stderr.trim();
                    a.toast("Save failed: " + (msg.isEmpty() ? "exit " + r.errno : msg));
                }
                refresh();
            });
        });
    }

    private String normalizePifImport(String raw) throws JSONException {
        String s = raw == null ? "" : raw.replace("\uFEFF", "").trim();
        if (s.startsWith("{")) {
            return jsonToPifProp(new JSONObject(s), false);
        }
        return raw;
    }

    private String jsonToPifProp(JSONObject cfg, boolean preserveFlags) {
        StringBuilder sb = new StringBuilder();
        String[] order = {
                "FINGERPRINT", "MANUFACTURER", "MODEL", "BRAND", "PRODUCT", "DEVICE",
                "RELEASE", "ID", "INCREMENTAL", "TYPE", "TAGS",
                "SECURITY_PATCH", "DEVICE_INITIAL_SDK_INT"
        };
        Set<String> emitted = new LinkedHashSet<>();
        for (String k : order) {
            String v = cfg.optString(k, "");
            if (!v.isEmpty()) {
                sb.append(k).append('=').append(v).append('\n');
                emitted.add(k);
            }
        }
        Iterator<String> it = cfg.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (emitted.contains(k) || k.startsWith("spoof") || "DEBUG".equals(k) || "verboseLogs".equals(k)) continue;
            String v = cfg.optString(k, "");
            if (!v.isEmpty()) sb.append(k).append('=').append(v).append('\n');
        }
        String[] flagKeys = { "spoofBuild", "spoofProps", "spoofVendingFinger", "spoofVendingIdentity", "spoofProvider" };
        String[] flagDefs = { "1", "1", "1", "1", "0" };
        for (int i = 0; i < flagKeys.length; i++) {
            String fk = flagKeys[i];
            String v = null;
            if (!preserveFlags && cfg.has(fk)) {
                v = flagOn(cfg.optString(fk, ""), "1".equals(flagDefs[i])) ? "1" : "0";
            } else if (!preserveFlags && "spoofVendingFinger".equals(fk) && cfg.has("spoofVendingBuild")) {
                v = flagOn(cfg.optString("spoofVendingBuild", ""), true) ? "1" : "0";
            } else if (curPifFlags.containsKey(fk)) {
                v = curPifFlags.get(fk);
            } else {
                v = flagDefs[i];
            }
            sb.append(fk).append('=').append(v).append('\n');
        }
        return sb.toString();
    }

    private void confirmDeletePif() {
        if (!hasPif) {
            a.toast("No pif.prop loaded (already using stock build fingerprint)");
            return;
        }
        a.showGlass(new AlertDialog.Builder(a)
                .setTitle("Delete pif.prop?")
                .setMessage("This configuration file will be permanently removed and the device will revert to stock build fingerprint and properties. Your keybox is not affected.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    a.toast("Deleting pif.prop...");
                    runCmd("rm -f " + ST + "/pif.prop && sh " + OPS + " set pif_deleted 1 && sh " + OPS + " recycle",
                            "Deleted pif.prop (reverted to stock fingerprint)");
                }));
    }

    private void confirmReset() {
        a.showGlass(new AlertDialog.Builder(a)
                .setTitle("Reset defaults?")
                .setMessage("Restores default keybox, PIF fingerprint, targets, and matcher settings.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> runOp("Resetting...", "reset", "Defaults restored")));
    }
}
