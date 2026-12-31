package com.evsuite.launcher.suite;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class OnlineSuiteRepository {
    private static final String TAG = "SuiteRepository";
    private static final int TIMEOUT_MS = 10_000;
    private static final long MAX_APK_BYTES = 200L * 1024L * 1024L;
    /** A live download writes its partial file far more often than this. */
    private static final long STALE_TMP_MS = 60 * 60 * 1000L;
    private static final String KEY_DOWNLOADED = "downloaded_";
    /** The cached APKs and what is remembered of them change together. */
    private static final Object CACHE_LOCK = new Object();
    static final String CAMERA = "com.drivehub.kamera";
    /** {@code 0.9.10-malys.74}, or {@code 0.9.9.72} before 2026-12-27; upstream has three numbers. */
    private static final String CAMERA_FORK_VERSION = ".*-malys\\..*|\\d+(\\.\\d+){3}";
    private static final String CAMERA_FORK_API =
            "https://api.github.com/repos/malys/MG4-360-Camera-App/releases?per_page=30";
    private static final Map<String, String> RELEASE_APIS = new HashMap<>();

    static {
        RELEASE_APIS.put("com.evsuite.tasker", "https://api.github.com/repos/malys/EVTasker/releases/latest");
        RELEASE_APIS.put("com.evsuite.chargepilot", "https://api.github.com/repos/malys/EVChargePilot/releases/latest");
        RELEASE_APIS.put("com.evsuite.abrp", "https://api.github.com/repos/malys/EVABRPUploader/releases/latest");
        RELEASE_APIS.put("com.evsuite.swipe", "https://api.github.com/repos/malys/EVSwipe/releases/latest");
        RELEASE_APIS.put("com.evsuite.launcher", "https://api.github.com/repos/malys/EVLauncher/releases/latest");
        // Third party: the whole list, because the installed APK is recognised among past releases.
        RELEASE_APIS.put("com.allgo.app.androidauto", "https://api.github.com/repos/Skittle6938/MG4Link/releases?per_page=30");
        RELEASE_APIS.put(CAMERA, "https://api.github.com/repos/jamakr4/MG4-360-Camera-App/releases?per_page=30");
        RELEASE_APIS.put("com.saicmotor.radio", "https://api.github.com/repos/Skittle6938/MG4Radio/releases?per_page=30");
    }

    /** One published APK. {@code sha256} is GitHub's own digest of the file, null when absent. */
    static final class Release {
        final String version;
        final boolean prerelease;
        final String url;
        final String sha256;
        final String notes;

        Release(String version, boolean prerelease, String url, String sha256, String notes) {
            this.version = version;
            this.prerelease = prerelease;
            this.url = url;
            this.sha256 = sha256;
            this.notes = notes;
        }
    }

    /** GitHub was reached and the request stops here; carries the message the driver gets. */
    private static final class Refused extends java.io.IOException {
        final SuiteDownload.Failure failure;

        Refused(SuiteDownload.Failure failure, String detail) {
            super(detail);
            this.failure = failure;
        }
    }

    private OnlineSuiteRepository() {}

    static List<SuiteAppState> inspect(Context context) {
        return inspect(context, null);
    }

    /** {@code keep} is the verified APK an export still waits on; the purge has to spare it. */
    static List<SuiteAppState> inspect(Context context, File keep) {
        List<SuiteAppState> apps = check(context);
        synchronized (CACHE_LOCK) {
            Set<File> kept = new HashSet<>();
            if (keep != null) kept.add(keep.getAbsoluteFile());
            for (SuiteAppState app : apps) {
                // Again under the lock: the background download may just have finished one.
                markDownloaded(context, app);
                if (app.downloaded) kept.add(cachedApk(context, app).getAbsoluteFile());
            }
            purgeCachedApks(context, kept);
        }
        return apps;
    }

    /** The catalogue against GitHub, keeping every finished APK: the background download uses this one. */
    static List<SuiteAppState> check(Context context) {
        purgePartialApks(context);
        List<SuiteAppState> apps = SuiteCatalog.installed(context);
        ExecutorService pool = Executors.newFixedThreadPool(apps.size());
        List<Future<?>> checks = new ArrayList<>();
        try {
            for (SuiteAppState app : apps) {
                checks.add(pool.submit(() -> {
                    try {
                        readRelease(context, app);
                    } catch (Exception e) {
                        Log.w(TAG, "Release check failed for " + app.packageName, e);
                    }
                    markDownloaded(context, app);
                }));
            }
            for (Future<?> check : checks) {
                try { check.get(); }
                catch (Exception e) { Log.w(TAG, "Release check worker failed", e); }
            }
        } finally {
            pool.shutdownNow();
        }
        return apps;
    }

    static String releaseApi(String packageName) {
        if (!packageName.endsWith(SuiteCatalog.UNSTABLE_SUFFIX)) return RELEASE_APIS.get(packageName);
        // Suite apps publish their unstable build as the rolling pre-release tagged "unstable".
        String stable = packageName.substring(0,
                packageName.length() - SuiteCatalog.UNSTABLE_SUFFIX.length());
        String api = stable.startsWith("com.evsuite.") ? RELEASE_APIS.get(stable) : null;
        return api == null ? null : api.replace("/releases/latest", "/releases/tags/unstable");
    }

    /**
     * The owner's camera fork keeps its own version line: while it is installed the updates are the
     * fork's, or upstream's next release would replace it.
     */
    static String releaseApi(String packageName, String installedVersion) {
        return CAMERA.equals(packageName) && installedVersion != null
                && installedVersion.matches(CAMERA_FORK_VERSION) ? CAMERA_FORK_API : releaseApi(packageName);
    }

    private static void readRelease(Context context, SuiteAppState app) throws Exception {
        String api = releaseApi(app.packageName, app.installedVersion);
        if (api == null) return;
        String body;
        HttpURLConnection connection = connect(api);
        try {
            if (connection.getResponseCode() != 200) {
                Log.w(TAG, "Release check answered " + connection.getResponseCode() + " for " + app.packageName);
                return;
            }
            body = readText(connection.getInputStream());
        } finally { connection.disconnect(); }
        List<Release> releases = new ArrayList<>();
        if (app.thirdPartySigner == null) {
            addRelease(releases, new JSONObject(body), app);
        } else {
            JSONArray list = new JSONArray(body);
            for (int i = 0; i < list.length(); i++) addRelease(releases, list.getJSONObject(i), app);
            if (app.installedVersion != null) {
                String installed = SuiteApkSecurity.sha256(new File(context.getPackageManager()
                        .getApplicationInfo(app.packageName, 0).sourceDir));
                app.installedVersion = installedVersion(releases, installed, app.installedVersion);
            }
        }
        // A suite endpoint already answers the one channel its row stands for.
        Release latest = latest(releases, app.thirdPartySigner == null || app.betaEnabled);
        if (latest == null) return;
        app.localVersion = latest.version;
        app.downloadUrl = latest.url;
        app.sha256 = latest.sha256;
        app.prerelease = latest.prerelease;
        app.changelog = latest.notes;
        app.offerLocalVersion();
    }

    private static void addRelease(List<Release> releases, JSONObject release, SuiteAppState app) {
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) return;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "").toLowerCase(Locale.US);
            String url = asset.optString("browser_download_url", "");
            // A third party names its APK its own way.
            boolean wanted = app.beta ? isUnstableAsset(name)
                    : app.thirdPartySigner != null || isStableAsset(name);
            if (name.endsWith(".apk") && wanted && isAllowedUrl(url)) {
                String assetVersion = versionFromAssetName(name);
                String tagVersion = release.optString("tag_name", "").replaceFirst("^[vV]", "");
                String digest = asset.optString("digest", "");
                releases.add(new Release(assetVersion == null ? tagVersion : assetVersion,
                        release.optBoolean("prerelease"), url,
                        digest.startsWith("sha256:") ? digest.substring(7) : null,
                        limit(release.optString("body", ""), 6000)));
                return;
            }
        }
    }

    static Release latest(List<Release> releases, boolean prereleases) {
        Release latest = null;
        for (Release release : releases) {
            if (release.prerelease && !prereleases) continue;
            if (latest == null || VersionOrder.isNewer(release.version, latest.version)) latest = release;
        }
        return latest;
    }

    /**
     * The release the installed file is, or what the package says of itself when it is none of them.
     * MG4 Radio keeps the factory radio's version name and code in every release, so only the file
     * tells which one is installed.
     */
    static String installedVersion(List<Release> releases, String installedSha256, String versionName) {
        for (Release release : releases) {
            if (installedSha256.equals(release.sha256)) return release.version;
        }
        return versionName;
    }

    private static File cachedApk(Context context, SuiteAppState app) {
        return new File(new File(context.getCacheDir(), "suite-apks"), app.packageName + ".apk");
    }

    /**
     * Sees whether the offered APK already waits in the cache. With GitHub out of reach, what was
     * remembered at the download is the offer: it was fetched on Wi-Fi to be installed later.
     */
    private static void markDownloaded(Context context, SuiteAppState app) {
        String saved = SuiteCatalog.prefs(context).getString(KEY_DOWNLOADED + app.packageName, null);
        app.downloaded = false;
        if (saved == null || !cachedApk(context, app).isFile()) return;
        try {
            JSONObject record = new JSONObject(saved);
            String sha256 = record.getString("sha256");
            // Fetched before the driver switched the betas off.
            if (app.thirdPartySigner != null && !app.betaEnabled && record.optBoolean("prerelease")) return;
            if (app.downloadUrl == null) {
                app.localVersion = record.getString("version");
                app.changelog = record.optString("notes", "");
                app.sha256 = sha256;
                app.offerLocalVersion();
            }
            app.downloaded = sha256.equals(app.sha256) && app.isOffered();
        } catch (org.json.JSONException e) {
            Log.w(TAG, "Unreadable download record for " + app.packageName, e);
        }
    }

    private static void rememberDownload(Context context, SuiteAppState app) throws org.json.JSONException {
        if (app.sha256 == null) return;
        SuiteCatalog.prefs(context).edit().putString(KEY_DOWNLOADED + app.packageName, new JSONObject()
                .put("version", app.localVersion).put("sha256", app.sha256)
                .put("prerelease", app.prerelease)
                .put("notes", app.changelog).toString()).apply();
    }

    static SuiteDownload download(Context context, SuiteAppState app) {
        File target = cachedApk(context, app);
        File directory = target.getParentFile();
        // Unique: the driver may ask for the app the background is fetching.
        File temporary = new File(directory, app.packageName + "." + System.nanoTime() + ".tmp");
        try {
            if (app.sha256 != null && target.isFile()
                    && app.sha256.equals(SuiteApkSecurity.sha256(target))) {
                return verified(context, app, target);
            }
            // Offered from the cache alone, and the cached file is no longer the one remembered.
            if (app.downloadUrl == null) return SuiteDownload.failed(SuiteDownload.Failure.NETWORK);
            if (!directory.exists() && !directory.mkdirs()) {
                Log.w(TAG, "Cannot create the APK cache directory: " + directory);
                return SuiteDownload.failed(SuiteDownload.Failure.STORAGE);
            }
            HttpURLConnection connection = connect(app.downloadUrl);
            try {
                int status = connection.getResponseCode();
                if (status != 200) {
                    Log.w(TAG, "Asset request answered " + status + " for " + app.packageName);
                    return SuiteDownload.failed(SuiteDownload.Failure.SERVER, String.valueOf(status));
                }
                long total = 0;
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(temporary)) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        total += count;
                        if (total > MAX_APK_BYTES) {
                            return SuiteDownload.failed(SuiteDownload.Failure.TOO_LARGE);
                        }
                        output.write(buffer, 0, count);
                    }
                    output.getFD().sync();
                }
            } finally { connection.disconnect(); }
            if (app.sha256 != null && !app.sha256.equals(SuiteApkSecurity.sha256(temporary))) {
                return SuiteDownload.failed(SuiteDownload.Failure.REJECTED, "SHA-256");
            }
            synchronized (CACHE_LOCK) {
                Files.move(temporary.toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                SuiteDownload result = verified(context, app, target);
                if (result.file != null) rememberDownload(context, app);
                return result;
            }
        } catch (Refused e) {
            Log.w(TAG, "APK request refused for " + app.packageName, e);
            return SuiteDownload.failed(e.failure, e.getMessage());
        } catch (java.io.IOException e) {
            Log.w(TAG, "APK download failed for " + app.packageName, e);
            // A full or read-only cache reports itself as an IOException on the write.
            boolean storage = temporary.exists() || !directory.canWrite();
            return SuiteDownload.failed(
                    storage ? SuiteDownload.Failure.STORAGE : SuiteDownload.Failure.NETWORK,
                    e.getClass().getSimpleName());
        } catch (Exception e) {
            Log.w(TAG, "APK download failed for " + app.packageName, e);
            return SuiteDownload.failed(SuiteDownload.Failure.NETWORK, e.getClass().getSimpleName());
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    private static SuiteDownload verified(Context context, SuiteAppState app, File apk) {
        SuiteApkSecurity.Verdict verdict =
                SuiteApkSecurity.inspect(context, apk, app.packageName, app.thirdPartySigner);
        if (verdict.trusted) return SuiteDownload.of(apk);
        apk.delete();
        return SuiteDownload.failed(SuiteDownload.Failure.REJECTED, verdict.detail);
    }

    static void purgeCachedApks(Context context) {
        purgeCachedApks(context, new HashSet<>());
    }

    private static void purgeCachedApks(Context context, Set<File> keep) {
        File directory = new File(context.getCacheDir(), "suite-apks");
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".apk"));
        if (files == null) return;
        for (File file : files) {
            if (keep.contains(file.getAbsoluteFile())) continue;
            if (!file.delete()) Log.w(TAG, "Could not delete temporary suite APK: " + file.getName());
        }
    }

    /** The car powers off seconds after P: what a cut download left goes, a running one stays. */
    private static void purgePartialApks(Context context) {
        long now = System.currentTimeMillis();
        File[] files = new File(context.getCacheDir(), "suite-apks").listFiles(
                file -> file.getName().endsWith(".tmp") && now - file.lastModified() > STALE_TMP_MS);
        if (files == null) return;
        for (File file : files) {
            if (!file.delete()) Log.w(TAG, "Could not delete partial suite APK: " + file.getName());
        }
    }

    static boolean isAllowedUrl(String value) {
        try {
            URI uri = new URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
            String host = uri.getHost();
            return "api.github.com".equalsIgnoreCase(host)
                    || "github.com".equalsIgnoreCase(host)
                    || "objects.githubusercontent.com".equalsIgnoreCase(host)
                    || "release-assets.githubusercontent.com".equalsIgnoreCase(host);
        } catch (Exception ignored) { return false; }
    }

    /** Every suite release ships its stable APK as {@code <App>-stable-<version>.apk}. */
    static boolean isStableAsset(String name) {
        return !name.contains("unstable") && (name.contains("stable") || name.contains("release"));
    }

    /** The unstable pre-release ships {@code <App>-unstable-<version>.<build>.apk}. */
    static boolean isUnstableAsset(String name) {
        return name.contains("-unstable-");
    }

    static String versionFromAssetName(String name) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("[-_](\\d[0-9.]*)\\.apk$", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(name);
        return matcher.find() ? matcher.group(1) : null;
    }

    /**
     * The final answer behind GitHub's redirects, followed by hand so that every hop passes the
     * host allowlist. A renamed repository answers its API with one, not only the APK downloads.
     */
    private static HttpURLConnection connect(String address) throws Exception {
        URL current = new URL(address);
        for (int redirect = 0; redirect < 6; redirect++) {
            if (!isAllowedUrl(current.toString())) throw new Refused(SuiteDownload.Failure.BLOCKED_URL, null);
            HttpURLConnection connection = open(current);
            int status = connection.getResponseCode();
            if (status < 300 || status > 399) return connection;
            String location = connection.getHeaderField("Location");
            connection.disconnect();
            if (location == null) {
                throw new Refused(SuiteDownload.Failure.SERVER, status + " without Location");
            }
            current = current.toURI().resolve(location).toURL();
        }
        throw new Refused(SuiteDownload.Failure.SERVER, "too many redirects");
    }

    private static HttpURLConnection open(URL url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "EVLauncher-Android");
        return connection;
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String readText(InputStream input) throws Exception {
        try (InputStream source = input;
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = source.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
