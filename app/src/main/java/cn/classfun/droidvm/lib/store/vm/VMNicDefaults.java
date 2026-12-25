// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.lib.store.vm;

import static android.content.Context.MODE_PRIVATE;

import android.content.Context;

import androidx.annotation.NonNull;

/** Which kind of network card a newly added NIC starts as, chosen in the setup wizard. */
public final class VMNicDefaults {
    private static final String PREFS_NAME = "droidvm_prefs";
    private static final String KEY_WIFI_CARD = "vm_nic_default_wifi_card";

    private VMNicDefaults() {
    }

    public static boolean isWifiCard(@NonNull Context context) {
        return context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(KEY_WIFI_CARD, false);
    }

    public static void setWifiCard(@NonNull Context context, boolean wifi) {
        context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(KEY_WIFI_CARD, wifi).apply();
    }
}
