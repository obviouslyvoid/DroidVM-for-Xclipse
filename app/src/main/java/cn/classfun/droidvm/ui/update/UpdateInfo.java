// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.update;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.regex.Pattern;

/** A release of this app, as the GitHub releases API describes it. */
public final class UpdateInfo {
    private static final Pattern VERSION = Pattern.compile("^[vV]?(\\d{1,9}(?:\\.\\d{1,9})*)(.*)$");
    /** What git describe adds to a build made after its tag, see app/build.gradle.kts. */
    private static final Pattern AFTER_TAG = Pattern.compile("^\\.r\\d+\\.g[0-9a-f]+$");
    private final String version;
    private final String changelog;
    private final String downloadUrl;
    private final String pageUrl;

    public UpdateInfo(@NonNull JSONObject release) throws JSONException {
        this.version = release.getString("tag_name").replaceFirst("^[vV]", "");
        this.pageUrl = release.getString("html_url");
        this.changelog = release.isNull("body") ? "" : release.optString("body", "").trim();
        this.downloadUrl = findApk(release);
    }

    @NonNull
    private static String findApk(@NonNull JSONObject release) throws JSONException {
        var assets = release.optJSONArray("assets");
        if (assets == null) return "";
        for (int i = 0; i < assets.length(); i++) {
            var asset = assets.getJSONObject(i);
            var name = asset.optString("name", "").toLowerCase(Locale.ROOT);
            // A debug APK is signed with another key and cannot update a release build.
            if (name.endsWith(".apk") && !name.endsWith("-debug.apk"))
                return asset.optString("browser_download_url", "");
        }
        return "";
    }

    /**
     * Whether this release is newer than the installed version. A build made after a tag counts as
     * that tag, and a pre-release (0.1.0-rc1) comes before its release (0.1.0).
     */
    public boolean isNewerThan(@NonNull String installed) {
        var ours = VERSION.matcher(installed);
        var theirs = VERSION.matcher(version);
        if (!ours.matches() || !theirs.matches()) return false;
        var a = theirs.group(1).split("\\.");
        var b = ours.group(1).split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int left = i < a.length ? Integer.parseInt(a[i]) : 0;
            int right = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (left != right) return left > right;
        }
        return isPreRelease(ours.group(2)) && !isPreRelease(theirs.group(2));
    }

    private static boolean isPreRelease(@NonNull String suffix) {
        return !suffix.isEmpty() && !AFTER_TAG.matcher(suffix).matches();
    }

    @NonNull
    public String getVersion() {
        return version;
    }

    @NonNull
    public String getChangelog() {
        return changelog;
    }

    /** The release APK, or an empty string when the release has none. */
    @NonNull
    public String getDownloadUrl() {
        return downloadUrl;
    }

    @NonNull
    public String getPageUrl() {
        return pageUrl;
    }
}
