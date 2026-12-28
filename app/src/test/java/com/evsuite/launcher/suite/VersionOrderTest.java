package com.evsuite.launcher.suite;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VersionOrderTest {
    @Test public void onlyHigherVersionCodeIsUpgrade() {
        assertTrue(VersionOrder.isUpgrade(11, 10));
        assertFalse(VersionOrder.isUpgrade(10, 10));
        assertFalse(VersionOrder.isUpgrade(9, 10));
    }

    @Test public void releaseVersionsAreComparedNumerically() {
        assertTrue(VersionOrder.isNewer("v1.10.0", "1.9.9"));
        assertFalse(VersionOrder.isNewer("1.4.0", "1.4"));
        assertFalse(VersionOrder.isNewer("1.3.9", "1.4.0"));
    }

    @Test public void aFinalReleaseFollowsItsBetas() {
        assertTrue(VersionOrder.isNewer("2.3.2", "2.3.2-beta5"));
        assertFalse(VersionOrder.isNewer("2.3.1", "2.3.2-beta5"));
        assertTrue(VersionOrder.isNewer("1.6.6-beta.11", "1.6.6-beta.9"));
        assertTrue(VersionOrder.isNewer("0.9.10-malys.74", "0.9.10-malys.73"));
        assertFalse(VersionOrder.isNewer("0.9.10-malys.74", "0.9.10-malys.74"));
    }

    /** The suite's own unstable builds name themselves "-unstable", their release asset does not. */
    @Test public void anUnstableBuildIsNotOfferedItself() {
        assertFalse(VersionOrder.isNewer("2.28.0.117", "2.28.0.117-unstable"));
        assertTrue(VersionOrder.isNewer("2.28.0.118", "2.28.0.117-unstable"));
    }
}
