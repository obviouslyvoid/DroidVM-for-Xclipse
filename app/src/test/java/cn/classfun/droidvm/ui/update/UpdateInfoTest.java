// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright DroidVM contributors
// Additional permissions apply; see ADDITIONAL-PERMISSIONS in the repository root.
package cn.classfun.droidvm.ui.update;

import static cn.classfun.droidvm.lib.utils.StringUtils.fmt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

public final class UpdateInfoTest {
    private static JSONObject release(String tag, String... assets) throws JSONException {
        var list = new JSONArray();
        for (var name : assets)
            list.put(new JSONObject().put("name", name).put("browser_download_url", fmt("https://example.test/%s", name)));
        return new JSONObject().put("tag_name", tag).put("html_url", "https://example.test/page")
            .put("body", JSONObject.NULL).put("assets", list);
    }

    private static boolean newer(String tag, String installed) throws JSONException {
        return new UpdateInfo(release(tag)).isNewerThan(installed);
    }

    @Test
    public void comparesVersions() throws JSONException {
        assertTrue(newer("0.1.0", "0.0.6.r708.ge794c0c2"));
        assertTrue(newer("0.1.10", "0.1.9"));
        assertTrue(newer("v0.2", "0.1.9"));
        assertFalse(newer("0.1.0", "0.1.0"));
        assertFalse(newer("0.1.0", "0.1.0.r5.gabcdef12"));
        assertFalse(newer("0.1.0", "0.2.0"));
        assertFalse(newer("dev", "0.1.0"));
    }

    @Test
    public void releaseFollowsItsPreRelease() throws JSONException {
        assertTrue(newer("0.1.0", "0.1.0-rc1"));
        assertTrue(newer("0.1.0", "0.1.0.rc1.r5.gabcdef12"));
        assertFalse(newer("0.1.0-rc2", "0.1.0"));
    }

    @Test
    public void picksTheReleaseApk() throws JSONException {
        var info = new UpdateInfo(release("v0.1.0", "notes.txt", "DroidVM-v0.1.0-debug.apk", "DroidVM-v0.1.0.apk"));
        assertEquals("0.1.0", info.getVersion());
        assertEquals("https://example.test/DroidVM-v0.1.0.apk", info.getDownloadUrl());
        assertEquals("https://example.test/page", info.getPageUrl());
        assertEquals("", info.getChangelog());
        assertEquals("", new UpdateInfo(release("0.1.0")).getDownloadUrl());
    }
}
