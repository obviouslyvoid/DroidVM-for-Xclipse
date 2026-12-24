// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.lib.data;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SocIdentityTest {
    @Test
    public void radvXclipseCoversTheListedGpus() {
        for (var model : new String[]{"530", "540", "550", "920", "940", "950", "960"})
            assertTrue(model, SocIdentity.radvXclipseSupports("Samsung Xclipse " + model)); // concat-ok
        assertFalse(SocIdentity.radvXclipseSupports("Samsung Xclipse 910"));
        assertFalse(SocIdentity.radvXclipseSupports("Samsung Xclipse 9400"));
    }

    @Test
    public void anUnknownGpuIsNotRuledOut() {
        assertTrue(SocIdentity.radvXclipseSupports(""));
        assertTrue(SocIdentity.radvXclipseSupports("sgpu"));
    }
}
