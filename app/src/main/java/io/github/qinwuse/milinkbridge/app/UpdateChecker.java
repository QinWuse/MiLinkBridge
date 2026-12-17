package io.github.qinwuse.milinkbridge.app;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Checks GitHub Releases for a newer version of MiLink Bridge.
 */
final class UpdateChecker {
    private static final String TAG = "MiLinkBridgeUI";
    private static final String LATEST_API =
            "https://api.github.com/repos/QinWuse/MiLinkBridge/releases/latest";
    private static final String RELEASES_PAGE =
            "https://github.com/QinWuse/MiLinkBridge/releases/latest";

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-UpdateCheck");
        thread.setDaemon(true);
        return thread;
    });

    static final class ReleaseInfo {
        final String tagName;
        final String title;
        final String body;
        final String htmlUrl;
        final String apkUrl;
        final boolean newer;

        ReleaseInfo(String tagName, String title, String body,
                    String htmlUrl, String apkUrl, boolean newer) {
            this.tagName = tagName;
            this.title = title;
            this.body = body;
            this.htmlUrl = htmlUrl;
            this.apkUrl = apkUrl;
            this.newer = newer;
        }
    }

    interface Callback {
        void onResult(ReleaseInfo info, String error);
    }

    private UpdateChecker() {
    }

    /**
     * Fetches the latest release in the background. {@code currentVersion} is
     * the installed BuildConfig.VERSION_NAME (e.g. "0.12.0").
     */
    static void checkAsync(String currentVersion, Callback callback) {
        IO.execute(() -> {
            try {
                ReleaseInfo info = fetchLatest(currentVersion);
                callback.onResult(info, null);
            } catch (Throwable error) {
                Log.w(TAG, "update check failed: " + error);
                callback.onResult(null, error.toString());
            }
        });
    }

    private static ReleaseInfo fetchLatest(String currentVersion) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(LATEST_API).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("User-Agent", "MiLinkBridge/" + currentVersion);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("GitHub API HTTP " + code);
            }
            String json;
            try (InputStream in = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append('\n');
                json = sb.toString();
            }
            JSONObject root = new JSONObject(json);
            String tag = root.optString("tag_name", "").trim();
            if (tag.isEmpty()) tag = root.optString("name", "").trim();
            String title = root.optString("name", tag);
            String body = root.optString("body", "");
            String htmlUrl = root.optString("html_url", RELEASES_PAGE);
            String apkUrl = "";
            JSONArray assets = root.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    String name = asset.optString("name", "");
                    if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                        apkUrl = asset.optString("browser_download_url", "");
                        if (!apkUrl.isEmpty()) break;
                    }
                }
            }
            boolean newer = compareVersions(normalize(tag), normalize(currentVersion)) > 0;
            return new ReleaseInfo(tag, title, body, htmlUrl, apkUrl, newer);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String normalize(String version) {
        if (version == null) return "";
        String v = version.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int dash = v.indexOf('-');
        if (dash > 0) v = v.substring(0, dash);
        return v;
    }

    /** Simple numeric version comparison: returns >0 when a is newer than b. */
    static int compareVersions(String a, String b) {
        String[] pa = normalize(a).split("\\.");
        String[] pb = normalize(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseInt(pa[i]) : 0;
            int vb = i < pb.length ? parseInt(pb[i]) : 0;
            if (va != vb) return va > vb ? 1 : -1;
        }
        return 0;
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
