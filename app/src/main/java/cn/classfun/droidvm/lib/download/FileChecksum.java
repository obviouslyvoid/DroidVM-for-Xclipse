// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.lib.download;

import static cn.classfun.droidvm.lib.utils.StringUtils.fmt;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Compares a downloaded file with the SHA-256 its source publishes. */
final class FileChecksum {
    private static final int BUFFER = 65536;

    private FileChecksum() {
    }

    /** Runs between blocks; throwing ends the read, which takes a while on a large image. */
    interface Checkpoint {
        void check() throws IOException;
    }

    /**
     * True when {@code file} has the {@code expected} digest, or when none was published. A
     * published value that is not a digest at all matches nothing.
     */
    static boolean matches(
        @NonNull File file, @Nullable String expected, @NonNull Checkpoint checkpoint
    ) throws IOException, NoSuchAlgorithmException {
        if (expected == null || expected.trim().isEmpty()) return true;
        return sha256(file, checkpoint).equalsIgnoreCase(expected.trim());
    }

    @NonNull
    private static String sha256(
        @NonNull File file, @NonNull Checkpoint checkpoint
    ) throws IOException, NoSuchAlgorithmException {
        var digest = MessageDigest.getInstance("SHA-256");
        try (var in = new FileInputStream(file)) {
            var buf = new byte[BUFFER];
            int n;
            while ((n = in.read(buf)) != -1) {
                checkpoint.check();
                digest.update(buf, 0, n);
            }
        }
        var hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(fmt("%02x", b));
        return hex.toString();
    }
}
