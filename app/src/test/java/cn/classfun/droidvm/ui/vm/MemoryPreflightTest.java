// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.vm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import cn.classfun.droidvm.lib.store.base.DataItem;
import cn.classfun.droidvm.lib.store.vm.VMConfig;
import cn.classfun.droidvm.lib.store.vm.VMScreenConfig;

public final class MemoryPreflightTest {
    private static final long TESTED_PHONE_KB = 7377328;

    private static DataItem vm(long memoryMb, String mode, long barMb) {
        var item = VMConfig.createWithCustomizeDefaults(null).item;
        item.set("backend", "crosvm");
        item.set("gpu_backend", "gpu_virglrenderer");
        item.set("gpu_mode", mode);
        item.set("gpu_venus_pool_mb", barMb);
        item.set("memory_mb", memoryMb);
        VMScreenConfig.of(item, VMScreenConfig.ID_GPU0).setEnabled(true);
        return item;
    }

    private static boolean warns(DataItem item) {
        return MemoryPreflight.largerThanTested(MemoryPreflight.vmMb(item, true), TESTED_PHONE_KB);
    }

    @Test
    public void testedSetupIsSilent() {
        var item = vm(3072, "vulkan", 512);
        assertEquals(3584, MemoryPreflight.vmMb(item, true));
        assertFalse(warns(item));
        assertFalse(warns(vm(2048, "vulkan", 512)));
    }

    @Test
    public void fourGigabytesInTotalIsReported() {
        assertTrue(MemoryPreflight.largerThanTested(4096, TESTED_PHONE_KB));
        assertTrue(warns(vm(3584, "vulkan", 512)));
        assertTrue(warns(vm(3072, "vulkan", 1024)));
        assertTrue(warns(vm(4096, "opengl", 512)));
    }

    @Test
    public void onlyRoundingIsAllowedOnTop() {
        assertFalse(MemoryPreflight.largerThanTested(3600, TESTED_PHONE_KB));
        assertTrue(MemoryPreflight.largerThanTested(3712, TESTED_PHONE_KB));
    }

    @Test
    public void theShareCountsAndNotTheSize() {
        assertFalse(MemoryPreflight.largerThanTested(7168, TESTED_PHONE_KB * 2));
        assertTrue(MemoryPreflight.largerThanTested(3584, TESTED_PHONE_KB / 2));
    }

    @Test
    public void unknownFiguresAreSilent() {
        assertFalse(MemoryPreflight.largerThanTested(4096, 0));
        assertFalse(MemoryPreflight.largerThanTested(4096, -1));
        assertFalse(MemoryPreflight.largerThanTested(0, TESTED_PHONE_KB));
        var item = vm(8192, "vulkan", 512);
        item.set("memory_auto", true);
        assertFalse(warns(item));
    }

    @Test
    public void barIsSizedAsTheDaemonDoes() {
        assertEquals(1024 + 128, MemoryPreflight.vmMb(vm(1024, "vulkan", 0), true));
        assertEquals(1024 + 512, MemoryPreflight.vmMb(vm(1024, "vulkan", 300), true));
        assertEquals(1024 + 1024, MemoryPreflight.vmMb(vm(1024, "vulkan", 4096), true));
        assertEquals(1024, MemoryPreflight.vmMb(vm(1024, "opengl", 512), true));
        assertEquals(1024, MemoryPreflight.vmMb(vm(1024, "vulkan", 512), false));
        var qemu = vm(1024, "vulkan", 512);
        qemu.set("backend", "qemu");
        assertEquals(1024, MemoryPreflight.vmMb(qemu, true));
    }
}
