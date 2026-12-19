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
    static final int SOURCE_MAIN = 0;
    static final int SOURCE_LSP = 1;
    static final int SOURCE_CN = 2;

    private static final String LATEST_API =
            "https://api.github.com/repos/QinWuse/MiLinkBridge/releases/latest";
    private static final String MIRROR_API =
            "https://api.github.com/repos/Xposed-Modules-Repo/io.github.qinwuse.milinkbridge/releases/latest";
    private static final String RELEASES_PAGE =
            "https://github.com/QinWuse/MiLinkBridge/releases/latest";
    private static final String MIRROR_RELEASES_PAGE =
            "https://github.com/Xposed-Modules-Repo/io.github.qinwuse.milinkbridge/releases/latest";
    private static final String CN_PROXY_MAIN = "https://gh-proxy.com/";
    private static final String CN_PROXY_BACKUP = "https://gh-proxy.org/";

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
    static void checkAsync(String currentVersion, int source, Callback callback) {
        IO.execute(() -> {
            try {
                ReleaseInfo info = fetchLatest(currentVersion, source);
                callback.onResult(info, null);
            } catch (Throwable error) {
                Log.w(TAG, "update check failed: " + error);
                callback.onResult(null, error.toString());
            }
        });
    }

    private static ReleaseInfo fetchLatest(String currentVersion, int source) throws Exception {
        String[] apis;
        String[] prefixes;
        boolean mirror = source == SOURCE_LSP;
        if (source == SOURCE_LSP) {
            apis = new String[]{
                    MIRROR_API,
                    CN_PROXY_MAIN + MIRROR_API,
                    CN_PROXY_BACKUP + MIRROR_API
            };
            prefixes = new String[]{null, CN_PROXY_MAIN, CN_PROXY_BACKUP};
        } else if (source == SOURCE_CN) {
            apis = new String[]{
                    CN_PROXY_MAIN + LATEST_API,
                    CN_PROXY_BACKUP + LATEST_API
            };
            prefixes = new String[]{CN_PROXY_MAIN, CN_PROXY_BACKUP};
        } else {
            // GitHub 主站在国内可能无法直连，失败后自动走国内镜像兜底
            apis = new String[]{
                    LATEST_API,
                    CN_PROXY_MAIN + LATEST_API,
                    CN_PROXY_BACKUP + LATEST_API
            };
            prefixes = new String[]{null, CN_PROXY_MAIN, CN_PROXY_BACKUP};
        }

        Exception lastError = null;
        for (int i = 0; i < apis.length; i++) {
            try {
                return parseRelease(fetchJson(apis[i], currentVersion), currentVersion,
                        mirror, prefixes[i]);
            } catch (Exception error) {
                lastError = error;
                Log.w(TAG, "update check endpoint failed: " + apis[i] + " " + error);
            }
        }
        throw lastError != null ? lastError : new IllegalStateException("没有可用的更新源");
    }

    private static String fetchJson(String api, String currentVersion) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(api).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("User-Agent", "MiLinkBridge/" + currentVersion);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("更新接口 HTTP " + code);
            }
            try (InputStream in = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append('\n');
                return sb.toString();
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static ReleaseInfo parseRelease(String json, String currentVersion,
                                            boolean mirror, String proxyPrefix) throws Exception {
        JSONObject root = new JSONObject(json);
        String rawTag = root.optString("tag_name", "").trim();
        if (rawTag.isEmpty()) rawTag = root.optString("name", "").trim();
        String displayTag = displayTag(rawTag, mirror);
        String title = root.optString("name", displayTag);
        String body = root.optString("body", "");
        String fallbackPage = mirror ? MIRROR_RELEASES_PAGE : RELEASES_PAGE;
        String htmlUrl = root.optString("html_url", fallbackPage);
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
        if (proxyPrefix != null) {
            htmlUrl = proxyUrl(proxyPrefix, htmlUrl);
            if (!apkUrl.isEmpty()) apkUrl = proxyUrl(proxyPrefix, apkUrl);
        }
        boolean newer = compareVersions(normalize(rawTag), normalize(currentVersion)) > 0;
        return new ReleaseInfo(displayTag, title, body, htmlUrl, apkUrl, newer);
    }

    private static String proxyUrl(String prefix, String url) {
        if (url == null || url.isEmpty()) return url;
        return url.startsWith(prefix) ? url : prefix + url;
    }

    private static String displayTag(String raw, boolean mirror) {
        String tag = raw == null ? "" : raw.trim();
        if (mirror) tag = tag.replaceFirst("^\\d+-", "");
        if (!tag.isEmpty() && !tag.startsWith("v") && !tag.startsWith("V")) {
            tag = "v" + tag;
        }
        return tag;
    }

    private static String normalize(String version) {
        if (version == null) return "";
        String v = version.trim();
        // LSPosed 镜像仓库的标签格式为 构建号-版本号，例如 26-1.0.7
        v = v.replaceFirst("^\\d+-", "");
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