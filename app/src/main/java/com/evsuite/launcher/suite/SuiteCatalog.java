package com.evsuite.launcher.suite;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Fixed allowlist: an offline manifest cannot introduce an arbitrary package. */
final class SuiteCatalog {
    private SuiteCatalog() {}

    static final String UNSTABLE_SUFFIX = ".unstable";
    private static final String PREFS = "suite_manager";
    private static final String KEY_BETA = "beta_packages";
    private static final String KEY_BETA_OFF = "beta_packages_off";
    /** 360 Camera has published nothing but prereleases since 0.9: off would hide its updates. */
    private static final String BETA_BY_DEFAULT = OnlineSuiteRepository.CAMERA;

    static final String AOSP_TEST_SIGNER =
            "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8";

    static List<SuiteAppState> apps() {
        List<SuiteAppState> apps = new ArrayList<>();
        apps.add(new SuiteAppState("EVTasker", "com.evsuite.tasker"));
        apps.add(new SuiteAppState("EVChargePilot", "com.evsuite.chargepilot"));
        apps.add(new SuiteAppState("EVABRPUploader", "com.evsuite.abrp"));
        apps.add(new SuiteAppState("EVSwipe", "com.evsuite.swipe"));
        apps.add(new SuiteAppState("EVLauncher", "com.evsuite.launcher"));
        // Third party, all signed with the public AOSP test key: the pin only stops a switch
        // to another key, it does not prove who built the APK. Owner choice 2026-11-27 (MG4Link),
        // 2026-12-11 (360 camera, radio), shown on the entry as a warning.
        apps.add(new SuiteAppState("MG4Link", "com.allgo.app.androidauto", AOSP_TEST_SIGNER));
        apps.add(new SuiteAppState("MG4 360 Camera", "com.drivehub.kamera", AOSP_TEST_SIGNER));
        // Replaces the OEM radio package: same name, patched and re-signed.
        apps.add(new SuiteAppState("MG4 Radio", "com.saicmotor.radio", AOSP_TEST_SIGNER));
        return apps;
    }

    /**
     * Marks the entries in {@code betaOn}. A suite entry is followed by its unstable build; a
     * third-party one stays a single row, since its betas replace the installed app.
     */
    static List<SuiteAppState> apps(Set<String> betaOn) {
        List<SuiteAppState> out = new ArrayList<>();
        for (SuiteAppState app : apps()) {
            out.add(app);
            if (!app.canOfferBeta() || !betaOn.contains(app.packageName)) continue;
            app.betaEnabled = true;
            if (app.thirdPartySigner == null) {
                out.add(new SuiteAppState(app.name, app.packageName + UNSTABLE_SUFFIX, null, true));
            }
        }
        return out;
    }

    static Set<String> packageNames() {
        Set<String> names = new HashSet<>();
        for (SuiteAppState app : apps()) names.add(app.packageName);
        return names;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Set<String> betaPackages(Context context) {
        return betaPackages(prefs(context).getStringSet(KEY_BETA, new HashSet<>()),
                prefs(context).getStringSet(KEY_BETA_OFF, new HashSet<>()));
    }

    static Set<String> betaPackages(Set<String> on, Set<String> off) {
        Set<String> out = new HashSet<>(on);
        if (!off.contains(BETA_BY_DEFAULT)) out.add(BETA_BY_DEFAULT);
        return out;
    }

    static void setBeta(Context context, String packageName, boolean on) {
        Set<String> betaOn = betaPackages(context);
        Set<String> betaOff = new HashSet<>(prefs(context).getStringSet(KEY_BETA_OFF, new HashSet<>()));
        if (on) { betaOn.add(packageName); betaOff.remove(packageName); }
        else { betaOn.remove(packageName); betaOff.add(packageName); }
        prefs(context).edit()
                .putStringSet(KEY_BETA, betaOn).putStringSet(KEY_BETA_OFF, betaOff).apply();
    }

    static List<SuiteAppState> installed(Context context) {
        return readInstalled(context, apps(betaPackages(context)));
    }

    private static List<SuiteAppState> readInstalled(Context context, List<SuiteAppState> apps) {
        for (SuiteAppState app : apps) {
            try {
                PackageInfo info = context.getPackageManager().getPackageInfo(app.packageName, 0);
                app.installedVersion = info.versionName;
                app.installedVersionCode = info.getLongVersionCode();
                app.action = SuiteAppState.Action.OPEN;
                app.disabled = ServiceMode.isDisabled(context.getPackageManager(), app.packageName);
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        return apps;
    }
}
