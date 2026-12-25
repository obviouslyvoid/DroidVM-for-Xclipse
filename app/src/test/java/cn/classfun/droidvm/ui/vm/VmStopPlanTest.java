// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.vm;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import cn.classfun.droidvm.lib.store.vm.VMBackend;
import cn.classfun.droidvm.lib.store.vm.VMState;
import cn.classfun.droidvm.ui.vm.VmStopPlan.Shutdown;
import cn.classfun.droidvm.ui.vm.VmStopPlan.Wait;

public final class VmStopPlanTest {
    @Test
    public void runningGuestGetsThePowerButton() {
        assertEquals(Shutdown.POWER_BUTTON, VmStopPlan.shutdownFor(VMBackend.CROSVM, VMState.RUNNING));
        assertEquals(Shutdown.POWER_BUTTON, VmStopPlan.shutdownFor(VMBackend.QEMU, VMState.RUNNING));
    }

    @Test
    public void suspendedGuestIsResumedFirst() {
        assertEquals(Shutdown.RESUME_THEN_POWER_BUTTON,
            VmStopPlan.shutdownFor(VMBackend.CROSVM, VMState.SUSPENDED));
        assertEquals(Shutdown.RESUME_THEN_POWER_BUTTON,
            VmStopPlan.shutdownFor(VMBackend.QEMU, VMState.SUSPENDED));
    }

    @Test
    public void avfHasNoPowerButton() {
        for (var state : VMState.values())
            assertEquals(Shutdown.UNSUPPORTED, VmStopPlan.shutdownFor(VMBackend.AVF, state));
    }

    @Test
    public void waitEndsWhenTheRunEnds() {
        for (var state : new String[]{"stopped", "STOPPED", "starting", "rebooting"})
            assertEquals(Wait.EXITED, VmStopPlan.waitStatus(state, VmStopPlan.TIMEOUT_MS * 2));
    }

    @Test
    public void waitTimesOutInsteadOfForcing() {
        for (var state : new String[]{"running", "suspended", "stopping", ""}) {
            assertEquals(Wait.WAITING, VmStopPlan.waitStatus(state, 0));
            assertEquals(Wait.WAITING, VmStopPlan.waitStatus(state, VmStopPlan.TIMEOUT_MS - 1));
            assertEquals(Wait.TIMED_OUT, VmStopPlan.waitStatus(state, VmStopPlan.TIMEOUT_MS));
        }
    }
}
