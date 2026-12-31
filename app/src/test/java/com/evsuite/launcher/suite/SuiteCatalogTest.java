package com.evsuite.launcher.suite;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SuiteCatalogTest {
    /** EVProfile is frozen (2026-10-24): the suite manager no longer offers it. */
    @Test public void doesNotListEvProfile() {
        assertFalse(packages().contains("com.evsuite.profile"));
        assertNull(OnlineSuiteRepository.releaseApi("com.evsuite.profile"));
    }

    /** Back in the catalogue on the owner's request (2026-12-31), stable and unstable. */
    @Test public void listsEvChargePilot() {
        assertTrue(packages().contains("com.evsuite.chargepilot"));
        assertEquals("https://api.github.com/repos/malys/EVChargePilot/releases/tags/unstable",
                OnlineSuiteRepository.releaseApi("com.evsuite.chargepilot.unstable"));
    }

    @Test public void everyCatalogueEntryHasAReleaseEndpoint() {
        for (String packageName : packages()) {
            assertNotNull(packageName, OnlineSuiteRepository.releaseApi(packageName));
        }
    }

    /** Only the third-party apps escape the suite key, and only for the pinned certificate. */
    @Test public void onlyThirdPartyAppsArePinnedToTheAospKey() {
        List<String> thirdParty = java.util.Arrays.asList(
                "com.allgo.app.androidauto", "com.drivehub.kamera", "com.saicmotor.radio");
        for (SuiteAppState app : SuiteCatalog.apps()) {
            if (thirdParty.contains(app.packageName)) {
                assertEquals(SuiteCatalog.AOSP_TEST_SIGNER, app.thirdPartySigner);
            } else {
                assertNull(app.packageName, app.thirdPartySigner);
            }
        }
    }

    @Test public void everyEntryHasTheBetaSwitch() {
        for (SuiteAppState app : SuiteCatalog.apps()) assertTrue(app.packageName, app.canOfferBeta());
    }

    /** The camera publishes only prereleases: on until the driver says otherwise. */
    @Test public void onlyTheCameraStartsWithBetasOn() {
        java.util.Set<String> none = java.util.Collections.emptySet();
        java.util.Set<String> camera = java.util.Collections.singleton("com.drivehub.kamera");
        assertEquals(camera, SuiteCatalog.betaPackages(none, none));
        assertEquals(none, SuiteCatalog.betaPackages(none, camera));
    }

    /** A beta row follows its suite row; a third-party beta stays in the app's own row. */
    @Test public void betaAddsTheUnstableBuildNextToTheStableApp() {
        java.util.Set<String> on = new java.util.HashSet<>(java.util.Arrays.asList(
                "com.evsuite.tasker", "com.allgo.app.androidauto"));
        List<String> names = new java.util.ArrayList<>();
        for (SuiteAppState app : SuiteCatalog.apps(on)) {
            names.add(app.packageName);
            assertEquals(app.packageName, on.contains(app.packageName), app.betaEnabled);
        }
        int stable = names.indexOf("com.evsuite.tasker");
        assertEquals("com.evsuite.tasker.unstable", names.get(stable + 1));
        assertFalse(names.contains("com.allgo.app.androidauto.unstable"));
        assertEquals(SuiteCatalog.apps().size() + 1, names.size());
    }

    @Test public void betaOffByDefault() {
        for (SuiteAppState app : SuiteCatalog.apps(java.util.Collections.emptySet())) {
            assertFalse(app.packageName, app.beta || app.betaEnabled);
        }
    }

    @Test public void unstableBuildsReadTheRollingPreRelease() {
        assertEquals("https://api.github.com/repos/malys/EVTasker/releases/tags/unstable",
                OnlineSuiteRepository.releaseApi("com.evsuite.tasker.unstable"));
        assertNull(OnlineSuiteRepository.releaseApi("com.allgo.app.androidauto.unstable"));
        assertNull(OnlineSuiteRepository.releaseApi("com.evsuite.unknown.unstable"));
    }

    private static List<String> packages() {
        List<SuiteAppState> apps = SuiteCatalog.apps();
        List<String> names = new java.util.ArrayList<>();
        for (SuiteAppState app : apps) names.add(app.packageName);
        return names;
    }
}
