package com.android.nishtools;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds a Pixel fingerprint from Google's public pages: the beta OTA downloads, or the Flash Tool's Canary builds.
 * Ported from Project Infinity X's Settings app. Everything here blocks on the network.
 */
public final class PifFetcher {
    private static final String DEV = "https://developer.android.com";
    private static final String FLASH = "https://flash.android.com";
    private static final Pattern VERSION = Pattern.compile("(?:" + DEV + ")?/about/versions/(\\d+)");
    private static final Pattern BETA_OTA = Pattern.compile(
            "href=\"(https://dl\\.google\\.com/[^\"]*ota/([^/\"]+)_beta[^\"]*?)\"");
    private static final Pattern DEVICE_ROW = Pattern.compile("<tr id=\"([^\"]+)\">\\s*<td[^>]*>([^<]+)</td>");
    private static final Pattern API_KEY = Pattern.compile("AIza[0-9A-Za-z_-]{35}");

    /** Codename, name, launch SDK. */
    private static final String[][] PIXELS = {
            { "oriole", "Pixel 6", "31" }, { "raven", "Pixel 6 Pro", "31" }, { "bluejay", "Pixel 6a", "32" },
            { "panther", "Pixel 7", "33" }, { "cheetah", "Pixel 7 Pro", "33" }, { "lynx", "Pixel 7a", "33" },
            { "tangorpro", "Pixel Tablet", "33" }, { "felix", "Pixel Fold", "33" }, { "shiba", "Pixel 8", "34" },
            { "husky", "Pixel 8 Pro", "34" }, { "akita", "Pixel 8a", "34" }, { "tokay", "Pixel 9", "34" },
            { "caiman", "Pixel 9 Pro", "34" }, { "komodo", "Pixel 9 Pro XL", "34" },
            { "comet", "Pixel 9 Pro Fold", "34" }, { "tegu", "Pixel 9a", "35" }, { "frankel", "Pixel 10", "36" },
            { "blazer", "Pixel 10 Pro", "36" }, { "mustang", "Pixel 10 Pro XL", "36" },
            { "rango", "Pixel 10 Pro Fold", "36" }, { "stallion", "Pixel 10a", "36" }, { "cubs", "Pixel 11", "37" },
            { "grizzly", "Pixel 11 Pro", "37" }, { "kodiak", "Pixel 11 Pro XL", "37" },
            { "yogi", "Pixel 11 Pro Fold", "37" }, { "formosan", "Pixel 11a", "37" },
    };

    private static final String[] FP_KEYS = {
            "BRAND", "PRODUCT", "DEVICE", "RELEASE", "ID", "INCREMENTAL", "TYPE", "TAGS"
    };

    static Map<String, String> fingerprintFields(String fingerprint) {
        String[] parts = fingerprint.trim().split("[/:]");
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(parts.length, FP_KEYS.length); i++) {
            if (!parts[i].isEmpty()) m.put(FP_KEYS[i], parts[i]);
        }
        return m;
    }

    private PifFetcher() {
    }

    static final class Device {
        final String codename;
        final String model;
        private final String ota; // null for Canary, which has no OTA page

        Device(String codename, String model, String ota) {
            this.codename = codename;
            this.model = model;
            this.ota = ota;
        }
    }

    static final class Devices {
        final List<Device> list;
        private final String apiKey; // the Flash Tool's own, from its page; Canary only

        Devices(List<Device> list, String apiKey) {
            this.list = list;
            this.apiKey = apiKey;
        }
    }

    static String initialSdk(String codename) {
        for (String[] p : PIXELS) if (p[0].equals(codename)) return p[2];
        return "32";
    }

    private static String modelOf(String codename) {
        for (String[] p : PIXELS) if (p[0].equals(codename)) return p[1];
        return codename;
    }

    private static final String JSON_PREFIX = "PIFJSON:";

    /** The devices the newest release that has any is offered for. Empty when no page lists one. */
    static Devices devices(boolean canary) throws IOException {
        List<Device> found = Collections.emptyList();
        for (int version : versions()) {
            try {
                found = canary ? canaryDevices(version) : betaDevices(version);
                if (!found.isEmpty()) break;
            } catch (IOException e) {
                // the page for this version does not exist (yet): try the one before it
            }
        }
        return new Devices(found, canary && !found.isEmpty() ? flashApiKey() : null);
    }

    /** Tries direct HTTPS first; falls back to running PifFetcher via nishd if INTERNET is denied. */
    static Devices devices(boolean canary, String apkPath) throws IOException {
        try {
            return devices(canary);
        } catch (IOException | SecurityException orig) {
            if (apkPath == null || apkPath.isEmpty()) throw orig;
            return devicesViaBridge(canary, apkPath, orig);
        }
    }

    private static Devices devicesViaBridge(boolean canary, String apkPath, Exception orig) throws IOException {
        String cmd = "CLASSPATH=" + BridgeClient.shQuote(apkPath)
                + " /system/bin/app_process64 /system/bin com.android.nishtools.PifFetcher --devices "
                + (canary ? "canary" : "beta");
        BridgeClient.Result r = BridgeClient.exec(cmd);
        String line = extractJsonLine(r.stdout);
        if (!r.ok() || line == null) {
            String err = firstErr(r.stderr, r.stdout, orig.getMessage());
            throw new IOException(err);
        }
        try {
            JSONObject root = new JSONObject(line);
            String apiKey = root.isNull("apiKey") ? null : root.optString("apiKey", null);
            JSONArray arr = root.optJSONArray("devices");
            List<Device> list = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String ota = o.isNull("ota") ? null : o.optString("ota", null);
                    list.add(new Device(o.getString("codename"), o.getString("model"), ota));
                }
            }
            return new Devices(list, apiKey);
        } catch (JSONException e) {
            throw new IOException("Bad bridge JSON: " + e.getMessage(), e);
        }
    }

    /** Known Android versions, newest first, starting one ahead: a new beta's pages go up before the index does. */
    private static Set<Integer> versions() throws IOException {
        TreeSet<Integer> v = new TreeSet<>(Collections.reverseOrder());
        for (Matcher m = VERSION.matcher(get(DEV + "/about/versions")); m.find(); ) v.add(Integer.parseInt(m.group(1)));
        if (!v.isEmpty()) v.add(v.first() + 1);
        return v;
    }

    private static List<Device> betaDevices(int version) throws IOException {
        Map<String, Device> found = new LinkedHashMap<>();
        Matcher m = BETA_OTA.matcher(get(DEV + "/about/versions/" + version + "/download-ota"));
        while (m.find()) found.putIfAbsent(m.group(2), new Device(m.group(2), modelOf(m.group(2)), m.group(1)));
        return new ArrayList<>(found.values());
    }

    /** Canary covers the devices listed for the newest quarterly release: the longest table among its pages. */
    private static List<Device> canaryDevices(int version) throws IOException {
        Matcher m = Pattern.compile("href=\"(/about/versions/" + version + "(?:/qpr(\\d+))?/download(?:-ota)?)\"")
                .matcher(get(DEV + "/about/versions/" + version));
        int newest = 0;
        Set<String> pages = new LinkedHashSet<>();
        while (m.find()) {
            int qpr = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (qpr > newest) pages.clear();
            newest = Math.max(newest, qpr);
            if (qpr == newest) pages.add(m.group(1));
        }
        List<Device> longest = new ArrayList<>();
        for (String page : pages) {
            try {
                Map<String, Device> table = new LinkedHashMap<>();
                for (Matcher r = DEVICE_ROW.matcher(get(DEV + page)); r.find(); ) {
                    String name = r.group(2).trim();
                    table.putIfAbsent(r.group(1),
                            new Device(r.group(1), name.isEmpty() ? modelOf(r.group(1)) : name, null));
                }
                if (table.size() > longest.size()) longest = new ArrayList<>(table.values());
            } catch (IOException e) {
                // one of the two download pages is enough
            }
        }
        return longest;
    }

    private static String flashApiKey() throws IOException {
        Matcher m = API_KEY.matcher(get(FLASH));
        if (!m.find()) throw new IOException("Failed to extract Flash Tool API key");
        return m.group();
    }

    /** The config for one device from the list. */
    static JSONObject config(Device d, Devices from) throws IOException, JSONException {
        return d.ota != null ? betaConfig(d) : canaryConfig(d, from.apiKey);
    }

    /** Tries direct HTTPS first; falls back to running PifFetcher via nishd if INTERNET is denied. */
    static JSONObject config(Device d, Devices from, String apkPath) throws IOException, JSONException {
        try {
            return config(d, from);
        } catch (IOException | SecurityException orig) {
            if (apkPath == null || apkPath.isEmpty()) throw orig;
            return configViaBridge(d, from, apkPath, orig);
        }
    }

    private static JSONObject configViaBridge(Device d, Devices from, String apkPath, Exception orig)
            throws IOException, JSONException {
        String cmd = "CLASSPATH=" + BridgeClient.shQuote(apkPath)
                + " /system/bin/app_process64 /system/bin com.android.nishtools.PifFetcher --config "
                + BridgeClient.shQuote(d.codename) + " "
                + BridgeClient.shQuote(d.model) + " "
                + BridgeClient.shQuote(d.ota == null ? "" : d.ota) + " "
                + BridgeClient.shQuote(from.apiKey == null ? "" : from.apiKey);
        BridgeClient.Result r = BridgeClient.exec(cmd);
        String line = extractJsonLine(r.stdout);
        if (!r.ok() || line == null) {
            String err = firstErr(r.stderr, r.stdout, orig.getMessage());
            throw new IOException(err);
        }
        return new JSONObject(line);
    }

    private static String extractJsonLine(String stdout) {
        if (stdout == null) return null;
        String found = null;
        for (String raw : stdout.split("\n")) {
            String s = raw.trim();
            if (s.startsWith(JSON_PREFIX)) {
                found = s.substring(JSON_PREFIX.length());
            }
        }
        return found;
    }

    private static String firstErr(String stderr, String stdout, String fallback) {
        if (stderr != null && !stderr.trim().isEmpty()) return stderr.trim();
        if (stdout != null && !stdout.trim().isEmpty()) return stdout.trim();
        return fallback != null && !fallback.isEmpty() ? fallback : "network fetch failed";
    }

    /** CLI entry point invoked via app_process64 under nishd when the app lacks INTERNET grant. */
    public static void main(String[] args) {
        try {
            if (args.length >= 2 && "--devices".equals(args[0])) {
                boolean canary = "canary".equals(args[1]);
                Devices res = devices(canary);
                JSONObject root = new JSONObject();
                root.put("apiKey", res.apiKey == null ? JSONObject.NULL : res.apiKey);
                JSONArray arr = new JSONArray();
                for (Device d : res.list) {
                    JSONObject o = new JSONObject();
                    o.put("codename", d.codename);
                    o.put("model", d.model);
                    o.put("ota", d.ota == null ? JSONObject.NULL : d.ota);
                    arr.put(o);
                }
                root.put("devices", arr);
                System.out.println(JSON_PREFIX + root.toString());
                System.exit(0);
            } else if (args.length >= 5 && "--config".equals(args[0])) {
                String codename = args[1];
                String model = args[2];
                String ota = args[3].isEmpty() ? null : args[3];
                String apiKey = args[4].isEmpty() ? null : args[4];
                Device d = new Device(codename, model, ota);
                Devices from = new Devices(Collections.singletonList(d), apiKey);
                JSONObject cfg = config(d, from);
                System.out.println(JSON_PREFIX + cfg.toString());
                System.exit(0);
            } else {
                System.err.println("usage: PifFetcher --devices <beta|canary> | --config <codename> <model> <ota> <apiKey>");
                System.exit(2);
            }
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.err.println(msg != null && !msg.isEmpty() ? msg : t.toString());
            System.exit(1);
        }
    }

    private static JSONObject betaConfig(Device d) throws IOException, JSONException {
        // the OTA's metadata is the zip's first, uncompressed entry, so its first 4 KB hold both values
        String head = get(d.ota, 4096, null);
        String fingerprint = find("post-build=(.*)", head, "Could not extract fingerprint");
        String patch = find("security-patch-level=(.*)", head, "Could not extract security patch");
        Map<String, String> parts = fingerprintFields(fingerprint);
        return config(d, fingerprint, parts.get("RELEASE"), parts.get("ID"), patch);
    }

    private static JSONObject canaryConfig(Device d, String apiKey) throws IOException, JSONException {
        JSONArray builds = new JSONObject(get("https://content-flashstation-pa.googleapis.com/v1/builds?product="
                + d.codename + "_beta&key=" + apiKey, Integer.MAX_VALUE, apiKey)).optJSONArray("flashstationBuild");
        if (builds == null) throw new IOException("No flashstationBuild array in Flash Tool response");
        for (int i = builds.length() - 1; i >= 0; i--) { // newest last
            JSONObject b = builds.optJSONObject(i);
            JSONObject meta = b == null ? null : b.optJSONObject("previewMetadata");
            if (meta == null || !meta.optBoolean("canary")) continue;
            String id = b.optString("releaseCandidateName");
            String incremental = b.optString("buildId");
            if (id.isEmpty() || incremental.isEmpty()) continue;
            Matcher month = Pattern.compile("canary-(\\d{4})(\\d{2})").matcher(meta.optString("id"));
            if (!month.find()) throw new IOException("Failed to derive canary month id");
            String fingerprint = "google/" + d.codename + "_beta/" + d.codename + ":CANARY/" + id + "/" + incremental
                    + ":user/release-keys";
            return config(d, fingerprint, "CANARY", id, patchFor(month.group(1) + "-" + month.group(2)));
        }
        throw new IOException("No canary build found for " + d.model);
    }

    /** The month's patch level from the Pixel bulletin, or the usual 5th when it is not published yet. */
    private static String patchFor(String month) {
        try {
            Matcher m = Pattern.compile("<td>(" + month + "-\\d{2})</td>")
                    .matcher(get("https://source.android.com/docs/security/bulletin/pixel"));
            if (m.find()) return m.group(1);
        } catch (IOException e) {
            // fall through to the estimate
        }
        return month + "-05";
    }

    private static JSONObject config(Device d, String fingerprint, String release, String id, String patch)
            throws JSONException {
        return new JSONObject().put("TYPE", "user").put("TAGS", "release-keys").put("ID", id).put("BRAND", "google")
                .put("DEVICE", d.codename).put("FINGERPRINT", fingerprint).put("MANUFACTURER", "Google")
                .put("MODEL", d.model).put("PRODUCT", d.codename + "_beta").put("RELEASE", release)
                .put("SECURITY_PATCH", patch).put("DEVICE_INITIAL_SDK_INT", initialSdk(d.codename));
    }

    private static String find(String regex, String text, String error) throws IOException {
        Matcher m = Pattern.compile(regex).matcher(text);
        if (!m.find()) throw new IOException(error);
        return m.group(1).trim();
    }

    private static String get(String url) throws IOException {
        return get(url, Integer.MAX_VALUE, null);
    }

    private static String get(String url, int max, String flashKey) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(15_000);
        if (flashKey != null) { // the build list only answers requests shaped like the Flash Tool's own
            c.setRequestProperty("Referer", FLASH);
            c.setRequestProperty("X-Goog-Api-Key", flashKey);
        }
        try (InputStream in = c.getInputStream()) {
            // Latin-1 keeps the OTA's binary bytes harmless around the text; every value read here is ASCII
            return new String(in.readNBytes(max), max == Integer.MAX_VALUE
                    ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1);
        } finally {
            c.disconnect();
        }
    }
}
