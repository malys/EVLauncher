package com.evsuite.launcher.suite;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DownloadsCleanerTest {
    @Test public void olderThanTheInstalledAppGoes() {
        assertTrue(DownloadsCleaner.isObsolete(29, 30, false));
    }

    @Test public void theInstalledFileItselfGoes() {
        assertTrue(DownloadsCleaner.isObsolete(30, 30, true));
    }

    @Test public void anUpdateStillToInstallStays() {
        assertFalse(DownloadsCleaner.isObsolete(31, 30, false));
        // MG4 Radio: same version code, another release.
        assertFalse(DownloadsCleaner.isObsolete(30, 30, false));
    }
}
