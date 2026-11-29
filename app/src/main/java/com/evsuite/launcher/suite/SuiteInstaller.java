package com.evsuite.launcher.suite;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Installs an update the driver asked for, without the Files detour (owner choice 2026-11-29,
 * as MG4Link installs its speech engine). A PackageInstaller session, which needs
 * INSTALL_PACKAGES: signature-level, so held only by the platform-signed build. Without it, or
 * when the platform refuses the session, the caller falls back to the manual export.
 *
 * The APK is the one {@link OnlineSuiteRepository} downloaded to the private cache and verified;
 * it is verified again here, immediately before the session reads it.
 */
final class SuiteInstaller {
    private static final String TAG = "SuiteInstaller";
    private static final String ACTION_RESULT = "com.evsuite.launcher.suite.INSTALL_RESULT";
    private static final long TIMEOUT_S = 120;

    private SuiteInstaller() {}

    static boolean available(Context context) {
        return context.checkSelfPermission("android.permission.INSTALL_PACKAGES")
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Null on success; otherwise why, for the status line. Blocks: call off the main thread. */
    static String install(Context context, File apk, SuiteAppState app) {
        SuiteApkSecurity.Verdict verdict =
                SuiteApkSecurity.inspect(context, apk, app.packageName, app.thirdPartySigner);
        if (!verdict.trusted) return "rejected: " + verdict.detail;
        Context appContext = context.getApplicationContext();
        PackageInstaller installer = appContext.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.packageName);
        final String[] outcome = {"timeout"};
        CountDownLatch done = new CountDownLatch(1);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) {
                int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                // A user-action status means the platform wants a prompt: not this path's job.
                outcome[0] = status == PackageInstaller.STATUS_SUCCESS ? null
                        : "status " + status + (message == null ? "" : " " + message);
                done.countDown();
            }
        };
        int sessionId = -1;
        try {
            ContextCompat.registerReceiver(appContext, receiver, new IntentFilter(ACTION_RESULT),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            sessionId = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(sessionId)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    session.fsync(out);
                }
                PendingIntent result = PendingIntent.getBroadcast(appContext, sessionId,
                        new Intent(ACTION_RESULT).setPackage(appContext.getPackageName()),
                        // Mutable: the installer writes the status into it.
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                session.commit(result.getIntentSender());
            }
            sessionId = -1;
            done.await(TIMEOUT_S, TimeUnit.SECONDS);
            Log.i(TAG, app.packageName + " install: " + (outcome[0] == null ? "success" : outcome[0]));
            return outcome[0];
        } catch (Exception e) {
            Log.w(TAG, "Install session failed for " + app.packageName, e);
            if (sessionId >= 0) {
                try { installer.abandonSession(sessionId); } catch (Exception ignored) { }
            }
            return e.getClass().getSimpleName();
        } finally {
            try { appContext.unregisterReceiver(receiver); } catch (Exception ignored) { }
        }
    }
}
