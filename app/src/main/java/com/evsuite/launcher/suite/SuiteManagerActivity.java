package com.evsuite.launcher.suite;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.evsuite.launcher.AppLauncher;
import com.evsuite.launcher.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;

/**
 * Release check on opening and on Refresh; updates may already wait in the cache
 * ({@link SuiteAutoDownload}). A confirmed download installs itself where the build holds
 * INSTALL_PACKAGES ({@link SuiteInstaller}); otherwise the verified APK is exported for a manual
 * install, as before.
 */
public final class SuiteManagerActivity extends AppCompatActivity {
    private static final String TAG = "SuiteManager";
    /** The document picker covers this activity: the system may recreate us before the result. */
    private static final String STATE_PENDING_APK = "pending_apk";
    private static final String APK_MIME = "application/vnd.android.package-archive";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private RecyclerView list;
    private TextView repositoryStatus;
    private TextView garageButton;
    private File pendingApk;
    private final ActivityResultLauncher<String> saveApk = registerForActivityResult(
            new ActivityResultContracts.CreateDocument(APK_MIME),
            this::copyPendingApk);
    private final ActivityResultLauncher<String> askStorage = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) refresh();
                // The list is usable without it; only the Downloads clean-up is missing.
                else Toast.makeText(this, R.string.suite_downloads_refused, Toast.LENGTH_LONG).show();
            });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_suite_manager);
        list = findViewById(R.id.suite_app_list);
        repositoryStatus = findViewById(R.id.suite_repository_status);
        list.setLayoutManager(new LinearLayoutManager(this));
        findViewById(R.id.suite_back_button).setOnClickListener(v -> finish());
        findViewById(R.id.suite_refresh_button).setOnClickListener(v -> refresh());
        garageButton = findViewById(R.id.suite_garage_button);
        garageButton.setOnClickListener(v -> toggleGarageMode());
        if (savedInstanceState != null) {
            String path = savedInstanceState.getString(STATE_PENDING_APK);
            if (path != null) pendingApk = new File(path);
        }
        refresh();
        if (savedInstanceState == null && DownloadsCleaner.supported() && !DownloadsCleaner.allowed(this)) {
            askStorage.launch(DownloadsCleaner.PERMISSION);
        }
    }

    /** Another app may have changed it while this screen was behind. */
    @Override protected void onResume() {
        super.onResume();
        showGarageState();
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pendingApk != null) outState.putString(STATE_PENDING_APK, pendingApk.getAbsolutePath());
    }

    private void refresh() {
        repositoryStatus.setText(R.string.suite_loading);
        File keep = pendingApk;
        executor.execute(() -> {
            int cleaned = DownloadsCleaner.clean(this);
            java.util.List<SuiteAppState> apps = SuiteRepository.inspect(this, keep);
            runOnUiThread(() -> render(apps, cleaned));
        });
    }

    private void render(java.util.List<SuiteAppState> apps, int cleaned) {
        if (isFinishing() || isDestroyed()) return;
        repositoryStatus.setText(cleaned > 0 ? getString(R.string.suite_downloads_cleaned, cleaned)
                : getString(R.string.suite_online_ready));
        showGarageState();
        list.setAdapter(new SuiteAppAdapter(apps, new SuiteAppAdapter.Listener() {
            @Override public void onAction(SuiteAppState app) { SuiteManagerActivity.this.onAction(app); }
            @Override public void onBeta(SuiteAppState app) {
                SuiteCatalog.setBeta(SuiteManagerActivity.this, app.packageName, !app.betaEnabled);
                refresh();
            }
        }));
    }

    private boolean garageActive() {
        return GarageMode.isOn(this) || GarageMode.anyLeftDisabled(this);
    }

    private void showGarageState() {
        garageButton.setText(garageActive() ? R.string.garage_mode_leave : R.string.garage_mode_enter);
    }

    /** Asks every MG4 app to follow, and shows what each one answered. */
    private void toggleGarageMode() {
        boolean enter = !garageActive();
        GarageMode.set(this, enter);
        if (!enter && GarageMode.enableLeftDisabled(this) > 0) {
            Toast.makeText(this, R.string.garage_mode_enable_refused, Toast.LENGTH_LONG).show();
        }
        java.util.Map<String, Integer> states = new java.util.LinkedHashMap<>();
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(enter ? R.string.garage_mode_on : R.string.garage_mode_off)
                .setMessage("")
                .setPositiveButton(android.R.string.ok, null)
                .create();
        states.putAll(GarageMode.request(this, enter ? GarageMode.ENTER : GarageMode.EXIT,
                (packageName, state) -> {
                    states.put(packageName, state);
                    if (dialog.isShowing()) dialog.setMessage(garageAnswers(states));
                }));
        dialog.show();
        dialog.setMessage(garageAnswers(states));
        refresh();
    }

    private String garageAnswers(java.util.Map<String, Integer> states) {
        if (states.isEmpty()) return getString(R.string.garage_mode_no_app);
        StringBuilder text = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> app : states.entrySet()) {
            if (text.length() > 0) text.append('\n');
            text.append(appLabel(app.getKey())).append(": ").append(getString(garageAnswer(app.getValue())));
        }
        return text.toString();
    }

    private CharSequence appLabel(String packageName) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(packageName, 0));
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    private static int garageAnswer(int state) {
        switch (state) {
            case GarageMode.ON: return R.string.garage_answer_on;
            case GarageMode.OFF: return R.string.garage_answer_off;
            case GarageMode.WAITING: return R.string.garage_answer_waiting;
            case GarageMode.UNSUPPORTED: return R.string.garage_answer_unsupported;
            default: return R.string.garage_answer_none;
        }
    }

    private void onAction(SuiteAppState app) {
        if (app.action == SuiteAppState.Action.OPEN) {
            if (!AppLauncher.launch(this, app.packageName)) Toast.makeText(this,
                    app.packageName, Toast.LENGTH_SHORT).show();
            return;
        }
        String notes = app.changelog == null || app.changelog.trim().isEmpty()
                ? getString(R.string.suite_no_release_notes) : app.changelog;
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.suite_release_notes, app.localVersion))
                .setMessage(notes + "\n\n" + getString(SuiteInstaller.available(this)
                        ? R.string.suite_auto_install_help : R.string.suite_manual_install_help))
                .setNegativeButton(R.string.suite_cancel, null)
                .setPositiveButton(app.downloaded
                        ? R.string.suite_confirm_install : R.string.suite_confirm_download, (dialog, which) -> download(app))
                .show();
    }

    private void download(SuiteAppState app) {
        repositoryStatus.setText(getString(R.string.suite_downloading, app.name));
        String fileName = safeFileName(app);
        executor.execute(() -> {
            SuiteDownload result = SuiteRepository.download(this, app);
            File apk = result.file;
            if (apk != null && SuiteInstaller.available(this)) {
                runOnUiThread(() -> repositoryStatus.setText(getString(R.string.suite_installing, app.name)));
                String failure = SuiteInstaller.install(this, apk, app);
                if (failure == null) {
                    apk.delete();
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        repositoryStatus.setText(getString(R.string.suite_install_done, app.name));
                        refresh();
                    });
                    return;
                }
                // Refused by the platform: the manual export below still gets the update in.
                Log.w(TAG, "Direct install refused, exporting instead: " + failure);
            }
            // Head units often ship no document picker, so write straight into the public
            // Downloads folder and keep the picker as the fallback.
            boolean exported = apk != null && saveToDownloads(apk, fileName);
            if (exported) apk.delete();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (apk == null) {
                    repositoryStatus.setText(failureMessage(result));
                    return;
                }
                if (exported) {
                    repositoryStatus.setText(R.string.suite_download_saved);
                    return;
                }
                pendingApk = apk;
                repositoryStatus.setText(R.string.suite_choose_destination);
                try {
                    saveApk.launch(fileName);
                } catch (ActivityNotFoundException e) {
                    // A head unit without a document picker: say so instead of crashing home.
                    Log.w(TAG, "No document picker to export the APK", e);
                    pendingApk = null;
                    apk.delete();
                    repositoryStatus.setText(R.string.suite_no_file_picker);
                }
            });
        });
    }

    /** Naming the cause is what makes a failed update reportable from the car. */
    private String failureMessage(SuiteDownload result) {
        String message = getString(result.failure.messageId);
        return result.detail == null ? message : message + " (" + result.detail + ")";
    }

    /** Writes the verified APK into the public Downloads collection without any picker. */
    private boolean saveToDownloads(File source, String fileName) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, APK_MIME);
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        // Stays invisible to other apps until the copy is complete.
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri item = null;
        try {
            item = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (item == null) return false;
            if (!copy(source, item)) {
                resolver.delete(item, null, null);
                return false;
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            resolver.update(item, values, null, null);
            return true;
        } catch (Exception e) {
            // Falling back to the picker is the point; logcat carries the actual cause.
            Log.w(TAG, "Direct save to Downloads failed", e);
            if (item != null) {
                try { resolver.delete(item, null, null); } catch (Exception ignored) { }
            }
            return false;
        }
    }

    private String safeFileName(SuiteAppState app) {
        String version = app.localVersion == null ? "latest"
                : app.localVersion.replaceAll("[^0-9A-Za-z._-]", "_");
        return app.name.replaceAll("[^0-9A-Za-z._-]", "-") + "-" + version + ".apk";
    }

    private void copyPendingApk(Uri destination) {
        File source = pendingApk;
        pendingApk = null;
        if (destination == null) {
            if (source != null) source.delete();
            repositoryStatus.setText(R.string.suite_online_ready);
            return;
        }
        if (source == null || !source.isFile()) {
            Log.w(TAG, "Export destination chosen but the verified APK is gone");
            repositoryStatus.setText(R.string.suite_save_failed);
            return;
        }
        executor.execute(() -> {
            boolean saved;
            try {
                saved = copy(source, destination);
            } finally {
                source.delete();
            }
            runOnUiThread(() -> repositoryStatus.setText(saved
                    ? R.string.suite_download_saved : R.string.suite_save_failed));
        });
    }

    private boolean copy(File source, Uri destination) {
        // "wt" truncates: "w" alone can leave the tail of a larger existing file behind.
        try (FileInputStream input = new FileInputStream(source);
             OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
            if (output == null) throw new java.io.IOException("No destination stream");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
            return true;
        } catch (Exception e) {
            // The user-facing message stays generic; logcat carries the actual cause.
            Log.w(TAG, "APK export failed", e);
            return false;
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        // Keep the verified APK when the system only recreates us behind the picker; the
        // restored instance still has to copy it. The cache purge cleans it up otherwise.
        if (pendingApk != null && isFinishing()) pendingApk.delete();
        executor.shutdownNow();
    }
}
