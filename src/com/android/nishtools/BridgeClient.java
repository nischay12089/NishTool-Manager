package com.android.nishtools;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Lightweight client for the rootless /dev/socket/nish_webui daemon (nish_webui_bridge).
 * Runs AlwaysStrong and ManufacturerMatcher scripts/config updates without su or Magisk.
 */
final class BridgeClient {
    static final String SOCKET_PATH = "/dev/socket/nish_ctl";
    static final String SOCKET_NAME = "nish_ctl";
    private static final int TIMEOUT_MS = 60_000;
    private static final int MAX_CMD_BYTES = 1 << 20;
    private static final int MAX_OUT_BYTES = 4 << 20;

    private BridgeClient() {}

    static final class Result {
        final int errno;
        final String stdout;
        final String stderr;

        Result(int errno, String stdout, String stderr) {
            this.errno = errno;
            this.stdout = stdout;
            this.stderr = stderr;
        }

        boolean ok() {
            return errno == 0;
        }
    }

    static String shQuote(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    static Result exec(String cmd) {
        byte[] cmdBytes = (cmd == null ? "" : cmd).getBytes(StandardCharsets.UTF_8);
        if (cmdBytes.length > MAX_CMD_BYTES) {
            return new Result(-1, "", "command too large");
        }
        LocalSocket sock = connect();
        if (sock == null) {
            return new Result(-1, "", "bridge offline");
        }
        try (LocalSocket s = sock) {
            s.setSoTimeout(TIMEOUT_MS);
            DataOutputStream dos = new DataOutputStream(s.getOutputStream());
            dos.writeInt(cmdBytes.length);
            dos.write(cmdBytes);
            dos.flush();

            DataInputStream dis = new DataInputStream(s.getInputStream());
            int errno = dis.readInt();
            int outLen = dis.readInt();
            if (outLen < 0 || outLen > MAX_OUT_BYTES) {
                return new Result(-1, "", "invalid stdout length");
            }
            byte[] outBuf = new byte[outLen];
            dis.readFully(outBuf);

            int errLen = dis.readInt();
            if (errLen < 0 || errLen > MAX_OUT_BYTES) {
                return new Result(-1, "", "invalid stderr length");
            }
            byte[] errBuf = new byte[errLen];
            dis.readFully(errBuf);

            return new Result(
                    errno,
                    new String(outBuf, StandardCharsets.UTF_8),
                    new String(errBuf, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new Result(-1, "", "bridge I/O error: " + e.getMessage());
        }
    }

    private static LocalSocket connect() {
        try {
            LocalSocket s = new LocalSocket();
            s.connect(new LocalSocketAddress(SOCKET_PATH, LocalSocketAddress.Namespace.FILESYSTEM));
            return s;
        } catch (IOException ignored) {
        }
        try {
            LocalSocket s = new LocalSocket();
            s.connect(new LocalSocketAddress(SOCKET_NAME, LocalSocketAddress.Namespace.RESERVED));
            return s;
        } catch (IOException ignored) {
        }
        return null;
    }
}
