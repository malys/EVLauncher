package com.evsuite.launcher.suite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Another MG4 app asks for Garage mode. Any app can call this, so it only sets this launcher's
 * own flag (background update downloads stop) and never forwards the request.
 */
public final class GarageModeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!GarageMode.ACTION.equals(intent.getAction())) return;
        String command = null;
        try {
            command = intent.getStringExtra(GarageMode.EXTRA_COMMAND);
        } catch (RuntimeException e) {
            // Extras this process cannot unparcel must not crash the home screen.
        }
        boolean on = GarageMode.after(command, GarageMode.isOn(context));
        GarageMode.set(context, on);
        if (isOrderedBroadcast()) setResultCode(on ? GarageMode.ON : GarageMode.OFF);
    }
}
