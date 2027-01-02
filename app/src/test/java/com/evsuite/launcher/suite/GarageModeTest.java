package com.evsuite.launcher.suite;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GarageModeTest {
    @Test public void enterAndExitSetTheState() {
        assertTrue(GarageMode.after("enter", false));
        assertTrue(GarageMode.after("enter", true));
        assertFalse(GarageMode.after("exit", true));
        assertFalse(GarageMode.after("exit", false));
    }

    @Test public void statusUnknownAndMissingCommandsChangeNothing() {
        for (String command : new String[]{"status", "later", "", null}) {
            assertTrue(GarageMode.after(command, true));
            assertFalse(GarageMode.after(command, false));
        }
    }

    /** The names other developers rely on: a rename would silently cut this app off. */
    @Test public void thePublicProtocolIsPinned() throws Exception {
        assertEquals("garage.intent.action.GARAGE_MODE", GarageMode.ACTION);
        assertEquals("command", GarageMode.EXTRA_COMMAND);
        assertEquals("from", GarageMode.EXTRA_FROM);
        assertEquals(0, GarageMode.NO_ANSWER);
        assertEquals(1, GarageMode.ON);
        assertEquals(2, GarageMode.OFF);
        String manifest = new String(Files.readAllBytes(
                Paths.get("src/main/AndroidManifest.xml")), StandardCharsets.UTF_8);
        assertTrue(manifest.contains("\"" + GarageMode.ACTION + "\""));
    }

    /** Service mode used to disable MG4Link, the 360 camera and the radio with the suite. */
    @Test public void nothingDisablesAnotherAppAnyMore() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/evsuite/launcher/suite/GarageMode.java")), StandardCharsets.UTF_8);
        int call = source.indexOf("setApplicationEnabledSetting(");
        assertTrue(call > 0);
        assertEquals(call, source.lastIndexOf("setApplicationEnabledSetting("));
        assertTrue(source.substring(call, call + 200).contains("COMPONENT_ENABLED_STATE_DEFAULT"));
    }
}
