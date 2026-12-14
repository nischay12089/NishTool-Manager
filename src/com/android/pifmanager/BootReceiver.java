package com.android.pifmanager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the Thermal tab's game-touch service at boot (boot receivers may start background services). */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            context.startService(new Intent(context, GameService.class));
        }
    }
}
