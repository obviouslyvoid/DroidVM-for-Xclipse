// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.lib.download;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

public final class FileChecksumTest {
    /** SHA-256 of "abc". */
    private static final String ABC =
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();
    private File file;

    @Before
    public void write() throws Exception {
        file = folder.newFile("image.part");
        Files.write(file.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
    }

    private boolean matches(String expected) throws Exception {
        return FileChecksum.matches(file, expected, () -> { });
    }

    @Test
    public void rightDigestMatchesInAnyCase() throws Exception {
        assertTrue(matches(ABC));
        assertTrue(matches(ABC.toUpperCase(Locale.ROOT)));
    }

    @Test
    public void changedFileDoesNotMatch() throws Exception {
        Files.write(file.toPath(), "abd".getBytes(StandardCharsets.UTF_8));
        assertFalse(matches(ABC));
        Files.write(file.toPath(), new byte[0]);
        assertFalse(matches(ABC));
    }

    @Test
    public void missingChecksumIsAccepted() throws Exception {
        assertTrue(matches(null));
        assertTrue(matches(""));
        assertTrue(matches(" "));
    }

    @Test
    public void malformedChecksumIsNotTreatedAsMissing() throws Exception {
        assertFalse(matches("ba7816bf"));
    }

    @Test
    public void cancellingStopsTheRead() {
        assertThrows(IOException.class, () -> FileChecksum.matches(file, ABC, () -> {
            throw new IOException("cancelled");
        }));
    }
}
