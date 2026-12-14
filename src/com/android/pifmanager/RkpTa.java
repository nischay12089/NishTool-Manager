package com.android.pifmanager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.concurrent.TimeUnit;

import org.json.JSONObject;

/**
 * Drives /system/bin/rkp_ta (framework-patch native/rkp_ta.cpp): asks the Qualcomm KeyMint TA directly for an
 * RKP CSR v2 over a fresh EC P-256 public key. rkp_ta's vendor library only loads as root, so this goes through
 * su; PifManager's own service runs as system and can't.
 */
final class RkpTa {
    static final String BIN = "/system/bin/rkp_ta";

    private RkpTa() {}

    static boolean installed() {
        return new File(BIN).exists();
    }

    /** Blocking (binder to the TA + su): call off the UI thread. Returns rkp_ta's JSON, or an "ok":false one. */
    static JSONObject requestCsr() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            // shortcut: the private key is dropped, fine while the CSR is only shown; keep it once it gets provisioned
            ECPublicKey pub = (ECPublicKey) g.generateKeyPair().getPublic();
            byte[] challenge = new byte[32];
            new SecureRandom().nextBytes(challenge);
            String cmd = BIN + " --challenge " + hex(challenge)
                    + " --x " + hex(fixed32(pub.getW().getAffineX()))
                    + " --y " + hex(fixed32(pub.getW().getAffineY()));
            Process p = new ProcessBuilder("su", "-c", cmd).start();
            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return error("timeout", "rkp_ta did not answer in 30 s");
            }
            String out = readAll(p.getInputStream()).trim();
            if (out.isEmpty()) {
                String err = readAll(p.getErrorStream()).trim();
                return error("no_output", "exit " + p.exitValue() + (err.isEmpty() ? "" : ": " + err));
            }
            return new JSONObject(out);
        } catch (java.io.IOException e) {
            return error("no_root", "su not available: " + e.getMessage());
        } catch (Exception e) {
            return error("app_error", String.valueOf(e));
        }
    }

    /** Unsigned big-endian, left-padded to 32 bytes (BigInteger adds a sign byte or drops leading zeros). */
    static byte[] fixed32(BigInteger v) {
        byte[] b = v.toByteArray();
        byte[] out = new byte[32];
        int n = Math.min(b.length, 32);
        System.arraycopy(b, b.length - n, out, 32 - n, n);
        return out;
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    private static String readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }

    private static JSONObject error(String code, String message) {
        try {
            return new JSONObject().put("ok", false).put("code", code).put("message", message);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
