package com.evsuite.launcher.suite;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OnlineSuiteRepositoryTest {
    @Test public void allowsOnlyHttpsGithubReleaseHosts() {
        assertTrue(OnlineSuiteRepository.isAllowedUrl("https://api.github.com/repos/malys/example/releases/latest"));
        assertTrue(OnlineSuiteRepository.isAllowedUrl("https://release-assets.githubusercontent.com/file"));
        assertFalse(OnlineSuiteRepository.isAllowedUrl("http://github.com/file.apk"));
        assertFalse(OnlineSuiteRepository.isAllowedUrl("https://github.com.attacker.example/file.apk"));
        assertFalse(OnlineSuiteRepository.isAllowedUrl("file:///sdcard/file.apk"));
    }

    @Test public void acceptsTheStableAssetOfEverySuiteRelease() {
        assertTrue(OnlineSuiteRepository.isStableAsset("evprofile-stable-3.0.0.apk"));
        assertTrue(OnlineSuiteRepository.isStableAsset("evtasker-stable-2.1.0.apk"));
        assertFalse(OnlineSuiteRepository.isStableAsset("evprofile-unstable-3.0.0.1.apk"));
        assertFalse(OnlineSuiteRepository.isStableAsset("evprofile-3.0.0.apk"));
    }

    @Test public void readsVersionOnlyFromVersionedApkName() {
        assertEquals("1.4.12", OnlineSuiteRepository.versionFromAssetName("EVTasker-stable-1.4.12.apk"));
        assertEquals("2.2.7", OnlineSuiteRepository.versionFromAssetName("mg4link_2.2.7.apk"));
        assertNull(OnlineSuiteRepository.versionFromAssetName("EVTasker-stable.apk"));
        assertNull(OnlineSuiteRepository.versionFromAssetName("EVTasker-stable-1.4.12.zip"));
    }

    @Test public void prereleasesAreOfferedOnlyWhereAsked() {
        List<OnlineSuiteRepository.Release> releases = Arrays.asList(
                release("0.9.10", true, "aa"), release("0.9.9", true, "bb"), release("0.8.14", false, "cc"));
        assertEquals("0.9.10", OnlineSuiteRepository.latest(releases, true).version);
        assertEquals("0.8.14", OnlineSuiteRepository.latest(releases, false).version);
        assertNull(OnlineSuiteRepository.latest(releases.subList(0, 2), false));
        // MG4Link: the APK name carries no readable version for a beta, the tag does.
        assertNull(OnlineSuiteRepository.versionFromAssetName("mg4link_2.3.3-beta5.apk"));
        List<OnlineSuiteRepository.Release> link = Arrays.asList(
                release("2.3.3-beta4", true, "aa"), release("2.3.3-beta5", true, "bb"), release("2.3.2", false, "cc"));
        assertEquals("2.3.3-beta5", OnlineSuiteRepository.latest(link, true).version);
        assertEquals("2.3.2", OnlineSuiteRepository.latest(link, false).version);
        assertFalse(VersionOrder.isNewer("2.3.2", "2.3.3-beta5"));
    }

    /** MG4 Radio says A9_Radio_V1.0.0.115 in every release: only the file tells them apart. */
    @Test public void theInstalledReleaseIsRecognisedByItsFile() {
        List<OnlineSuiteRepository.Release> releases = Arrays.asList(
                release("1.6.6-beta.11", true, "aa"), release("1.6.5", false, "bb"), release("1.6.4", false, null));
        String factory = "A9_Radio_V1.0.0.115";
        assertEquals("1.6.5", OnlineSuiteRepository.installedVersion(releases, "bb", factory));
        assertEquals(factory, OnlineSuiteRepository.installedVersion(releases, "ff", factory));
        assertTrue(VersionOrder.isNewer("1.6.5", factory));
    }

    @Test public void theCameraForkFollowsItsOwnReleases() {
        String upstream = OnlineSuiteRepository.releaseApi("com.drivehub.kamera");
        assertEquals(upstream, OnlineSuiteRepository.releaseApi("com.drivehub.kamera", null));
        assertEquals(upstream, OnlineSuiteRepository.releaseApi("com.drivehub.kamera", "0.9.10"));
        for (String fork : Arrays.asList("0.9.10-malys.73", "0.9.9.72")) {
            assertTrue(fork, OnlineSuiteRepository.releaseApi("com.drivehub.kamera", fork)
                    .contains("/malys/MG4-360-Camera-App/"));
            assertTrue(fork, VersionOrder.isNewer("0.9.10-malys.74", fork));
        }
    }

    private static OnlineSuiteRepository.Release release(String version, boolean prerelease, String sha256) {
        return new OnlineSuiteRepository.Release(version, prerelease, "https://github.com/x.apk", sha256, "");
    }

    @Test public void unstableAssetPattern() {
        assertTrue(OnlineSuiteRepository.isUnstableAsset("evtasker-unstable-2.28.0.117.apk"));
        assertFalse(OnlineSuiteRepository.isUnstableAsset("evtasker-stable-2.28.0.apk"));
        assertEquals("2.28.0.117",
                OnlineSuiteRepository.versionFromAssetName("evtasker-unstable-2.28.0.117.apk"));
    }
}
