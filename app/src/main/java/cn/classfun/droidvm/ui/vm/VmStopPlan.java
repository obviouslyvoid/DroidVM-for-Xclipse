// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.vm;

import androidx.annotation.NonNull;

import java.util.Locale;

import cn.classfun.droidvm.lib.store.vm.VMBackend;
import cn.classfun.droidvm.lib.store.vm.VMState;

/** The decisions behind {@link VMStopDialog}, kept apart from the dialogs so they can be tested. */
final class VmStopPlan {
    /**
     * How long a guest gets to exit after the power button. A desktop may count down for a minute
     * before it powers off by itself, and its services still have to stop after that.
     */
    static final long TIMEOUT_MS = 120_000;
    static final long POLL_MS = 2_000;

    private VmStopPlan() {
    }

    /** What it takes to ask this guest to shut itself down. */
    enum Shutdown {
        /** The power button reaches the guest. */
        POWER_BUTTON,
        /** The guest is paused and cannot react to the button until it runs again. */
        RESUME_THEN_POWER_BUTTON,
        /** The backend has no power button: stopping the VMM is all there is. */
        UNSUPPORTED
    }

    enum Wait {
        EXITED,
        WAITING,
        TIMED_OUT
    }

    @NonNull
    static Shutdown shutdownFor(@NonNull VMBackend backend, @NonNull VMState state) {
        // The daemon accepts only "stop" for `vm run`.
        if (backend == VMBackend.AVF) return Shutdown.UNSUPPORTED;
        return state == VMState.SUSPENDED ? Shutdown.RESUME_THEN_POWER_BUTTON : Shutdown.POWER_BUTTON;
    }

    /**
     * Where a wait stands, given the state the daemon last reported ("" when it did not answer).
     * Starting and rebooting mean that the run which got the button has already ended.
     */
    @NonNull
    static Wait waitStatus(@NonNull String state, long elapsedMs) {
        switch (state.toLowerCase(Locale.ROOT)) {
            case "stopped":
            case "starting":
            case "rebooting":
                return Wait.EXITED;
            default:
                return elapsedMs >= TIMEOUT_MS ? Wait.TIMED_OUT : Wait.WAITING;
        }
    }
}
