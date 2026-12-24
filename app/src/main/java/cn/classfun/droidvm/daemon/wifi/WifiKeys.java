// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.daemon.wifi;

import androidx.annotation.NonNull;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Compares the key a guest offers with the one Android saved. */
final class WifiKeys {
    private static final int ROUNDS = 4096;
    private static final int KEY_BYTES = 32;

    private WifiKeys() {
    }

    /**
     * @param saved WifiConfiguration.preSharedKey: a password in quotes, or a hexadecimal key
     * @param password whether {@code key} is the password itself (WPA3) or the key derived from it
     */
    static boolean matches(@NonNull String saved, @NonNull byte[] ssid, boolean password, @NonNull byte[] key) {
        var quoted = saved.length() >= 2 && saved.startsWith("\"") && saved.endsWith("\"");
        if (!quoted) return !password && saved.equalsIgnoreCase(WifiRadioHelper.hex(key));
        var text = saved.substring(1, saved.length() - 1).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(password ? text : derive(text, ssid), key);
    }

    /** The WPA2 key of a password: PBKDF2-HMAC-SHA1, 4096 rounds, with the network's name as salt. */
    @NonNull
    static byte[] derive(@NonNull byte[] password, @NonNull byte[] ssid) {
        try {
            var mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(password.length == 0 ? new byte[1] : password, "HmacSHA1"));
            var key = new byte[KEY_BYTES];
            for (int block = 1, at = 0; at < KEY_BYTES; block++) {
                mac.update(ssid);
                var round = mac.doFinal(new byte[]{0, 0, 0, (byte) block});
                var sum = round.clone();
                for (int i = 1; i < ROUNDS; i++) {
                    round = mac.doFinal(round);
                    for (int j = 0; j < sum.length; j++) sum[j] ^= round[j];
                }
                for (int j = 0; j < sum.length && at < KEY_BYTES; j++) key[at++] = sum[j];
            }
            return key;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
