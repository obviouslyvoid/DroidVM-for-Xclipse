// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.vm;

import static android.widget.Toast.LENGTH_LONG;
import static cn.classfun.droidvm.lib.store.enums.Enums.optEnum;
import static cn.classfun.droidvm.lib.utils.StringUtils.fmt;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import cn.classfun.droidvm.R;
import cn.classfun.droidvm.lib.daemon.DaemonConnection;
import cn.classfun.droidvm.lib.store.vm.VMBackend;
import cn.classfun.droidvm.lib.store.vm.VMConfig;
import cn.classfun.droidvm.lib.store.vm.VMState;
import cn.classfun.droidvm.lib.ui.UIContext;

/**
 * What every Stop button opens: shut the guest down through its power button, or force the VM off.
 *
 * <p>{@code vm_stop} ends the VMM without telling the guest, so it is only ever sent after the user
 * picked "Force stop". A guest that ignores the power button is reported after
 * {@link VmStopPlan#TIMEOUT_MS} and left running until the user decides.</p>
 */
@MainThread
public final class VMStopDialog {
    private static final String TAG = "VMStopDialog";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** The newest shutdown request per VM; an older wait that finds itself replaced ends. */
    private static final Map<UUID, Request> REQUESTS = new HashMap<>();

    private VMStopDialog() {
    }

    private static final class Request {
        final UUID vmId;
        final String name;
        final UIContext ui;
        final Context app;
        long startedAt;

        Request(@NonNull VMConfig config, @NonNull UIContext ui) {
            this.vmId = config.getId();
            this.name = config.getName();
            this.ui = ui;
            this.app = ui.getContext().getApplicationContext();
        }

        boolean isCurrent() {
            return REQUESTS.get(vmId) == this;
        }

        void end() {
            REQUESTS.remove(vmId, this);
        }
    }

    public static void show(@NonNull VMConfig config, @NonNull VMState state, @NonNull UIContext ui) {
        if (!canShow(ui)) return;
        var plan = VmStopPlan.shutdownFor(optEnum(config.item, "backend", VMBackend.DEFAULT), state);
        var builder = new MaterialAlertDialogBuilder(ui.getContext())
            .setTitle(config.getName())
            .setMessage(messageFor(plan))
            .setNeutralButton(R.string.vm_stop_force, (d, w) -> forceStop(new Request(config, ui)))
            .setNegativeButton(android.R.string.cancel, null);
        if (plan != VmStopPlan.Shutdown.UNSUPPORTED)
            builder.setPositiveButton(R.string.vm_stop_shut_down, (d, w) ->
                shutDown(new Request(config, ui), plan));
        builder.show();
    }

    @StringRes
    private static int messageFor(@NonNull VmStopPlan.Shutdown plan) {
        switch (plan) {
            case RESUME_THEN_POWER_BUTTON:
                return R.string.vm_stop_message_suspended;
            case UNSUPPORTED:
                return R.string.vm_stop_message_force_only;
            default:
                return R.string.vm_stop_message;
        }
    }

    private static void shutDown(@NonNull Request request, @NonNull VmStopPlan.Shutdown plan) {
        REQUESTS.put(request.vmId, request);
        if (plan == VmStopPlan.Shutdown.RESUME_THEN_POWER_BUTTON)
            send(request, "vm_resume", null, () -> pressPowerButton(request));
        else
            pressPowerButton(request);
    }

    private static void pressPowerButton(@NonNull Request request) {
        send(request, "vm_control", "powerbtn", () -> {
            Toast.makeText(request.app,
                request.app.getString(R.string.vm_stop_requested, request.name), LENGTH_LONG).show();
            startWaiting(request);
        });
    }

    /** Sends one step of the shutdown; when it fails, the user may still force the VM off. */
    private static void send(
        @NonNull Request request,
        @NonNull String command,
        @Nullable String control,
        @NonNull Runnable next
    ) {
        Consumer<String> failed = reason -> {
            Log.w(TAG, fmt("%s failed for VM %s: %s", command, request.vmId, reason));
            // The VM may simply have exited before the request arrived.
            queryState(request, state -> {
                if (VmStopPlan.waitStatus(state, 0) == VmStopPlan.Wait.EXITED) request.end();
                else offerForceStop(request, R.string.vm_stop_request_failed);
            });
        };
        DaemonConnection.getInstance().buildRequest(command)
            .put("vm_id", request.vmId.toString())
            .put("cmd", control)
            .onResponse(resp -> MAIN.post(() -> {
                if (request.isCurrent()) next.run();
            }))
            .onUnsuccessful(resp -> failed.accept(resp.optString("message", "")))
            .onError(e -> failed.accept(e.toString()))
            .invoke();
    }

    private static void startWaiting(@NonNull Request request) {
        request.startedAt = SystemClock.elapsedRealtime();
        MAIN.postDelayed(() -> poll(request), VmStopPlan.POLL_MS);
    }

    private static void poll(@NonNull Request request) {
        if (request.isCurrent()) queryState(request, state -> onPolled(request, state));
    }

    /** Hands over the VM's state, or "" without an answer, unless the request was replaced. */
    private static void queryState(@NonNull Request request, @NonNull Consumer<String> then) {
        Consumer<String> report = state -> MAIN.post(() -> {
            if (request.isCurrent()) then.accept(state);
        });
        DaemonConnection.getInstance().buildRequest("vm_status")
            .put("vm_id", request.vmId.toString())
            .onResponse(resp -> report.accept(resp.optString("state", "")))
            .onUnsuccessful(resp -> report.accept(""))
            .onError(e -> report.accept(""))
            .invoke();
    }

    private static void onPolled(@NonNull Request request, @NonNull String state) {
        switch (VmStopPlan.waitStatus(state, SystemClock.elapsedRealtime() - request.startedAt)) {
            case EXITED:
                request.end();
                break;
            case TIMED_OUT:
                offerForceStop(request, R.string.vm_stop_timeout);
                break;
            default:
                MAIN.postDelayed(() -> poll(request), VmStopPlan.POLL_MS);
                break;
        }
    }

    private static void offerForceStop(@NonNull Request request, @StringRes int message) {
        if (!canShow(request.ui)) {
            // The page that asked is gone, and forcing is never decided without the user.
            request.end();
            Toast.makeText(request.app,
                request.app.getString(R.string.vm_stop_still_running, request.name), LENGTH_LONG).show();
            return;
        }
        var builder = new MaterialAlertDialogBuilder(request.ui.getContext())
            .setTitle(request.name)
            .setMessage(message)
            .setNeutralButton(R.string.vm_stop_force, (d, w) -> forceStop(request))
            .setNegativeButton(android.R.string.cancel, (d, w) -> request.end())
            .setOnCancelListener(d -> request.end());
        if (message == R.string.vm_stop_timeout)
            builder.setPositiveButton(R.string.vm_stop_keep_waiting, (d, w) -> {
                if (request.isCurrent()) startWaiting(request);
            });
        builder.show();
    }

    private static void forceStop(@NonNull Request request) {
        REQUESTS.remove(request.vmId);
        VMActions.sendCommand("vm_stop", request.vmId, MAIN, request.ui);
    }

    private static boolean canShow(@NonNull UIContext ui) {
        if (!ui.isAlive()) return false;
        var context = ui.getContext();
        return !(context instanceof Activity) || !((Activity) context).isDestroyed();
    }
}
