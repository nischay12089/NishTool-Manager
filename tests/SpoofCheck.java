package com.android.nishtools;

import org.json.JSONObject;

import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Checks the Spoof tab's formats and rules on a real Android runtime: run tools/check_spoof.ps1 with a phone attached.
 * It only computes; no setting on the phone is read or changed.
 */
final class SpoofCheck {
    private static final String PRINT = "google/bluejay_beta/bluejay:CANARY/ZP11.261016.008/16754936:user/release-keys";
    // a made-up two-certificate chain, valid until 2126; its keys were thrown away
    private static final String LEAF = "MIIBbzCCARagAwIBAgICEJIwCgYIKoZIzj0EAwIwHjEcMBoGA1UEAwwTTmlzaFRvb2xzIHRlc3Qgcm9vdDAgFw0yNjEyMjUyMjUwNTRaGA8yMTI2MTIwMTIyNTA1NFowHjEcMBoGA1UEAwwTTmlzaFRvb2xzIHRlc3QgbGVhZjBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABCxc/Ke8GdSxg9F1gutMkeRZtJg+/LA44F/Ftqmza0iRtyJZ2mfqTWZpD/6/TObHTH984nLonaiO7pjGg2uCV7ujQjBAMB0GA1UdDgQWBBS/ZqiEC+XemDoLQj/K1RUye0TfgzAfBgNVHSMEGDAWgBSuwWgAjhyrPEjuAB4h57S9E+Vw+DAKBggqhkjOPQQDAgNHADBEAiBoJEoGa9FaySPNwx+26WLLxABZ4yx5+6Y9/DSn+Ku5fgIgWyYwIMjtIbSwKzKGEgF6KAzsAatv6LeqTRs46iIreNE=";
    private static final String ROOT = "MIIBkzCCATmgAwIBAgIUWLTgLqRXuk53aefUCBamUqLcJTswCgYIKoZIzj0EAwIwHjEcMBoGA1UEAwwTTmlzaFRvb2xzIHRlc3Qgcm9vdDAgFw0yNjEyMjUyMjUwNTNaGA8yMTI2MTIwMTIyNTA1M1owHjEcMBoGA1UEAwwTTmlzaFRvb2xzIHRlc3Qgcm9vdDBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABO0TpU7o7q/825quEx3HW5dHoq59fTHWpbPJC4eoTB7PmIqqQnPxeMwExUDEYV9tVnh1n8Grm+u8Ygrf1drA9uujUzBRMB0GA1UdDgQWBBSuwWgAjhyrPEjuAB4h57S9E+Vw+DAfBgNVHSMEGDAWgBSuwWgAjhyrPEjuAB4h57S9E+Vw+DAPBgNVHRMBAf8EBTADAQH/MAoGCCqGSM49BAMCA0gAMEUCIQDr9cLHcTiO+0UuY2qD2eVF8H1ZqyD0oUeu1uxwsun44AIgOMPuR/f+VncL+i6/LNL6sflDkLAaNcXPzHmujFdOcz8=";
    private static int failed;

    public static void main(String[] args) throws Exception {
        config();
        targets();
        patch();
        games();
        keybox();
        System.out.println(failed == 0 ? "all checks passed" : failed + " checks FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static void is(String what, Object expected, Object actual) {
        if (String.valueOf(expected).equals(String.valueOf(actual))) return;
        failed++;
        System.out.println("FAILED " + what + "\n  expected " + expected + "\n  got      " + actual);
    }

    private static void config() throws Exception {
        Map<String, String> c = Spoof.readConfig("\uFEFF# note\nMODEL = Pixel 6a # phone\n// x=1\nspoofBuild=true\r\nZ=1\n");
        is("key=value file", "{MODEL=Pixel 6a, spoofBuild=true, Z=1}", c);
        is("rows leave the options out", "[MODEL, Z]", Spoof.displayKeys(c));
        is("an XML file is no config", 0, Spoof.parseConfig("<?xml version=\"1.0\"?>\n<Key algorithm=\"rsa\">").length());
        is("broken JSON reads as nothing", "{}", Spoof.readConfig("{\"MODEL\":"));
        JSONObject o = new JSONObject();
        Spoof.setValue(o, "FINGERPRINT", PRINT);
        is("fingerprint fills its fields", "google bluejay_beta bluejay CANARY ZP11.261016.008 16754936 user release-keys 32",
                o.get("BRAND") + " " + o.get("PRODUCT") + " " + o.get("DEVICE") + " " + o.get("RELEASE") + " " + o.get("ID")
                        + " " + o.get("INCREMENTAL") + " " + o.get("TYPE") + " " + o.get("TAGS") + " "
                        + o.get("DEVICE_INITIAL_SDK_INT"));
        Spoof.putDefaultFlags(o);
        is("defaults are the engine's", "true true false false true false false", o.get("spoofBuild") + " "
                + o.get("spoofProps") + " " + o.get("spoofProvider") + " " + o.get("spoofSignature") + " "
                + o.get("spoofVendingBuild") + " " + o.get("spoofVendingSdk") + " " + o.get("DEBUG"));
        is("good fingerprint", null, Spoof.valueProblem("FINGERPRINT", PRINT));
        is("bad fingerprint", "Invalid fingerprint format", Spoof.valueProblem("FINGERPRINT", "google/bluejay"));
        is("sdk must be a number", "Must be a whole number", Spoof.valueProblem("DEVICE_INITIAL_SDK_INT", "x"));
        is("empty value", "Value cannot be empty", Spoof.valueProblem("MODEL", ""));
        is("unset flag uses its default", "true false", Spoof.isOn(null, true) + " " + Spoof.isOn("0", true));
    }

    private static void targets() {
        String list = "com.a\ncom.b?\ncom.c!\ncom.d-";
        is("modes round-trip", list, Spoof.writeTargets(Spoof.parseTargets("# note\n" + list + "\n\n")));
        is("JSON list", "{com.a=GENERATE, com.b=AUTO}",
                Spoof.parseTargets("[{\"package\":\"com.a\",\"mode\":\"generate\"},{\"package\":\"com.b\"}]"));
        is("good list", null, Spoof.targetsProblem(list));
        is("commas are refused", "com.a, com.b", Spoof.targetsProblem("com.a, com.b"));
        is("unknown JSON mode", "mode: maybe", Spoof.targetsProblem("[{\"package\":\"com.a\",\"mode\":\"maybe\"}]"));
        is("default list is valid", null, Spoof.targetsProblem(Spoof.DEFAULT_TARGETS));
    }

    private static void patch() {
        for (String good : new String[] { "2026-10-05", "2026-10", "20261005", "YYYY-MM-05", "no", "PROP", "# only a note",
                "all=2026-10-05", "system=2026-10-05\nboot=no\n[com.a]\nvendor=2026-09", "{\"all\":\"2026-10-05\"}",
                "{\"packages\":{\"com.a\":{\"boot\":\"no\"}}}" }) is("patch " + good, true, Spoof.validPatch(good));
        for (String bad : new String[] { "security=2026-10-05", "2026-13-05", "2026-10-32", "soon", "[]", "{}",
                "{\"all\":\"soon\"}", "YYYY-MM-40" }) is("patch " + bad, false, Spoof.validPatch(bad));
        is("age needs a full date", "-1 true", Spoof.ageDays("2026-10") + " " + (Spoof.ageDays("2020-01-01") > 365));
    }

    private static void games() throws Exception {
        Spoof.Games g = Spoof.parseGames("{\"debug\":true,\"enabled\":true,\"games\":{\"com.g\":{\"MODEL\":\"LE2101\"}}}");
        g.apps.put("com.h", Spoof.profile(1));
        JSONObject o = new JSONObject(g.write());
        is("unknown keys and both games survive", "true true SM-S928B LE2101", o.get("debug") + " " + o.get("enabled") + " "
                + o.getJSONObject("games").getJSONObject("com.h").get("MODEL") + " "
                + o.getJSONObject("games").getJSONObject("com.g").get("MODEL"));
        is("profile is recognised, with or without BRAND", "1 -1",
                Spoof.profileOf(Spoof.profile(1)) + " " + Spoof.profileOf(g.apps.get("com.g")));
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] { "MODEL", "X" });
        rows.add(new String[] { "BRAND", "" });
        is("empty rows are ignored", null, Spoof.gamePropsProblem(rows));
        rows.add(new String[] { "TYPE", "banana" });
        is("bad value", "TYPE has an invalid value", Spoof.gamePropsProblem(rows));
        rows.set(2, new String[] { "MODEL", "Y" });
        is("duplicate", "Each field can only be set once", Spoof.gamePropsProblem(rows));
        rows.set(2, new String[] { "ro.product.model", "Y" });
        is("ro.* is no Build field", true, Spoof.gamePropsProblem(rows).startsWith("ro.product.model isn't"));
    }

    private static void keybox() throws Exception {
        String xml = "<?xml version=\"1.0\"?><AndroidAttestation><!-- a -- b --><NumberOfKeyboxes>1</NumberOfKeyboxes>"
                + "<Keybox DeviceID=\"t\"><Key algorithm=\"ecdsa\"><PrivateKey format=\"pem\">x</PrivateKey><CertificateChain>"
                + "<NumberOfCertificates>2</NumberOfCertificates><Certificate format=\"pem\">-----BEGIN CERTIFICATE-----\n"
                + LEAF + "\n-----END CERTIFICATE-----</Certificate><Certificate format=\"pem\">" + ROOT
                + "</Certificate></CertificateChain></Key></Keybox></AndroidAttestation>";
        is("stored form round-trips", xml, KeyboxInspector.decode(KeyboxInspector.encode(xml)));
        is("raw XML is taken as it is", xml, KeyboxInspector.decode("\uFEFF" + xml + "\n"));
        is("anything else is not a keybox", null, KeyboxInspector.decode("hello there"));
        is("complete keybox", null, KeyboxInspector.problem(xml));
        is("stray text after it", null, KeyboxInspector.problem(xml + "\nshared by someone"));
        is("no private key", "no complete key (private key + certificate)",
                KeyboxInspector.problem(xml.replace(">x</PrivateKey>", "></PrivateKey>")));
        is("cut off", "not a well-formed keybox XML", KeyboxInspector.problem(xml.substring(0, xml.length() - 60)));
        KeyboxInspector.Key key = KeyboxInspector.keys(xml).get(0);
        is("algorithm and chain", "ECDSA 2", key.algorithm + " " + key.chain.size());
        is("chain verifies", null, KeyboxInspector.brokenAt(key.chain));
        List<X509Certificate> swapped = new ArrayList<>(key.chain);
        Collections.reverse(swapped);
        is("wrong order is caught", "BAD_SIGNATURE_AT_0", KeyboxInspector.brokenAt(swapped));
        is("lone certificate", "CHAIN_TOO_SHORT", KeyboxInspector.brokenAt(key.chain.subList(0, 1)));
        is("expiry of the leaf", true, KeyboxInspector.date(KeyboxInspector.firstExpiry(List.of(key))).startsWith("2126-"));
    }
}
