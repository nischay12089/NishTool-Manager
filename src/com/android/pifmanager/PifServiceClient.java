package com.android.pifmanager;

import android.os.IBinder;
import android.os.Parcel;

import java.lang.reflect.Method;

/**
 * Rootless Binder client communicating with PifSystemService inside system_server.
 */
public final class PifServiceClient {
    public static final int TRANSACTION_CODE = 0x50494601;
    public static final String INTERFACE_TOKEN = "android.app.IPifBridge";

    private static final int CMD_SET_PIF_CONFIG = 3;
    private static final int CMD_SET_KEYBOX = 4;
    private static final int CMD_CLEAR_KEYBOX = 5;
    private static final int CMD_GET_STATUS = 6;
    private static final int CMD_RESTART_TARGETS = 7;
    private static final int CMD_CLEAR_PIF_CONFIG = 8;
    private static final int CMD_GET_APP_SPOOFS = 10;
    private static final int CMD_SET_APP_SPOOFS = 11;
    private static final int CMD_OPTIMIZE_UI = 12;
    private static final int CMD_SOFT_REBOOT = 13;
    private static final int CMD_GET_HMA_CONFIG = 14;
    private static final int CMD_SET_HMA_CONFIG = 15;
    private static final int CMD_GET_HMA_PRESETS = 16;
    private static final int CMD_GENERATE_KEYBOX = 19;
    private static final int CMD_GET_KEYBOX_DETAILS = 20;
    private static final int CMD_GET_RKP_STATUS = 21;
    private static final int CMD_RKP_PROVISION = 22;
    private static final int CMD_RKP_GET_CSR = 23;
    private static final int CMD_EXPORT_KEYBOX = 24;

    public static final class Status {
        public final boolean ok;
        public final String propText;
        public final boolean customPif;
        public final boolean hasKeybox;
        public final boolean hasEc;
        public final boolean hasRsa;
        public final String keyboxDesc;

        Status(boolean ok, String propText, boolean customPif, boolean hasKeybox,
                boolean hasEc, boolean hasRsa, String keyboxDesc) {
            this.ok = ok;
            this.propText = propText;
            this.customPif = customPif;
            this.hasKeybox = hasKeybox;
            this.hasEc = hasEc;
            this.hasRsa = hasRsa;
            this.keyboxDesc = keyboxDesc;
        }
    }

    public static final class OpResult {
        public final boolean ok;
        public final String message;

        OpResult(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }
    }

    private PifServiceClient() {
    }

    private static IBinder getActivityBinder() throws Exception {
        Class<?> smClass = Class.forName("android.os.ServiceManager");
        Method getService = smClass.getMethod("getService", String.class);
        return (IBinder) getService.invoke(null, "activity");
    }

    public static Status getStatus() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new Status(false, "", false, false, false, false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(CMD_GET_STATUS);
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new Status(false, "", false, false, false, false, "Hook inactive");
            }
            reply.readException();
            boolean ok = reply.readInt() != 0;
            if (!ok) {
                return new Status(false, "", false, false, false, false, "Rejected");
            }
            String propText = reply.readString();
            boolean customPif = reply.readInt() != 0;
            boolean hasKeybox = reply.readInt() != 0;
            boolean hasEc = reply.readInt() != 0;
            boolean hasRsa = reply.readInt() != 0;
            String desc = reply.readString();
            return new Status(true, propText != null ? propText : "", customPif,
                    hasKeybox, hasEc, hasRsa, desc != null ? desc : "None");
        } catch (Throwable t) {
            return new Status(false, "", false, false, false, false, t.getMessage());
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    public static OpResult setPifConfig(String propText) {
        return sendStringCmd(CMD_SET_PIF_CONFIG, propText);
    }

    public static OpResult setKeybox(String xmlContent) {
        return sendStringCmd(CMD_SET_KEYBOX, xmlContent);
    }

    public static OpResult clearPifConfig() {
        return sendNoArgCmd(CMD_CLEAR_PIF_CONFIG,
                "Reset pif.prop to APK built-in default",
                "Failed to reset pif.prop");
    }

    public static OpResult clearKeybox() {
        return sendNoArgCmd(CMD_CLEAR_KEYBOX,
                "Cleared keybox.xml",
                "Failed to clear keybox");
    }

    public static OpResult restartTargets() {
        return sendNoArgCmd(CMD_RESTART_TARGETS,
                "Stopped GMS, Play Store & Photos",
                "Restart failed");
    }

    public static OpResult optimizeUi() {
        return sendNoArgCmd(CMD_OPTIMIZE_UI,
                "Triggered background UI/system dexopt",
                "UI dexopt trigger failed");
    }

    /** Needs the services.jar from the same build; older ROM builds reply "Unknown PIF cmd: 13". */
    public static OpResult softReboot() {
        return sendNoArgCmd(CMD_SOFT_REBOOT, "Soft rebooting…", "Soft reboot failed");
    }

    public static String getAppSpoofs() {
        OpResult r = queryJsonResult(CMD_GET_APP_SPOOFS);
        return r.ok ? r.message : "{}";
    }

    public static OpResult setAppSpoofs(String jsonText, String stopPkg) {
        return writeJsonAndStopCmd(
                CMD_SET_APP_SPOOFS, jsonText, stopPkg, "Saved per-app spoof rule", "Failed saving rule");
    }

    public static OpResult getHmaConfigResult() {
        return queryJsonResult(CMD_GET_HMA_CONFIG);
    }

    public static OpResult setHmaConfig(String jsonText, String stopPkg) {
        return writeJsonAndStopCmd(
                CMD_SET_HMA_CONFIG, jsonText, stopPkg, "Saved Hide My Applist rule", "Failed saving HMA rule");
    }

    public static String getHmaPresets() {
        OpResult r = queryJsonResult(CMD_GET_HMA_PRESETS);
        return r.ok ? r.message : "{}";
    }

    public static OpResult generateSoftwareKeybox() {
        return sendNoArgWithMessage(CMD_GENERATE_KEYBOX, "Generated software keybox");
    }

    public static OpResult getKeyboxDetails() {
        return queryJsonResult(CMD_GET_KEYBOX_DETAILS);
    }

    public static OpResult exportKeybox() {
        return sendNoArgWithMessage(CMD_EXPORT_KEYBOX, "");
    }

    public static OpResult getRkpStatus() {
        return queryJsonResult(CMD_GET_RKP_STATUS);
    }

    public static OpResult provisionRkp() {
        return queryJsonResult(CMD_RKP_PROVISION);
    }

    public static OpResult getRkpCsr(String instance, String challengeB64) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new OpResult(false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(CMD_RKP_GET_CSR);
            data.writeString(instance != null ? instance : "default");
            data.writeString(challengeB64 != null ? challengeB64 : "");
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new OpResult(false, "services.jar hook inactive");
            }
            reply.readException();
            if (reply.readInt() == 0) {
                return new OpResult(false, "Rejected by services.jar");
            }
            String json = reply.readString();
            return new OpResult(true, json != null ? json : "{}");
        } catch (Throwable t) {
            return new OpResult(false, String.valueOf(t.getMessage()));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static OpResult sendNoArgWithMessage(int cmd, String defaultOk) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new OpResult(false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(cmd);
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new OpResult(false, "services.jar hook inactive");
            }
            reply.readException();
            boolean ok = reply.readInt() != 0;
            String msg = reply.readString();
            return new OpResult(ok, msg != null && !msg.isEmpty() ? msg : (ok ? defaultOk : "Failed"));
        } catch (Throwable t) {
            return new OpResult(false, String.valueOf(t.getMessage()));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static OpResult queryJsonResult(int cmd) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new OpResult(false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(cmd);
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new OpResult(false, "services.jar hook inactive");
            }
            reply.readException();
            if (reply.readInt() == 0) {
                return new OpResult(false, "Rejected by services.jar");
            }
            String json = reply.readString();
            return new OpResult(true, json != null && !json.isEmpty() ? json : "{}");
        } catch (Throwable t) {
            return new OpResult(false, String.valueOf(t.getMessage()));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static OpResult writeJsonAndStopCmd(
            int cmd, String jsonText, String stopPkg, String okMsg, String failMsg) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new OpResult(false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(cmd);
            data.writeString(jsonText != null ? jsonText : "{}");
            data.writeString(stopPkg != null ? stopPkg : "");
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new OpResult(false, "services.jar hook inactive");
            }
            reply.readException();
            boolean ok = reply.readInt() != 0;
            return new OpResult(ok, ok ? okMsg : failMsg);
        } catch (Throwable t) {
            return new OpResult(false, String.valueOf(t.getMessage()));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static OpResult sendNoArgCmd(int cmd, String successMsg, String failMsg) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new OpResult(false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(cmd);
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new OpResult(false, "services.jar hook inactive");
            }
            reply.readException();
            boolean ok = reply.readInt() != 0;
            return new OpResult(ok, ok ? successMsg : failMsg);
        } catch (Throwable t) {
            return new OpResult(false, String.valueOf(t.getMessage()));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static OpResult sendStringCmd(int cmd, String arg) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder binder = getActivityBinder();
            if (binder == null) {
                return new OpResult(false, "No AMS binder");
            }
            data.writeInterfaceToken(INTERFACE_TOKEN);
            data.writeInt(cmd);
            data.writeString(arg);
            if (!binder.transact(TRANSACTION_CODE, data, reply, 0)) {
                return new OpResult(false, "services.jar hook inactive");
            }
            reply.readException();
            boolean ok = reply.readInt() != 0;
            String msg = reply.readString();
            return new OpResult(ok, msg != null ? msg : (ok ? "OK" : "Failed"));
        } catch (Throwable t) {
            return new OpResult(false, String.valueOf(t.getMessage()));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }
}
