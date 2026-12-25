// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.vm;

import static cn.classfun.droidvm.lib.store.enums.Enums.optEnum;

import android.app.ActivityManager;
import android.content.Context;

import androidx.annotation.NonNull;

import cn.classfun.droidvm.lib.store.base.DataItem;
import cn.classfun.droidvm.lib.store.vm.GpuApi;
import cn.classfun.droidvm.lib.store.vm.GpuBackend;
import cn.classfun.droidvm.lib.store.vm.GpuMode;
import cn.classfun.droidvm.lib.store.vm.VMBackend;
import cn.classfun.droidvm.lib.store.vm.VMScreenConfig;

/**
 * Does this VM take a larger share of the phone's memory than the setup that was tested?
 *
 * <p>Guest memory cannot be reclaimed while the VM runs, and a host that runs out of memory can
 * reset instead of killing a process. How much the host needs to keep free has not been measured,
 * so there is no safe limit to check against. What exists is one tested setup, and this only says
 * when a VM goes beyond it. A VM only slightly larger has reset a phone, so nothing but rounding
 * is allowed on top.</p>
 */
public final class MemoryPreflight {
    /**
     * The tested setup: a 3072 MiB guest plus a 512 MiB PCI BAR on a phone whose MemTotal is
     * 7377328 kB.
     */
    static final long TESTED_VM_MB = 3072 + 512;
    static final long TESTED_TOTAL_KB = 7377328;

    private MemoryPreflight() {
    }

    /**
     * Compares whole percentages, the figures the user is shown. False when either size is
     * unknown: there is nothing to compare then.
     */
    static boolean largerThanTested(long vmMb, long totalKb) {
        if (vmMb <= 0 || totalKb <= 0) return false;
        return sharePercent(vmMb, totalKb) > testedSharePercent();
    }

    static int sharePercent(long vmMb, long totalKb) {
        return (int) Math.round(vmMb * 1024 * 100.0 / totalKb);
    }

    static int testedSharePercent() {
        return sharePercent(TESTED_VM_MB, TESTED_TOTAL_KB);
    }

    /** Guest memory plus the PCI BAR, or 0 when the daemon picks the size at start. */
    static long vmMb(@NonNull DataItem item, boolean xclipse) {
        if (item.optBoolean("memory_auto", false)) return 0;
        return Math.max(item.optLong("memory_mb", 512), 64) + (xclipse ? staticBarMb(item) : 0);
    }

    /**
     * The memory behind the static PCI BAR, sized as the daemon's crosvm command does it: only
     * Vulkan on Xclipse has one. Elsewhere the BAR is an address window with nothing behind it.
     */
    private static long staticBarMb(@NonNull DataItem item) {
        if (optEnum(item, "backend", VMBackend.DEFAULT) != VMBackend.CROSVM) return 0;
        if (!VMScreenConfig.hasGpuDevice(item)) return 0;
        if (optEnum(item, "gpu_backend", GpuBackend.NONE) == GpuBackend.GPU_GFXSTREAM) return 0;
        if (!usesVulkan(item)) return 0;
        long pool = Math.max(128, Math.min(item.optLong("gpu_venus_pool_mb", 512), 1024));
        long floor = Long.highestOneBit(pool);
        return floor == pool ? pool : floor * 2;
    }

    /** As the daemon's gpu_mode(): configs without a mode carry the older gpu_api instead. */
    private static boolean usesVulkan(@NonNull DataItem item) {
        var mode = optEnum(item, "gpu_mode", GpuMode.NONE);
        if (mode != GpuMode.NONE) return mode == GpuMode.VULKAN;
        var api = optEnum(item, "gpu_api", GpuApi.NONE);
        return api == GpuApi.VULKAN_RADV_XCLIPSE || api == GpuApi.VULKAN_CUSTOM
            || GpuMode.fromLegacyApi(api) == GpuMode.VULKAN;
    }

    /** MemTotal of this phone in kB, or 0 when it cannot be read. */
    static long totalKb(@NonNull Context context) {
        var manager = context.getSystemService(ActivityManager.class);
        if (manager == null) return 0;
        var info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        return info.totalMem / 1024;
    }
}
