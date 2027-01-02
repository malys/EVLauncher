package com.evsuite.launcher.suite;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Garage mode shared by the MG4 apps (MG4Control#346). One broadcast asks every app to stop
 * acting by itself, and each app answers with its own state. This launcher can ask, on a tap of
 * the driver only, and can be asked: a received request is never forwarded.
 */
public final class GarageMode {
    static final String ACTION = "garage.intent.action.GARAGE_MODE";
    static final String EXTRA_COMMAND = "command";
    static final String EXTRA_FROM = "from";
    static final String ENTER = "enter";
    static final String EXIT = "exit";

    static final int NO_ANSWER = 0;
    static final int ON = 1;
    static final int OFF = 2;
    /** Local only: the app is installed but has no receiver for the request. */
    static final int UNSUPPORTED = -1;
    /** Local only: the answer has not come yet. */
    static final int WAITING = -2;

    private static final String TAG = "GarageMode";
    private static final String KEY = "garage_mode";

    private GarageMode() {}

    interface Listener {
        /** On the main thread, each time an app answers. */
        void onAnswer(String packageName, int state);
    }

    public static boolean isOn(Context context) {
        return SuiteCatalog.prefs(context).getBoolean(KEY, false);
    }

    /** Written before returning, so the answer given next is already saved. */
    static void set(Context context, boolean on) {
        if (on != isOn(context)) SuiteCatalog.prefs(context).edit().putBoolean(KEY, on).commit();
    }

    /** The state after {@code command}; {@code status} and unknown commands change nothing. */
    static boolean after(String command, boolean now) {
        if (ENTER.equals(command)) return true;
        if (EXIT.equals(command)) return false;
        return now;
    }

    /**
     * Sends {@code command} to every other app that can receive it. Returns each app's state,
     * {@link #WAITING} until it answers; installed suite apps that cannot receive it are listed
     * as {@link #UNSUPPORTED}, so that none looks asleep when it is not.
     */
    static Map<String, Integer> request(Context context, String command, Listener listener) {
        Map<String, Integer> states = new LinkedHashMap<>();
        String self = context.getPackageName();
        List<ResolveInfo> receivers = context.getPackageManager()
                .queryBroadcastReceivers(new Intent(ACTION), 0);
        for (ResolveInfo info : receivers) {
            ActivityInfo app = info.activityInfo;
            if (app.packageName.equals(self) || states.containsKey(app.packageName)) continue;
            states.put(app.packageName, WAITING);
            Intent request = new Intent(ACTION)
                    .setComponent(new ComponentName(app.packageName, app.name))
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(EXTRA_COMMAND, command)
                    .putExtra(EXTRA_FROM, self);
            context.getApplicationContext().sendOrderedBroadcast(request, null, new BroadcastReceiver() {
                @Override public void onReceive(Context ignored, Intent answered) {
                    int state = getResultCode();
                    Log.i(TAG, command + " " + app.packageName + ": " + state);
                    listener.onAnswer(app.packageName, state);
                }
            }, null, NO_ANSWER, null, null);
        }
        for (SuiteAppState app : SuiteCatalog.installed(context)) {
            if (app.installedVersionCode >= 0 && !app.packageName.equals(self)) {
                states.putIfAbsent(app.packageName, UNSUPPORTED);
            }
        }
        return states;
    }

    static boolean isDisabled(PackageManager pm, String pkg) {
        try {
            int s = pm.getApplicationEnabledSetting(pkg);
            return s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    || s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER;
        } catch (IllegalArgumentException notInstalled) {
            return false;
        }
    }

    /**
     * Up to 2.14.0 this launcher disabled the apps instead of asking them. An app left disabled
     * by that version has no other way back. Returns how many the system refused to re-enable.
     */
    static int enableLeftDisabled(Context context) {
        PackageManager pm = context.getPackageManager();
        int refused = 0;
        for (SuiteAppState app : SuiteCatalog.apps()) {
            if (!isDisabled(pm, app.packageName)) continue;
            try {
                pm.setApplicationEnabledSetting(app.packageName,
                        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, 0);
            } catch (RuntimeException e) { // SecurityException when the permission is not held
                Log.w(TAG, "Cannot enable " + app.packageName, e);
                refused++;
            }
        }
        return refused;
    }

    static boolean anyLeftDisabled(Context context) {
        for (SuiteAppState app : SuiteCatalog.apps()) {
            if (isDisabled(context.getPackageManager(), app.packageName)) return true;
        }
        return false;
    }
}
