// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.daemon.wifi;

import static cn.classfun.droidvm.lib.utils.StringUtils.fmt;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Scans and joins Wi-Fi networks for a VM's Wi-Fi card while Android is running.
 *
 * <p>droidvmd starts it as root through {@code app_process} and speaks one JSON object per line:
 * requests on stdin, events on stdout (daemon/services/wifi_radio.h). It ends when stdin closes.
 * Keys only ever travel over that pipe, and are never logged.</p>
 *
 * <p>The phone has one radio, so the network the guest joins is the one the phone uses. The
 * phone's own list of networks is never changed: a saved network is used only when the guest's key
 * matches it, and a network added for the guest is removed again.</p>
 */
@SuppressLint({"MissingPermission", "PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi"})
@SuppressWarnings("deprecation") // The replacements are for apps, which may not choose the network.
public final class WifiRadioHelper {
    private static final long JOIN_TIMEOUT_MS = 25_000;
    private static final long SCAN_WAIT_MS = 4_000;
    private static final long LOST_AFTER_MS = 6_000;
    private static final long SIGNAL_EVERY_MS = 3_000;
    /** WifiConfiguration.NetworkSelectionStatus reasons that mean the key was refused. */
    private static final int DISABLED_AUTHENTICATION_FAILURE = 2;
    private static final int DISABLED_BY_WRONG_PASSWORD = 8;
    private static final String END = "";

    private final WifiManager wifi;
    private final PrintStream out;
    private final LinkedBlockingQueue<String> requests = new LinkedBlockingQueue<>();

    /** What the guest is joining or has joined; null when it has no network. */
    private byte[] target;
    private int targetId = -1;
    private boolean joined;
    private long joinDeadline, lastSeen, lastSignal, scanDeadline;
    private long scanStamp;
    /** The network added for the guest, or -1. */
    private int addedId = -1;
    /** The phone's network before the guest first changed it, or -1. */
    private int originalId = -1;

    private WifiRadioHelper(@NonNull WifiManager wifi, @NonNull PrintStream out) {
        this.wifi = wifi;
        this.out = out;
    }

    public static void main(String[] args) throws Exception {
        // Anything the framework prints must not end up between the events.
        var out = System.out;
        System.setOut(System.err);
        Looper.prepareMainLooper();
        var type = Class.forName("android.app.ActivityThread");
        var thread = type.getMethod("systemMain").invoke(null);
        var context = (Context) type.getMethod("getSystemContext").invoke(thread);
        if (context == null) throw new IllegalStateException("no system context");
        var helper = new WifiRadioHelper(context.getSystemService(WifiManager.class), out);
        var worker = new Thread(() -> {
            int code = 0;
            try {
                helper.run();
            } catch (Throwable e) {
                System.err.println(fmt("wifi helper failed: %s", e.getClass().getName()));
                code = 1;
            }
            System.exit(code);
        }, "wifi-radio");
        worker.start();
        Looper.loop();
    }

    private void run() throws Exception {
        var reader = new Thread(() -> {
            try (var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) if (!line.isEmpty()) requests.add(line);
            } catch (Exception ignored) {
                // Same as end of input.
            }
            requests.add(END);
        }, "wifi-requests");
        reader.setDaemon(true);
        reader.start();
        while (true) {
            var line = requests.poll(target != null || scanDeadline != 0 ? 300 : 5_000, TimeUnit.MILLISECONDS);
            if (line != null) {
                if (line.equals(END)) break;
                try {
                    handle(new JSONObject(line));
                } catch (JSONException | IllegalArgumentException e) {
                    System.err.println("wifi helper: bad request"); // The text may contain a key.
                }
            }
            tick();
        }
        release();
    }

    private void handle(@NonNull JSONObject request) throws JSONException {
        switch (request.getString("op")) {
            case "scan":
                scanStamp = newestResult();
                scanDeadline = SystemClock.elapsedRealtime() + SCAN_WAIT_MS;
                if (!wifi.startScan()) scanDeadline = 1; // Answer with what is known.
                break;
            case "connect":
                connect(
                    unhex(request.getString("ssid")),
                    request.getString("security"),
                    unhex(request.optString("key", ""))
                );
                break;
            case "disconnect":
                release();
                break;
            default:
                break;
        }
    }

    private void tick() throws JSONException {
        var now = SystemClock.elapsedRealtime();
        if (scanDeadline != 0 && (now >= scanDeadline || newestResult() > scanStamp)) {
            scanDeadline = 0;
            sendNetworks();
        }
        if (target == null) return;
        var info = wifi.getConnectionInfo();
        var here = info != null && info.getSupplicantState() == SupplicantState.COMPLETED
            && Arrays.equals(ssidBytes(info.getSSID()), target);
        if (!joined) {
            if (here && info.getNetworkId() == targetId) {
                joined = true;
                lastSeen = now;
                sendConnected(info);
            } else {
                var reason = selectionProblem(targetId);
                if (reason == DISABLED_BY_WRONG_PASSWORD || reason == DISABLED_AUTHENTICATION_FAILURE) fail("password");
                else if (now >= joinDeadline) fail(visible(target) ? "other" : "not_found");
            }
            return;
        }
        if (here) {
            lastSeen = now;
            if (now - lastSignal >= SIGNAL_EVERY_MS) sendSignal(info);
        } else if (now - lastSeen >= LOST_AFTER_MS) {
            target = null;
            joined = false;
            removeAdded();
            send(new JSONObject().put("op", "disconnected"));
        }
    }

    private void connect(@NonNull byte[] ssid, @NonNull String security, @NonNull byte[] key) throws JSONException {
        if (ssid.length == 0 || ssid.length > 32) throw new IllegalArgumentException("ssid");
        joined = false;
        target = null;
        var info = wifi.getConnectionInfo();
        var current = info != null && info.getSupplicantState() == SupplicantState.COMPLETED ? info.getNetworkId() : -1;
        if (originalId < 0 && current >= 0 && current != addedId) originalId = current;
        int id = -1;
        boolean saved = false;
        for (var config : savedNetworks()) {
            if (config.networkId == addedId || !Arrays.equals(ssidBytes(config.SSID), ssid)) continue;
            var match = matches(config, ssid, security, key);
            if (match == null) continue;
            saved = true;
            if (match) {
                id = config.networkId;
                break;
            }
        }
        target = ssid;
        joinDeadline = SystemClock.elapsedRealtime() + JOIN_TIMEOUT_MS;
        if (id < 0 && saved) {
            // Adding it would replace the password the phone has saved.
            System.err.println("wifi helper: the key differs from the one saved on the phone");
            fail("password");
            return;
        }
        if (id < 0) {
            removeAdded();
            id = add(ssid, security, key);
            addedId = id;
        }
        if (id < 0) {
            fail("other");
            return;
        }
        targetId = id;
        if (current == id) return; // Already there: the next tick reports it.
        try {
            WifiManager.class
                .getMethod("connect", int.class, Class.forName("android.net.wifi.WifiManager$ActionListener"))
                .invoke(wifi, id, null);
        } catch (ReflectiveOperationException e) {
            System.err.println(fmt("wifi helper: connect failed: %s", e.getClass().getName()));
            fail("other");
        }
    }

    /** Null when the saved network is of another kind and can stay beside the guest's. */
    @Nullable
    private static Boolean matches(
        @NonNull WifiConfiguration config, @NonNull byte[] ssid, @NonNull String security, @NonNull byte[] key
    ) {
        var secured = config.preSharedKey != null && !config.preSharedKey.isEmpty();
        if (security.equals("open")) return secured ? null : isOpen(config) ? Boolean.TRUE : null;
        if (!secured) return null;
        return WifiKeys.matches(config.preSharedKey, ssid, security.equals("sae"), key);
    }

    private static boolean isOpen(@NonNull WifiConfiguration config) {
        return config.allowedKeyManagement.get(WifiConfiguration.KeyMgmt.NONE)
            && (config.wepKeys == null || config.wepKeys[0] == null);
    }

    private int add(@NonNull byte[] ssid, @NonNull String security, @NonNull byte[] key) {
        var config = new WifiConfiguration();
        config.SSID = hex(ssid); // Unquoted hexadecimal takes any name.
        switch (security) {
            case "open":
                config.setSecurityParams(WifiConfiguration.SECURITY_TYPE_OPEN);
                break;
            case "psk":
                if (key.length != 32) return -1;
                config.setSecurityParams(WifiConfiguration.SECURITY_TYPE_PSK);
                config.preSharedKey = hex(key);
                break;
            case "sae":
                if (key.length == 0) return -1;
                config.setSecurityParams(WifiConfiguration.SECURITY_TYPE_SAE);
                config.preSharedKey = '"' + new String(key, StandardCharsets.UTF_8) + '"';
                break;
            default:
                return -1;
        }
        var result = wifi.addNetworkPrivileged(config);
        if (result.statusCode != WifiManager.AddNetworkResult.STATUS_SUCCESS) {
            System.err.println(fmt("wifi helper: Android refused the network, status %d",
                result.statusCode));
            return -1;
        }
        return result.networkId;
    }

    private void removeAdded() {
        if (addedId >= 0) wifi.removeNetwork(addedId);
        addedId = -1;
    }

    /** The guest let go of the radio: the phone goes back to its own network. */
    private void release() {
        var info = wifi.getConnectionInfo();
        var onGuests = targetId >= 0 && info != null && info.getNetworkId() == targetId;
        target = null;
        joined = false;
        if (onGuests && originalId >= 0 && originalId != targetId) {
            try {
                WifiManager.class
                    .getMethod("connect", int.class, Class.forName("android.net.wifi.WifiManager$ActionListener"))
                    .invoke(wifi, originalId, null);
            } catch (ReflectiveOperationException e) {
                System.err.println("wifi helper: cannot restore the phone's network");
            }
        }
        removeAdded();
        targetId = -1;
        originalId = -1;
    }

    private void fail(@NonNull String reason) throws JSONException {
        release();
        send(new JSONObject().put("op", "failed").put("reason", reason));
    }

    @NonNull
    @SuppressWarnings("unchecked")
    private List<WifiConfiguration> savedNetworks() {
        try {
            var list = (List<WifiConfiguration>) WifiManager.class
                .getMethod("getPrivilegedConfiguredNetworks").invoke(wifi);
            if (list != null) return list;
        } catch (ReflectiveOperationException e) {
            // Without the list the phone's own networks could be overwritten.
            throw new IllegalStateException("cannot read saved networks", e);
        }
        return List.of();
    }

    private int selectionProblem(int id) {
        for (var config : savedNetworks()) {
            if (config.networkId != id) continue;
            try {
                var status = WifiConfiguration.class.getMethod("getNetworkSelectionStatus").invoke(config);
                if (status == null) return 0;
                var reason = status.getClass().getMethod("getNetworkSelectionDisableReason").invoke(status);
                return reason instanceof Integer ? (Integer) reason : 0;
            } catch (ReflectiveOperationException e) {
                return 0;
            }
        }
        return 0;
    }

    private long newestResult() {
        long newest = 0;
        for (var result : wifi.getScanResults()) newest = Math.max(newest, result.timestamp);
        return newest;
    }

    private boolean visible(@NonNull byte[] ssid) {
        for (var result : wifi.getScanResults()) {
            var name = result.getWifiSsid();
            if (name != null && Arrays.equals(name.getBytes(), ssid)) return true;
        }
        return false;
    }

    private void sendNetworks() throws JSONException {
        var list = new JSONArray();
        for (var result : wifi.getScanResults()) {
            var name = result.getWifiSsid();
            var security = security(result);
            if (name == null || name.getBytes().length == 0 || security == null) continue;
            list.put(new JSONObject()
                .put("ssid", hex(name.getBytes()))
                .put("bssid", result.BSSID.replace(":", ""))
                .put("freq", result.frequency)
                .put("signal", result.level)
                .put("security", security));
        }
        send(new JSONObject().put("op", "networks").put("list", list));
    }

    /** Null for networks the card cannot describe to the guest. */
    @Nullable
    private static String security(@NonNull ScanResult result) {
        boolean open = false, psk = false, sae = false, enterprise = false;
        for (var type : result.getSecurityTypes()) {
            switch (type) {
                case WifiInfo.SECURITY_TYPE_OPEN:
                    open = true;
                    break;
                case WifiInfo.SECURITY_TYPE_PSK:
                    psk = true;
                    break;
                case WifiInfo.SECURITY_TYPE_SAE:
                    sae = true;
                    break;
                case WifiInfo.SECURITY_TYPE_EAP:
                case WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE:
                case WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT:
                    enterprise = true;
                    break;
                default:
                    break;
            }
        }
        if (psk && sae) return "psk_sae";
        if (sae) return "sae";
        if (psk) return "psk";
        if (enterprise) return "enterprise";
        return open ? "open" : null;
    }

    private void sendConnected(@NonNull WifiInfo info) throws JSONException {
        var bssid = info.getBSSID();
        send(new JSONObject().put("op", "connected")
            .put("bssid", bssid == null ? "020000000001" : bssid.replace(":", ""))
            .put("freq", info.getFrequency())
            .put("signal", info.getRssi()));
        sendSignal(info);
    }

    private void sendSignal(@NonNull WifiInfo info) throws JSONException {
        lastSignal = SystemClock.elapsedRealtime();
        send(new JSONObject().put("op", "signal")
            .put("signal", info.getRssi())
            .put("mbps", Math.max(0, info.getLinkSpeed())));
    }

    private void send(@NonNull JSONObject event) {
        out.println(event);
        out.flush();
    }

    /** Android names a network in quotes, or in hexadecimal when the name is not UTF-8. */
    @NonNull
    private static byte[] ssidBytes(@Nullable String name) {
        if (name == null) return new byte[0];
        if (name.length() >= 2 && name.startsWith("\"") && name.endsWith("\""))
            return name.substring(1, name.length() - 1).getBytes(StandardCharsets.UTF_8);
        try {
            return unhex(name);
        } catch (IllegalArgumentException e) {
            return new byte[0]; // "<unknown ssid>"
        }
    }

    @NonNull
    static String hex(@NonNull byte[] bytes) {
        var text = new StringBuilder(bytes.length * 2);
        for (var b : bytes) text.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return text.toString();
    }

    @NonNull
    static byte[] unhex(@NonNull String text) {
        if (text.length() % 2 != 0) throw new IllegalArgumentException("odd length");
        var bytes = new byte[text.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int high = Character.digit(text.charAt(2 * i), 16), low = Character.digit(text.charAt(2 * i + 1), 16);
            if (high < 0 || low < 0) throw new IllegalArgumentException("not hexadecimal");
            bytes[i] = (byte) (high << 4 | low);
        }
        return bytes;
    }
}
