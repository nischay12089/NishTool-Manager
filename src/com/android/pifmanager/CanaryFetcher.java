package com.android.pifmanager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rootless Java port of KOWX712/PlayIntegrityFix autopif.sh.
 * Fetches the latest Pixel Canary fingerprint and security patch level from Google endpoints.
 */
public final class CanaryFetcher {
    public static final class DeviceInfo {
        public final String model;
        public final String product;

        DeviceInfo(String model, String product) {
            this.model = model;
            this.product = product;
        }

        @Override
        public String toString() {
            return model + " (" + product + ")";
        }
    }

    private CanaryFetcher() {
    }

    public static List<DeviceInfo> fetchAvailableDevices() throws Exception {
        String versionsHtml = httpGet("https://developer.android.com/about/versions", null);
        String latestBetaPath = extractLatestBetaPath(versionsHtml);
        if (latestBetaPath == null) {
            throw new IllegalStateException("Could not find latest Pixel Beta/Canary page");
        }
        String latestHtml = httpGet("https://developer.android.com" + latestBetaPath, null);

        String fiUrl = findFirstGroup(latestHtml, "href=\"([^\"]*download[^\"]*)\"");
        String otaUrl = findFirstGroup(latestHtml, "href=\"([^\"]*download-ota[^\"]*)\"");

        List<DeviceInfo> fiList = fiUrl != null
                ? parseDeviceTable(httpGet("https://developer.android.com" + fiUrl, null))
                : new ArrayList<>();
        List<DeviceInfo> otaList = otaUrl != null
                ? parseDeviceTable(httpGet("https://developer.android.com" + otaUrl, null))
                : new ArrayList<>();

        List<DeviceInfo> chosen = otaList.size() > fiList.size() ? otaList : fiList;
        if (chosen.isEmpty()) {
            chosen.add(new DeviceInfo("Pixel 6a", "bluejay_beta"));
        }
        return chosen;
    }

    public static String fetchCanaryProp(DeviceInfo selectedDevice, String existingPropText)
            throws Exception {
        DeviceInfo target = selectedDevice;
        if (target == null) {
            List<DeviceInfo> devices = fetchAvailableDevices();
            List<DeviceInfo> active = new ArrayList<>();
            for (DeviceInfo d : devices) {
                if (!"oriole_beta".equals(d.product) && !"raven_beta".equals(d.product)) {
                    active.add(d);
                }
            }
            List<DeviceInfo> pool = active.isEmpty() ? devices : active;
            target = pool.get(new Random().nextInt(pool.size()));
        }

        String device = target.product.replace("_beta", "");
        String flashHtml = httpGet("https://flash.android.com", null);
        String flashKey = findFirstGroup(
                flashHtml, "<body\\s+data-client-config=\"[^;]*;([^&;\"]+)");
        if (flashKey == null || flashKey.isEmpty()) {
            throw new IllegalStateException("Failed to extract FlashStation API key");
        }

        String stationUrl = "https://content-flashstation-pa.googleapis.com/v1/builds?product="
                + target.product + "&key=" + flashKey;
        String stationJson = httpGet(stationUrl, "https://flash.android.com");

        JSONObject root = new JSONObject(stationJson);
        JSONArray builds = root.optJSONArray("flashstationBuild");
        JSONObject canaryEntry = null;
        String bestPreviewId = "";
        if (builds != null) {
            for (int i = 0; i < builds.length(); i++) {
                JSONObject entry = builds.optJSONObject(i);
                if (entry == null) {
                    continue;
                }
                JSONObject previewMeta = entry.optJSONObject("previewMetadata");
                if (previewMeta != null && previewMeta.optBoolean("canary", false)) {
                    String previewId = previewMeta.optString("id", "");
                    if (canaryEntry == null || previewId.compareTo(bestPreviewId) >= 0) {
                        canaryEntry = entry;
                        bestPreviewId = previewId;
                    }
                }
            }
        }
        if (canaryEntry == null) {
            throw new IllegalStateException("No canary build found for " + target.product);
        }

        String id = canaryEntry.optString("releaseCandidateName", "").trim();
        String incremental = canaryEntry.optString("buildId", "").trim();
        String canaryRawId = bestPreviewId.startsWith("canary-")
                ? bestPreviewId.substring("canary-".length())
                : "";

        if (id.isEmpty() || incremental.isEmpty()) {
            throw new IllegalStateException("Failed to parse Canary ID / buildId");
        }

        String fingerprint = "google/" + target.product + "/" + device + ":CANARY/"
                + id + "/" + incremental + ":user/release-keys";

        String canaryYm = "";
        if (canaryRawId.length() >= 6) {
            canaryYm = canaryRawId.substring(0, 4) + "-" + canaryRawId.substring(4, 6);
        }
        String securityPatch = "";
        if (!canaryYm.isEmpty()) {
            try {
                String bulletinHtml = httpGet(
                        "https://source.android.com/docs/security/bulletin/pixel", null);
                securityPatch = findFirstGroup(
                        bulletinHtml, "<td[^>]*>\\s*(" + Pattern.quote(canaryYm) + "-\\d{2})\\s*</td>");
            } catch (Throwable ignored) {
            }
            if (securityPatch == null || securityPatch.isEmpty()) {
                securityPatch = canaryYm + "-05";
            }
        } else {
            securityPatch = "2026-11-05";
        }

        int initialSdk = mapDeviceInitialSdk(device);
        Map<String, String> existing = parseExistingOptions(existingPropText);

        StringBuilder out = new StringBuilder();
        out.append("FINGERPRINT=").append(fingerprint).append('\n');
        out.append("MANUFACTURER=Google\n");
        out.append("MODEL=").append(target.model).append('\n');
        out.append("SECURITY_PATCH=").append(securityPatch).append('\n');
        out.append("DEVICE_INITIAL_SDK_INT=").append(initialSdk).append('\n');
        for (Map.Entry<String, String> opt : existing.entrySet()) {
            out.append(opt.getKey()).append('=').append(opt.getValue()).append('\n');
        }
        return out.toString();
    }

    private static int mapDeviceInitialSdk(String device) {
        switch (device) {
            case "oriole":
            case "raven":
                return 31;
            case "bluejay":
                return 32;
            case "panther":
            case "cheetah":
            case "lynx":
            case "felix":
            case "tangorpro":
                return 33;
            case "shiba":
            case "husky":
            case "akita":
            case "tokay":
            case "caiman":
            case "komodo":
            case "comet":
                return 34;
            case "tegu":
            case "stallion":
                return 35;
            case "frankel":
            case "blazer":
            case "mustang":
            case "rango":
                return 36;
            default:
                return 37;
        }
    }

    private static Map<String, String> parseExistingOptions(String propText) {
        Map<String, String> opts = new LinkedHashMap<>();
        opts.put("spoofBuild", "true");
        opts.put("spoofProps", "true");
        opts.put("spoofProvider", "true");
        opts.put("spoofSignature", "false");
        opts.put("spoofKeybox", "true");
        opts.put("spoofVendingBuild", "true");
        opts.put("spoofVendingSdk", "false");
        opts.put("spoofPhotos", "true");
        opts.put("spoofPixelProps", "true");
        opts.put("spoofSnapchat", "false");
        opts.put("spoofTensorFeatures", "false");
        opts.put("spoofGameProps", "true");
        opts.put("spoofAdvanced", "true");
        opts.put("pixelPropsModel", "kodiak");
        opts.put("DEBUG", "false");

        if (propText == null) {
            return opts;
        }
        for (String raw : propText.split("\\r?\\n")) {
            int c = raw.indexOf('#');
            String line = (c >= 0 ? raw.substring(0, c) : raw).trim();
            int eq = line.indexOf('=');
            if (eq > 0) {
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if (opts.containsKey(k) || "pixelPropsTargets".equals(k)
                        || "tensorTargets".equals(k)
                        || "persist.sys.nischaydebug".equals(k)) {
                    opts.put(k, v);
                }
            }
        }
        return opts;
    }

    private static String extractLatestBetaPath(String html) {
        Matcher preview = Pattern.compile(
                "data-icon=\"preview\"[\\s\\S]{0,600}?href=\"(/about/versions/[^\"]*\\d)\"")
                .matcher(html);
        if (preview.find()) {
            return preview.group(1);
        }
        Matcher fallback = Pattern.compile("href=\"(/about/versions/\\d{2})\"").matcher(html);
        int bestVer = -1;
        String bestPath = null;
        while (fallback.find()) {
            String path = fallback.group(1);
            try {
                int ver = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
                if (ver > bestVer) {
                    bestVer = ver;
                    bestPath = path;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return bestPath;
    }

    private static List<DeviceInfo> parseDeviceTable(String html) {
        List<DeviceInfo> list = new ArrayList<>();
        Matcher m = Pattern.compile("<tr\\s+id=\"([^\"]+)\"[^>]*>\\s*<td>([^<]+)</td>")
                .matcher(html);
        while (m.find()) {
            String codename = m.group(1).trim();
            String model = m.group(2).trim();
            if (!codename.isEmpty() && !model.isEmpty()) {
                list.add(new DeviceInfo(model, codename + "_beta"));
            }
        }
        return list;
    }

    private static String findFirstGroup(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String httpGet(String urlStr, String referer) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android)");
        if (referer != null) {
            conn.setRequestProperty("Referer", referer);
        }
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + " for " + urlStr);
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            conn.disconnect();
        }
        return sb.toString();
    }
}
