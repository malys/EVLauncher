package com.evsuite.launcher.suite;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches the updates of the installed catalogue apps while Wi-Fi has internet (owner choice
 * 2026-12-28), so that they wait, verified, in the private cache. It installs nothing: that still
 * takes the driver's confirmation on the Catalogue screen, with or without a network by then.
 */
public final class SuiteAutoDownload {
    private static final String TAG = "SuiteAutoDownload";
    /** GitHub answers 60 anonymous requests an hour, and one check is an entry each. */
    private static final long INTERVAL_MS = 60 * 60 * 1000L;
    private static final long RETRY_MS = 10 * 60 * 1000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(
            work -> new Thread(() -> {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                work.run();
            }, "suite-auto-download"));
    /** Refused files, so that a wrong signature does not cost its download again every hour. */
    private static final Set<String> REJECTED = new HashSet<>();
    private static boolean started;
    private static boolean running;
    private static long nextAtMs;

    private SuiteAutoDownload() {}

    /** Watches the network for the life of the process. Safe to call on every home creation. */
    public static synchronized void start(Context context) {
        if (started) return;
        Context app = context.getApplicationContext();
        try {
            ConnectivityManager network = app.getSystemService(ConnectivityManager.class);
            network.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override public void onCapabilitiesChanged(Network ignored, NetworkCapabilities now) {
                    if (isWifiWithInternet(now)) request(app, network);
                }
            });
            started = true;
        } catch (RuntimeException e) {
            // The home screen comes up with or without it.
            Log.w(TAG, "Cannot watch the network", e);
        }
    }

    private static synchronized void request(Context context, ConnectivityManager network) {
        if (running || GarageMode.isOn(context) || SystemClock.elapsedRealtime() < nextAtMs) return;
        running = true;
        EXECUTOR.execute(() -> {
            boolean complete = false;
            try {
                complete = fetch(context, network);
            } catch (Exception e) {
                Log.w(TAG, "Update download stopped", e);
            } finally {
                finished(complete);
            }
        });
    }

    private static synchronized void finished(boolean complete) {
        running = false;
        nextAtMs = SystemClock.elapsedRealtime() + (complete ? INTERVAL_MS : RETRY_MS);
    }

    /** False when something is left for the next Wi-Fi. */
    private static boolean fetch(Context context, ConnectivityManager network) {
        boolean answered = false;
        boolean complete = true;
        for (SuiteAppState app : SuiteRepository.check(context)) {
            if (app.downloadUrl == null) continue;
            answered = true;
            if (app.action != SuiteAppState.Action.UPDATE || app.downloaded
                    || REJECTED.contains(app.downloadUrl)) continue;
            // Wi-Fi may have gone during the previous file; the next one must not use mobile data.
            if (GarageMode.isOn(context)) return false;
            if (!isWifiWithInternet(network.getNetworkCapabilities(network.getActiveNetwork()))) return false;
            SuiteDownload result = SuiteRepository.download(context, app);
            if (result.failure == SuiteDownload.Failure.REJECTED) REJECTED.add(app.downloadUrl);
            else if (result.file == null) complete = false;
            Log.i(TAG, app.packageName + " " + app.localVersion + ": "
                    + (result.file != null ? "downloaded" : result.failure + " " + result.detail));
        }
        return answered && complete;
    }

    /** Validated: Android itself reached the internet, so a hotspot without data does not count. */
    private static boolean isWifiWithInternet(NetworkCapabilities capabilities) {
        return capabilities != null
                && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
}
