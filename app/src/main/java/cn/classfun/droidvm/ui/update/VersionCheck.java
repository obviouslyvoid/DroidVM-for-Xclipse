// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.update;

import static cn.classfun.droidvm.lib.Constants.GITHUB_LATEST_RELEASE_URL;
import static cn.classfun.droidvm.lib.utils.ThreadUtils.runOnPool;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import cn.classfun.droidvm.BuildConfig;
import cn.classfun.droidvm.lib.api.ApiManager;
import cn.classfun.droidvm.lib.api.Privacy;
import cn.classfun.droidvm.lib.utils.NetUtils;

public final class VersionCheck {
    private static final String TAG = "VersionCheck";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface Callback {
        @SuppressWarnings("unused")
        void onUpdateAvailable(@NonNull UpdateInfo info);

        @SuppressWarnings("unused")
        default void onNoUpdate() {
        }

        @SuppressWarnings("unused")
        default void onError(@NonNull Exception e) {
        }
    }

    public void check(@NonNull Context ctx, @NonNull Callback callback) {
        runOnPool(() -> {
            try {
                if (!Privacy.isPrivacyAgreed(ctx))
                    throw new RuntimeException("Privacy policy not agreed or outdated");
                if (!new ApiManager(ctx).isServiceSwitchedOn("update_check"))
                    throw new RuntimeException("Update check is switched off");
                // GitHub needs a User-Agent, but no details of the phone.
                var obj = NetUtils.fetchJSON(GITHUB_LATEST_RELEASE_URL, "DroidVM-for-Xclipse");
                var info = new UpdateInfo(obj);
                if (info.isNewerThan(BuildConfig.VERSION_NAME)) {
                    mainHandler.post(() -> callback.onUpdateAvailable(info));
                } else {
                    mainHandler.post(callback::onNoUpdate);
                }
            } catch (NetUtils.HttpException e) {
                // GitHub answers 404 while there is no release yet.
                if (e.getCode() == 404) mainHandler.post(callback::onNoUpdate);
                else fail(callback, e);
            } catch (Exception e) {
                fail(callback, e);
            }
        });
    }

    private void fail(@NonNull Callback callback, @NonNull Exception e) {
        Log.e(TAG, "Failed to check for updates", e);
        mainHandler.post(() -> callback.onError(e));
    }
}
