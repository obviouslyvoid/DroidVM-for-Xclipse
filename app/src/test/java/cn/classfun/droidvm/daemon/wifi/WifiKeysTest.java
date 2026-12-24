// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.daemon.wifi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public final class WifiKeysTest {
    // IEEE 802.11 test vector for the passphrase mapping.
    private static final String KEY = "f42c6fc52df0ebef9ebb4b90b38a5f902e83fe1b135a70e23aed762e9710a12e";
    private static final byte[] SSID = bytes("IEEE");

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void derivesTheStandardVector() {
        assertEquals(KEY, WifiRadioHelper.hex(WifiKeys.derive(bytes("password"), SSID)));
    }

    @Test
    public void matchesSavedPasswordAndSavedKey() {
        var key = WifiRadioHelper.unhex(KEY);
        assertTrue(WifiKeys.matches("\"password\"", SSID, false, key));
        assertFalse(WifiKeys.matches("\"passw0rd\"", SSID, false, key));
        assertFalse(WifiKeys.matches("\"password\"", bytes("other"), false, key));
        assertTrue(WifiKeys.matches(KEY.toUpperCase(java.util.Locale.ROOT), SSID, false, key));
        assertTrue(WifiKeys.matches("\"password\"", SSID, true, bytes("password")));
        assertFalse(WifiKeys.matches(KEY, SSID, true, bytes("password")));
    }
}
