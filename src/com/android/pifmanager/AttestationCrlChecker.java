package com.android.pifmanager;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;

/**
 * Fetches Google's live Android Key Attestation Certificate Revocation List (CRL)
 * from https://android.googleapis.com/attestation/status and checks certificate serials.
 */
public final class AttestationCrlChecker {
    private static final String CRL_URL = "https://android.googleapis.com/attestation/status";

    public static final class CheckResult {
        public final boolean ok;
        public final String error;
        public final int totalCrlEntries;
        public final Map<String, String> serialStatuses;
        public final boolean anyRevoked;

        CheckResult(boolean ok, String error, int totalCrlEntries,
                Map<String, String> serialStatuses, boolean anyRevoked) {
            this.ok = ok;
            this.error = error;
            this.totalCrlEntries = totalCrlEntries;
            this.serialStatuses = serialStatuses;
            this.anyRevoked = anyRevoked;
        }
    }

    private AttestationCrlChecker() {
    }

    public static CheckResult checkSerials(List<String> serialsHex) {
        HttpsURLConnection conn = null;
        try {
            conn = (HttpsURLConnection) new URL(CRL_URL).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(10_000);
            conn.setRequestProperty("Cache-Control", "no-cache");
            conn.setRequestProperty("User-Agent", "Android-Attestation-Checker/1.0");

            int code = conn.getResponseCode();
            if (code != 200) {
                return new CheckResult(false, "HTTP " + code, 0,
                        new LinkedHashMap<>(), false);
            }

            StringBuilder body = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    body.append(line).append('\n');
                }
            }

            JSONObject root = new JSONObject(body.toString());
            JSONObject entries = root.optJSONObject("entries");
            int count = entries != null ? entries.length() : 0;

            Map<String, String> map = new LinkedHashMap<>();
            boolean anyRevoked = false;
            if (serialsHex != null) {
                for (String raw : serialsHex) {
                    String norm = normalizeSerial(raw);
                    if (norm.isEmpty()) continue;
                    JSONObject entry = entries != null ? entries.optJSONObject(norm) : null;
                    if (entry == null && entries != null) {
                        entry = entries.optJSONObject(norm.toUpperCase(Locale.ROOT));
                    }
                    if (entry != null) {
                        String st = entry.optString("status", "REVOKED");
                        String reason = entry.optString("reason", "");
                        String label = reason.isEmpty() ? st : (st + " (" + reason + ")");
                        map.put(norm, label);
                        if (!"UNREVOKED".equalsIgnoreCase(st)) {
                            anyRevoked = true;
                        }
                    } else {
                        map.put(norm, "UNREVOKED");
                    }
                }
            }
            return new CheckResult(true, "", count, map, anyRevoked);
        } catch (Throwable t) {
            return new CheckResult(false, String.valueOf(t.getMessage()), 0,
                    new LinkedHashMap<>(), false);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String normalizeSerial(String hex) {
        if (hex == null) return "";
        String s = hex.trim().toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < s.length() - 1 && s.charAt(i) == '0') {
            i++;
        }
        return s.substring(i);
    }
}
