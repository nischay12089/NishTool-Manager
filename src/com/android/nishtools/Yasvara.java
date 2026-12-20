package com.android.nishtools;

import android.content.ContentResolver;
import android.os.IBinder;
import android.os.Parcel;
import android.provider.Settings;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The Play Integrity controls of a Yasvara-patched framework (see playintegrityfix/SPOOF_CATALOG.md):
 * Settings.Secure keys the framework's YasvaraSpoofEngine reads, and the `yasvara_attestation` system service
 * (android.security.yasvara.IYasvaraAttestation) for the keybox. On a stock framework the keys are just unused
 * settings and {@link #service()} is null.
 */
final class Yasvara {
    static final String PIF_ENABLED = "yasvara_pif_enabled";             // int, default 0
    static final String PIF_CONFIG = "yasvara_pif_config";               // pif.json text
    static final String TRICKY_ENABLED = "yasvara_trickystore_enabled";  // int, default 1
    static final String TRICKY_TARGETS = "yasvara_trickystore_targets";  // one package per line
    static final String PATCH_OVERRIDE = "yasvara_trickystore_patch_override"; // e.g. 2025-06-01, or JSON per package
    static final String RKP_MANUFACTURER = "yasvara_rkp_manufacturer";
    static final String SPOOF_MODE = "yasvara_spoof_mode";               // 0 default, 1 full, 2 model only
    static final String PHOTOS_SPOOF = "yasvara_photos_spoof";           // int, default 1
    static final String SNAP_SPOOF = "yasvara_snap_spoof";               // int, default 1
    static final String APP_SPOOF_MAP = "yasvara_app_spoof_map";         // JSON {package: profile id}

    static final String DEFAULT_TARGETS =
            "com.google.android.gms\ncom.android.vending\ncom.google.android.apps.walletnfcrel\n";
    static final String[] GOOGLE = {"com.google.android.gms", "com.android.vending", "com.google.android.gsf"};

    /** The framework's built-in donor devices (YasvaraSpoofProfiles), id and name. */
    static final String[] PROFILE_IDS = {"marlin", "kodiak", "s25u", "rog9", "rm11pro", "mi13pro", "bs5pro", "vivo"};
    static final String[] PROFILE_NAMES = {"Pixel XL", "Pixel 11 Pro XL", "Galaxy S25 Ultra", "ROG Phone 9 Pro",
            "Red Magic 11 Pro", "Xiaomi 13 Pro", "Black Shark 5 Pro", "vivo X100 Pro"};

    private static final String DESCRIPTOR = "android.security.yasvara.IYasvaraAttestation";
    private static final int GET_STATUS = 1, GET_KEYBOX_INFO = 2, SET_KEYBOX = 4, CLEAR_KEYBOX = 5,
            PURGE_CACHE = 6, RESTART_PACKAGES = 7;

    private Yasvara() {}

    static int getInt(ContentResolver cr, String key, int def) {
        return Settings.Secure.getInt(cr, key, def);
    }

    static String getString(ContentResolver cr, String key, String def) {
        String v = Settings.Secure.getString(cr, key);
        return v == null ? def : v;
    }

    /** Throws SecurityException without WRITE_SECURE_SETTINGS (privapp-permissions-nishtools.xml grants it). */
    static void put(ContentResolver cr, String key, String value) {
        Settings.Secure.putString(cr, key, value);
    }

    static String profileName(String id) {
        for (int i = 0; i < PROFILE_IDS.length; i++) if (PROFILE_IDS[i].equals(id)) return PROFILE_NAMES[i];
        return id; // a custom profile made by another manager app
    }

    static JSONObject appMap(ContentResolver cr) {
        try {
            return new JSONObject(getString(cr, APP_SPOOF_MAP, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static List<String> mappedApps(ContentResolver cr) {
        List<String> out = new ArrayList<>();
        for (Iterator<String> it = appMap(cr).keys(); it.hasNext(); ) out.add(it.next());
        return out;
    }

    /** profileId null or empty removes the package's entry. */
    static void assign(ContentResolver cr, String pkg, String profileId) throws Exception {
        JSONObject m = appMap(cr);
        if (profileId == null || profileId.isEmpty()) m.remove(pkg);
        else m.put(pkg, profileId);
        put(cr, APP_SPOOF_MAP, m.toString());
    }

    // --- yasvara_attestation binder ---

    static IBinder service() {
        try {
            return (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("checkService", String.class).invoke(null, "yasvara_attestation");
        } catch (Throwable t) {
            return null;
        }
    }

    private interface Writer { void write(Parcel p); }
    private interface Reader<T> { T read(Parcel p); }

    private static <T> T call(int code, Writer args, Reader<T> result) throws Exception {
        IBinder b = service();
        if (b == null) throw new IllegalStateException("Integrity service not found: needs the patched framework");
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (args != null) args.write(data);
            b.transact(code, data, reply, 0);
            reply.readException(); // rethrows the service's SecurityException / IllegalStateException
            return result == null ? null : result.read(reply);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    static String status() throws Exception { return call(GET_STATUS, null, Parcel::readString); }
    static String keyboxInfo() throws Exception { return call(GET_KEYBOX_INFO, null, Parcel::readString); }
    static void setKeybox(String xml) throws Exception { call(SET_KEYBOX, p -> p.writeString(xml), null); }
    static void clearKeybox() throws Exception { call(CLEAR_KEYBOX, null, null); }
    static int purgeCache() throws Exception { return call(PURGE_CACHE, null, Parcel::readInt); }
    static int restart(String... pkgs) throws Exception { return call(RESTART_PACKAGES, p -> p.writeStringArray(pkgs), Parcel::readInt); }
}
