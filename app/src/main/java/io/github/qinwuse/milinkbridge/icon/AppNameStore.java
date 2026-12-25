package io.github.qinwuse.milinkbridge.icon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Resolves display names for iOS bundle ids using built-in aliases first and
 * the public App Store lookup API (trackName) for everything else. Looked-up
 * names are cached locally so the app list matches the name shown on the
 * iPhone home screen / App Store instead of the last segment of the bundle id.
 */
public final class AppNameStore {
    private static final String TAG = "MiLinkBridge";
    private static final String PREFS = "milinkbridge_app_names";
    private static final int MAX_JSON_BYTES = 128 * 1024;
    private static volatile SharedPreferences prefs;

    private AppNameStore() {
    }

    private static SharedPreferences prefs(Context context) {
        SharedPreferences current = prefs;
        if (current == null) {
            Context app = context.getApplicationContext();
            if (app == null) app = context;
            current = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            prefs = current;
        }
        return current;
    }

    private static String cacheKey(String appId) {
        return appId == null ? "" : appId.toLowerCase(java.util.Locale.ROOT);
    }

    /** Cached App Store name for this bundle id, or null when not fetched yet. */
    public static String cachedName(Context context, String appId) {
        if (context == null || appId == null || appId.isEmpty()) return null;
        try {
            String value = prefs(context).getString(cacheKey(appId), null);
            if (value != null) {
                value = value.trim();
                if (!value.isEmpty()) return value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean hasCachedName(Context context, String appId) {
        return cachedName(context, appId) != null;
    }

    /** Cached App Store name, falling back to built-in aliases / bundle-id heuristic. */
    public static String resolve(Context context, String appId) {
        String cached = cachedName(context, appId);
        if (cached != null) return cached;
        return AppIconResolver.displayName(appId);
    }

    /**
     * Looks up the iOS bundle id in the App Store and caches the short app name.
     * Tries the preferred region first, then every remaining region in the
     * configured App Store priority order. Returns the name when found, or null
     * when the bundle id has no public App Store entry.
     */
    public static String fetchAndCache(Context context, String appId, String preferredRegion) {
        if (context == null || appId == null || appId.isEmpty()) return null;
        Set<String> regions = new LinkedHashSet<>();
        String preferred = IconStore.normalizeRegion(preferredRegion);
        regions.add(preferred);
        regions.addAll(IconStore.getPreferredRegions());
        int consecutiveNetworkErrors = 0;
        for (String region : regions) {
            try {
                String name = lookup(appId, region);
                if (name != null && !name.isEmpty()) {
                    try {
                        prefs(context).edit().putString(cacheKey(appId), name).apply();
                    } catch (Throwable ignored) {
                    }
                    Log.i(TAG, "[name] " + appId + " -> " + name + " (" + region + ")");
                    return name;
                }
                consecutiveNetworkErrors = 0;
            } catch (Throwable error) {
                consecutiveNetworkErrors++;
                Log.w(TAG, "[name] lookup failed for " + appId + " (" + region + "): " + error);
                if (consecutiveNetworkErrors >= 2) break;
            }
        }
        return null;
    }

    private static String lookup(String appId, String region) throws Exception {
        String encoded = URLEncoder.encode(appId, StandardCharsets.UTF_8.name());
        String url = "https://itunes.apple.com/lookup?bundleId=" + encoded + "&country=" + region;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "MiLinkBridge/1.0");
            int code = conn.getResponseCode();
            if (code != 200) return null;
            byte[] data;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_JSON_BYTES) break;
                    out.write(buffer, 0, read);
                }
                data = out.toByteArray();
            }
            JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
            JSONArray results = root.optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            JSONObject first = results.optJSONObject(0);
            if (first == null) return null;
            String trackName = first.optString("trackName", "").trim();
            if (trackName.isEmpty()) {
                trackName = first.optString("trackCensoredName", "").trim();
            }
            return shorten(trackName);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Turns an App Store title like "酷安-分享美好科技生活" into the short home-screen name. */
    static String shorten(String title) {
        if (title == null) return null;
        String name = title.trim();
        if (name.isEmpty()) return name;
        int spaced = name.indexOf(" - ");
        if (spaced > 0) return name.substring(0, spaced).trim();
        int hyphen = name.indexOf('-');
        if (hyphen >= 2) return name.substring(0, hyphen).trim();
        return name;
    }
}