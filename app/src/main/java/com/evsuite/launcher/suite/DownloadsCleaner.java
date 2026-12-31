package com.evsuite.launcher.suite;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Deletes from the public Downloads folder the APKs of catalogue apps that no longer serve:
 * older than the installed app, or the very file that is installed (owner choice 2026-12-31).
 * Everything else stays: other apps' APKs, unreadable files, and apps that are not installed.
 */
final class DownloadsCleaner {
    private static final String TAG = "DownloadsCleaner";
    static final String PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE;

    private DownloadsCleaner() {}

    /** From Android 10 on, scoped storage hides the files of other apps; the car runs Android 9. */
    static boolean supported() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q;
    }

    static boolean allowed(Context context) {
        return context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** How many files went. Parses APKs: call off the main thread. */
    static int clean(Context context) {
        if (!supported() || !allowed(context)) return 0;
        File[] files = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                .listFiles(file -> file.isFile() && file.getName().toLowerCase(Locale.US).endsWith(".apk"));
        if (files == null || files.length == 0) return 0;
        PackageManager pm = context.getPackageManager();
        Map<String, PackageInfo> installed = new HashMap<>();
        // With every beta row, whatever the switches say: an unstable APK gets old too.
        for (SuiteAppState app : SuiteCatalog.apps(SuiteCatalog.packageNames())) {
            try {
                installed.put(app.packageName, pm.getPackageInfo(app.packageName, 0));
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        int removed = 0;
        for (File file : files) {
            try {
                PackageInfo archive = pm.getPackageArchiveInfo(file.getAbsolutePath(), 0);
                PackageInfo current = archive == null ? null : installed.get(archive.packageName);
                if (current == null) continue;
                long code = archive.getLongVersionCode();
                boolean sameFile = code == current.getLongVersionCode()
                        && SuiteApkSecurity.sha256(file).equals(
                                SuiteApkSecurity.sha256(new File(current.applicationInfo.sourceDir)));
                if (!isObsolete(code, current.getLongVersionCode(), sameFile)) continue;
                if (!file.delete()) {
                    Log.w(TAG, "Could not delete " + file.getName());
                    continue;
                }
                removed++;
                Log.i(TAG, "Deleted obsolete " + file.getName());
                // Otherwise the Files app keeps listing it.
                MediaScannerConnection.scanFile(context.getApplicationContext(),
                        new String[]{file.getAbsolutePath()}, null, null);
            } catch (Exception e) {
                Log.w(TAG, "Kept " + file.getName(), e);
            }
        }
        return removed;
    }

    /**
     * MG4 Radio keeps one version code across releases, so an equal code alone says nothing: the
     * file may be the update that still has to be installed.
     */
    static boolean isObsolete(long apkCode, long installedCode, boolean sameFile) {
        return apkCode < installedCode || (apkCode == installedCode && sameFile);
    }
}
