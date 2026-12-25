package com.android.nishtools;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads a keybox file and checks it against Google's public revocation list and root certificates. Both lists are
 * downloaded and compared here: nothing about the keybox leaves the phone. Ported from Project Infinity X's Settings.
 */
final class KeyboxInspector {
    static final long DAY = 86_400_000L;
    private static final String TAG = "KeyboxInspector";
    /** Google's hardware attestation roots, for when the published list cannot be reached. */
    private static final Set<String> KNOWN_ROOTS = Set.of(
            "1EF1A04B8BA58AB94589AC498C8982A783F24EA7307E0159A0C3A73B377D87CC",
            "CEDB1CB6DC896AE5EC797348BCE9286753C2B38EE71CE0FBE34A9A1248800DFC",
            "6D9DB4CE6C5C0B293166D08986E05774A8776CEB525D9E4329520DE12BA4BCC0");

    private KeyboxInspector() {
    }

    enum Status {
        VALID, EXPIRING_SOON, REVOKED, SUSPENDED, EXPIRED, CHAIN_INVALID, UNTRUSTED_ROOT, UNVERIFIED;

        boolean bad() {
            return this != VALID && this != UNVERIFIED;
        }
    }

    static final class Report {
        final Status status;
        final String reason;
        final long at;

        Report(Status status, String reason, long at) {
            this.status = status;
            this.reason = reason;
            this.at = at;
        }
    }

    /** One key of the keybox: its algorithm and certificate chain, leaf first. */
    static final class Key {
        final String algorithm;
        final List<X509Certificate> chain;

        Key(String algorithm, List<X509Certificate> chain) {
            this.algorithm = algorithm;
            this.chain = chain;
        }
    }

    /** The keybox XML from its stored form (Base64, or the XML itself: the engine takes both); null when neither. */
    static String decode(String stored) {
        String s = stored == null ? "" : stored.replace("\uFEFF", "").trim();
        if (s.isEmpty() || s.startsWith("<")) return s.isEmpty() ? null : s;
        try {
            s = new String(Base64.decode(s, Base64.DEFAULT), StandardCharsets.UTF_8).replace("\uFEFF", "").trim();
            return s.startsWith("<") ? s : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static String encode(String xml) {
        return Base64.encodeToString(xml.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    /** Why a file cannot be used as a keybox, or null when it can. */
    static String problem(String xml) {
        if (!xml.contains("<Key algorithm=\"ecdsa\">") && !xml.contains("<Key algorithm=\"rsa\">")) {
            return "no ECDSA or RSA key block";
        }
        if (!xml.contains("<serial>") && !xml.contains("DeviceID")) return "no serial or DeviceID";
        try {
            List<Key> keys = keys(xml);
            if (keys.isEmpty()) return "no complete key (private key + certificate)";
            for (Key k : keys) if (!k.chain.isEmpty()) return null;
            return "certificates could not be parsed";
        } catch (XmlPullParserException | IOException e) {
            return "not a well-formed keybox XML";
        }
    }

    /** Every key that has both a private key and certificates. Certificates that do not parse are left out. */
    static List<Key> keys(String xml) throws XmlPullParserException, IOException {
        List<Key> keys = new ArrayList<>();
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new StringReader(xml.replaceAll("(?s)<!--.*?-->", "")));
        String algorithm = null;
        List<String> pems = new ArrayList<>();
        boolean hasPrivate = false;
        StringBuilder text = new StringBuilder();
        for (int e = p.getEventType(); e != XmlPullParser.END_DOCUMENT; e = p.next()) {
            if (e == XmlPullParser.START_TAG) {
                text.setLength(0);
                if (p.getName().equals("Key")) {
                    algorithm = p.getAttributeValue(null, "algorithm");
                    pems.clear();
                    hasPrivate = false;
                }
            } else if (e == XmlPullParser.TEXT) {
                text.append(p.getText());
            } else if (e == XmlPullParser.END_TAG && algorithm != null) {
                String value = text.toString().trim();
                text.setLength(0);
                if (p.getName().equals("PrivateKey")) {
                    hasPrivate = !value.isEmpty();
                } else if (p.getName().equals("Certificate") && !value.isEmpty()) {
                    pems.add(value);
                } else if (p.getName().equals("Key")) {
                    if (hasPrivate && !pems.isEmpty()) keys.add(new Key(nameOf(algorithm), certificates(pems)));
                    algorithm = null;
                }
            } else if (e == XmlPullParser.END_TAG && p.getDepth() == 1) {
                break; // the document is over: stray text after it does not matter
            }
        }
        return keys;
    }

    private static String nameOf(String algorithm) {
        String s = algorithm.toUpperCase(Locale.ROOT);
        return s.equals("EC") ? "ECDSA" : s;
    }

    private static List<X509Certificate> certificates(List<String> pems) {
        List<X509Certificate> chain = new ArrayList<>();
        for (String pem : pems) {
            try {
                byte[] der = Base64.decode(pem.replaceAll("-----(BEGIN|END) [^-]+-----|\\s", ""), Base64.DEFAULT);
                chain.add((X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(der)));
            } catch (CertificateException | IllegalArgumentException e) {
                Log.w(TAG, "skipping a certificate that does not parse");
            }
        }
        return chain;
    }

    /** When the first of the leaf certificates runs out; -1 without any. */
    static long firstExpiry(List<Key> keys) {
        long first = -1;
        for (Key k : keys) {
            if (k.chain.isEmpty()) continue;
            long t = k.chain.get(0).getNotAfter().getTime();
            first = first < 0 ? t : Math.min(first, t);
        }
        return first;
    }

    /** The full check: revocation, expiry, then each chain up to a Google root. Blocks on the network. */
    static Report inspect(Context c, String xml) {
        long now = System.currentTimeMillis();
        List<Key> keys = new ArrayList<>();
        try {
            for (Key k : keys(xml)) if (!k.chain.isEmpty()) keys.add(k);
        } catch (XmlPullParserException | IOException e) {
            // reported just below: nothing usable in it
        }
        if (keys.isEmpty()) return new Report(Status.CHAIN_INVALID, "NO_CERTIFICATES", now);

        SharedPreferences prefs = prefs(c);
        Set<String> serials = new LinkedHashSet<>(); // Google lists some in hex, some in decimal
        for (Key k : keys) {
            for (X509Certificate x : k.chain) {
                serials.add(x.getSerialNumber().toString(16));
                serials.add(x.getSerialNumber().toString());
            }
        }
        JSONObject listed = revocations();
        if (listed == null) {
            Status known = rememberedAs(prefs, serials, now);
            if (known != null) return new Report(known, "CACHED_OFFLINE", now);
        } else {
            for (String serial : serials) {
                JSONObject entry = listed.optJSONObject(serial);
                String status = entry == null ? "" : entry.optString("status").toUpperCase(Locale.ROOT);
                if (!status.equals("REVOKED") && !status.equals("SUSPENDED")) continue;
                remember(prefs, serials, serial + "|" + status + "|" + now);
                return new Report(Status.valueOf(status), entry.optString("reason").toUpperCase(Locale.ROOT), now);
            }
            remember(prefs, serials, null);
        }

        long expiry = firstExpiry(keys);
        if (expiry < now) return new Report(Status.EXPIRED, date(expiry), now);
        List<X509Certificate> roots = googleRoots(prefs, now);
        boolean rootUnknown = false;
        for (Key k : keys) {
            String broken = brokenAt(k.chain);
            if (broken != null) return new Report(Status.CHAIN_INVALID, broken, now);
            X509Certificate root = k.chain.get(k.chain.size() - 1);
            if (roots.isEmpty()) {
                rootUnknown |= !KNOWN_ROOTS.contains(sha256(encoded(root)));
            } else if (roots.stream().noneMatch(r -> r.getPublicKey().equals(root.getPublicKey()))) {
                return new Report(Status.UNTRUSTED_ROOT, "", now);
            }
        }
        if (expiry - now < 14 * DAY) return new Report(Status.EXPIRING_SOON, date(expiry), now);
        if (listed == null) return new Report(Status.UNVERIFIED, "OFFLINE", now);
        return rootUnknown ? new Report(Status.UNVERIFIED, "ROOTS_UNAVAILABLE", now) : new Report(Status.VALID, "", now);
    }

    /** Where a chain stops verifying, or null when every link holds and it ends in a self-signed root. */
    static String brokenAt(List<X509Certificate> chain) {
        if (chain.size() < 2) return "CHAIN_TOO_SHORT";
        for (int i = 0; i < chain.size(); i++) {
            boolean last = i == chain.size() - 1;
            try {
                chain.get(i).verify(chain.get(last ? i : i + 1).getPublicKey());
            } catch (GeneralSecurityException | RuntimeException e) {
                return last ? "ROOT_NOT_SELF_SIGNED" : "BAD_SIGNATURE_AT_" + i;
            }
        }
        return null;
    }

    private static JSONObject revocations() {
        String json = get("https://android.googleapis.com/attestation/status?encrypted=0&");
        try {
            return json == null ? null : new JSONObject(json).optJSONObject("entries");
        } catch (JSONException e) {
            return null;
        }
    }

    /** Google's published roots, kept for 30 days; the last good copy when they cannot be fetched. */
    private static List<X509Certificate> googleRoots(SharedPreferences prefs, long now) {
        String kept = prefs.getString("roots_json", null);
        long at = prefs.getLong("roots_cached_at", 0);
        if (kept != null && at <= now && now - at <= 30 * DAY && !roots(kept).isEmpty()) return roots(kept);
        String json = get("https://android.googleapis.com/attestation/root?");
        if (json == null || roots(json).isEmpty()) return roots(kept);
        prefs.edit().putString("roots_json", json).putLong("roots_cached_at", now).apply();
        return roots(json);
    }

    private static List<X509Certificate> roots(String json) {
        if (json == null) return Collections.emptyList();
        try {
            JSONArray list = new JSONArray(json);
            List<String> pems = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) pems.add(list.optString(i));
            return certificates(pems);
        } catch (JSONException e) {
            return Collections.emptyList();
        }
    }

    /** Past any cache, so a fresh revocation shows up at once. Null when it cannot be fetched. */
    private static String get(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url + "_=" + System.nanoTime()).openConnection();
            c.setConnectTimeout(10_000);
            c.setReadTimeout(15_000);
            c.setUseCaches(false);
            c.setRequestProperty("Cache-Control", "no-cache");
            try (InputStream in = c.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) { // a blocked network can also surface as a SecurityException
            Log.w(TAG, "could not fetch " + url, e);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---- What is remembered between visits: the last report per keybox, and serials seen revoked ----

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("spoofing_keybox_state", Context.MODE_PRIVATE);
    }

    static Report load(Context c, String xml) {
        SharedPreferences p = prefs(c);
        if (!hash(xml).equals(p.getString("report_hash", null))) return null;
        return new Report(Status.valueOf(p.getString("report_status", Status.UNVERIFIED.name())),
                p.getString("report_reason", ""), p.getLong("report_checked_at", 0));
    }

    static void save(Context c, String xml, Report r) {
        prefs(c).edit().putString("report_hash", hash(xml)).putString("report_status", r.status.name())
                .putString("report_reason", r.reason).putLong("report_checked_at", r.at).apply();
    }

    static void forget(Context c) {
        prefs(c).edit().remove("report_hash").remove("report_status").remove("report_reason")
                .remove("report_checked_at").apply();
    }

    /** Replaces what is remembered about these serials with one entry (serial|status|time), or with nothing. */
    private static void remember(SharedPreferences p, Set<String> serials, String entry) {
        Set<String> kept = new HashSet<>(p.getStringSet("bad_serials", Collections.emptySet()));
        kept.removeIf(e -> serials.contains(e.split("\\|")[0]));
        if (entry != null) kept.add(entry);
        p.edit().putStringSet("bad_serials", kept).apply();
    }

    /** A bad status seen in the last week: being offline does not make a revoked keybox look fine. */
    private static Status rememberedAs(SharedPreferences p, Set<String> serials, long now) {
        for (String e : p.getStringSet("bad_serials", Collections.emptySet())) {
            String[] f = e.split("\\|");
            if (serials.contains(f[0]) && now - Long.parseLong(f[2]) <= 7 * DAY) return Status.valueOf(f[1]);
        }
        return null;
    }

    static String date(long time) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(time));
    }

    private static String hash(String xml) {
        return sha256(xml.trim().getBytes(StandardCharsets.UTF_8)).substring(0, 24);
    }

    private static byte[] encoded(X509Certificate x) {
        try {
            return x.getEncoded();
        } catch (CertificateException e) {
            throw new IllegalStateException(e); // it was parsed from this very encoding
        }
    }

    private static String sha256(byte[] data) {
        try {
            StringBuilder s = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) s.append(String.format("%02X", b));
            return s.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e); // every Android has SHA-256
        }
    }
}
