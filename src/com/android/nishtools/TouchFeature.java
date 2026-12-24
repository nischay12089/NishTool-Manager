/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: 2026 Nischay (nischay12089)
 * SPDX-License-Identifier: Apache-2.0
 *
 * Derived from NotGameTurbo (github.com/AdarshGrewal/android_packages_apps_NotGameTurbo), ported to Java and modified.
 */
package com.android.nishtools;

import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Client for the Xiaomi touch HAL {@code vendor.xiaomi.hw.touchfeature.ITouchFeature/default},
 * hand-written from the AIDL stub in NotGameTurbo (no generated stub, no root). Every call takes the
 * touch id first, always 0 on this device.
 */
final class TouchFeature {
    private static final String TAG = "NishTouch";
    private static final String DESCRIPTOR = "vendor.xiaomi.hw.touchfeature.ITouchFeature";
    private static final String INSTANCE = DESCRIPTOR + "/default";

    // Transaction codes (AIDL method order in the stub).
    private static final int GET_CUR = 1, GET_DEF = 2, GET_MAX = 3, GET_MIN = 4, SET_MODE_VALUE = 9;

    // Mode ids (NotGameTurbo's DebugFragment names).
    static final int GAME_MODE = 0, ACTIVE_MODE = 1, UP_THRESHOLD = 2, TOLERANCE = 3, AIM_SENSITIVITY = 4,
            TAP_STABILITY = 5, EXPERT_MODE = 6, EDGE_FILTER = 7, PANEL_ORIENTATION = 8, REPORT_RATE = 9,
            SUPER_REPORT = 202;

    static final int[] ALL_MODES = {GAME_MODE, ACTIVE_MODE, UP_THRESHOLD, TOLERANCE, AIM_SENSITIVITY,
            TAP_STABILITY, EXPERT_MODE, EDGE_FILTER, PANEL_ORIENTATION, REPORT_RATE, SUPER_REPORT};
    static final String[] ALL_MODE_NAMES = {"Game mode", "Active mode", "Touch-up threshold", "Jitter tolerance",
            "Aim sensitivity", "Tap stability", "Expert preset", "Edge rejection", "Panel orientation",
            "Report rate", "Super report rate"};

    private static IBinder binder;

    private TouchFeature() {}

    private static synchronized IBinder service() {
        if (binder != null && binder.isBinderAlive()) return binder;
        binder = null;
        try {
            // ServiceManager is hidden API but on the "unsupported" (still callable) list.
            binder = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, INSTANCE);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.e(TAG, "ServiceManager lookup failed", e);
        }
        if (binder == null) Log.w(TAG, INSTANCE + " not found (HAL missing or SELinux find denied)");
        return binder;
    }

    static boolean available() {
        return service() != null;
    }

    private static int call(int code, int... args) throws RemoteException {
        IBinder b = service();
        if (b == null) throw new RemoteException("touchfeature unavailable");
        // obtain(binder) marks the parcel for this binder's stability (the HAL is @VintfStability).
        Parcel data = Parcel.obtain(b);
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(0); // touch id
            for (int a : args) data.writeInt(a);
            if (!b.transact(code, data, reply, 0)) throw new RemoteException("transaction " + code + " unimplemented");
            reply.readException();
            return reply.readInt();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    static void set(int mode, int value) {
        try {
            call(SET_MODE_VALUE, mode, value);
            Log.i(TAG, "setModeValue(" + mode + ", " + value + ")");
        } catch (RemoteException | RuntimeException e) {
            Log.e(TAG, "setModeValue(" + mode + ", " + value + ") failed", e);
        }
    }

    /** "cur / default / min..max" for the diagnostics dialog; "?" where the HAL refuses. */
    static String describe(int mode) {
        return q(GET_CUR, mode) + " / def " + q(GET_DEF, mode) + " / " + q(GET_MIN, mode) + ".." + q(GET_MAX, mode);
    }

    private static String q(int code, int mode) {
        try {
            return String.valueOf(call(code, mode));
        } catch (RemoteException | RuntimeException e) {
            return "?";
        }
    }
}
