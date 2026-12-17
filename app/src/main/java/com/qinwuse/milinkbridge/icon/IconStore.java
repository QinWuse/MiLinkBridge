package com.qinwuse.milinkbridge.icon;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;

import com.qinwuse.milinkbridge.data.BridgeContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Icon library backed by bundled assets, the local cache and the public
 * iTunes lookup API.
 *
 * <p>Lookup order when rendering: preferred-region cache, any cached region
 * (so switching the App Store region never makes a previously fetched icon
 * disappear), then the bundled icon pack shipped in the APK. When no icon is
 * available and automatic fetching is enabled, a background fetch runs in
 * mainland-China store first and falls back to the US store. Manual pulls
 * never re-download an app that already has an icon (cached or bundled).
 */
public final class IconStore {
    private static final String TAG = "MiLinkBridge";
    private static final String DIR_NAME = "mb_icons";
    private static final String ASSET_DIR = "icons";
    private static final int MAX_ICON_BYTES = 4 * 1024 * 1024;
    private static final int MAX_JSON_BYTES = 256 * 1024;
    private static final String[] AUTO_REGIONS = {"cn", "us"};

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-IconFetch");
        thread.setDaemon(true);
        return thread;
    });
    private static final Set<String> IN_FLIGHT =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> FAILED =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> BUNDLED_MISSING =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> CUSTOM_MISSING =
            Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, Bitmap> MEMORY = new HashMap<>();
    private static volatile String packVersionSeen;

    private IconStore() {
    }

    /** Normalizes an App Store country code; defaults to cn. */
    public static String normalizeRegion(String region) {
        if (region == null) return "cn";
        String trimmed = region.trim().toLowerCase(java.util.Locale.ROOT);
        if (trimmed.length() != 2 || !trimmed.matches("[a-z]{2}")) return "cn";
        return trimmed;
    }

    /** Safe file stem used for cache files and bundled asset names. */
    public static String safeName(String appId) {
        String safe = appId == null ? "" : appId.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.length() > 90) safe = safe.substring(0, 90);
        return safe;
    }

    /** Returns the user-imported custom icon for this app, or null when none exists. */
    public static Bitmap getCustomIcon(Context context, String appId) {
        if (context == null || appId == null || appId.isEmpty()) return null;
        return readCustom(context, appId);
    }

    /**
     * Returns the best available icon without network access: user-imported
     * custom icon first, then preferred-region cache, any other cached region,
     * and finally the bundled icon pack.
     */
    public static Bitmap getCachedIcon(Context context, String appId, String region) {
        if (context == null || appId == null || appId.isEmpty()) return null;
        Bitmap custom = readCustom(context, appId);
        if (custom != null) return custom;
        String selected = normalizeRegion(region);
        Bitmap cached = readAnyCache(context, appId, selected);
        if (cached != null) return cached;
        return readBundled(context, appId);
    }

    /** Drops in-memory icon caches; call after importing or clearing a custom pack. */
    public static void clearMemoryCache() {
        synchronized (MEMORY) {
            MEMORY.clear();
            BUNDLED_MISSING.clear();
            CUSTOM_MISSING.clear();
            packVersionSeen = null;
        }
    }

    /**
     * Returns the best cached/bundled icon, or schedules an automatic fetch
     * (CN then US) when {@code allowFetch} is true and nothing exists.
     */
    public static Bitmap getIcon(Context context, String appId, String region, boolean allowFetch) {
        Bitmap bitmap = getCachedIcon(context, appId, region);
        if (bitmap != null) return bitmap;
        if (allowFetch) prefetchAutoAsync(context, appId);
        return null;
    }

    /** Backwards-compatible alias: cached icon or background fetch. */
    public static Bitmap cachedOrFetch(Context context, String appId, String region) {
        return getIcon(context, appId, region, true);
    }

    /** True when an icon exists in any cache region, memory, or the bundled pack. */
    public static boolean hasIcon(Context context, String appId) {
        return getCachedIcon(context, appId, "cn") != null;
    }

    /**
     * Synchronously ensures an icon for the app exists. Tries mainland China
     * first, then the US store. Returns true when an icon is available after
     * the attempt. Existing icons (cache or bundled) are never re-downloaded.
     */
    public static boolean fetchAutoSync(Context context, String appId) {
        if (context == null || appId == null || appId.isEmpty()) return false;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        if (hasIcon(app, appId)) return true;
        String key = "auto|" + appId;
        FAILED.remove(key);
        boolean ok = fetchWithFallback(app, appId);
        if (!ok) FAILED.add(key);
        return ok || hasIcon(app, appId);
    }

    /** Background automatic prefetch: CN store first, then US store. */
    public static void prefetchAutoAsync(Context context, String appId) {
        if (context == null || appId == null || appId.isEmpty()) return;
        Context resolved = context.getApplicationContext();
        final Context app = resolved == null ? context : resolved;
        if (hasIcon(app, appId)) return;
        String key = "auto|" + appId;
        if (FAILED.contains(key)) return;
        if (!IN_FLIGHT.add(key)) return;
        POOL.execute(() -> {
            try {
                if (hasIcon(app, appId)) return;
                if (!fetchWithFallback(app, appId)) FAILED.add(key);
            } catch (Throwable error) {
                FAILED.add(key);
                Log.w(TAG, "[icon] auto fetch failed for " + appId + ": " + error);
            } finally {
                IN_FLIGHT.remove(key);
            }
        });
    }

    private static boolean fetchWithFallback(Context app, String appId) {
        for (String region : AUTO_REGIONS) {
            try {
                fetch(app, appId, region);
                Log.i(TAG, "[icon] fetched " + appId + " (" + region + ") from App Store");
                return true;
            } catch (Throwable error) {
                Log.w(TAG, "[icon] fetch failed for " + appId + " (" + region + "): " + error);
            }
        }
        return false;
    }

    /**
     * Synchronously downloads the official icon for the given region. Returns
     * the already cached image when present instead of re-downloading it.
     */
    public static Bitmap fetchIconNow(Context context, String appId, String region) throws Exception {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        String selected = normalizeRegion(region);
        Bitmap cached = readCache(app, appId, selected);
        if (cached != null) return cached;
        FAILED.remove(appId + "|" + selected);
        fetch(app, appId, selected);
        Bitmap result = readCache(app, appId, selected);
        if (result == null) throw new IllegalStateException("icon cache missing after fetch");
        return result;
    }

    private static File cacheDir(Context context) {
        return new File(context.getCacheDir(), DIR_NAME);
    }

    private static File cacheFile(Context context, String appId, String region) {
        return new File(cacheDir(context), safeName(appId) + "." + region + ".img");
    }

    /** Reads the exact region variant (memory or disk), without fallbacks. */
    private static Bitmap readCache(Context context, String appId, String region) {
        String key = appId + "|" + region;
        synchronized (MEMORY) {
            Bitmap hit = MEMORY.get(key);
            if (hit != null) return hit;
        }
        try {
            File file = cacheFile(context, appId, region);
            if (!file.isFile() || file.length() == 0) return null;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap == null) return null;
            synchronized (MEMORY) {
                MEMORY.put(key, bitmap);
            }
            return bitmap;
        } catch (Throwable error) {
            Log.w(TAG, "[icon] cache read failed for " + appId + ": " + error);
            return null;
        }
    }

    /**
     * Preferred-region cache first, then any other cached region on disk. This
     * is what keeps icons stable when the user switches App Store regions.
     */
    private static Bitmap readAnyCache(Context context, String appId, String preferredRegion) {
        Bitmap preferred = readCache(context, appId, preferredRegion);
        if (preferred != null) return preferred;
        try {
            File dir = cacheDir(context);
            String prefix = safeName(appId) + ".";
            File[] files = dir.listFiles((d, name) ->
                    name.startsWith(prefix) && name.endsWith(".img"));
            if (files == null || files.length == 0) return null;
            Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
            for (File file : files) {
                String name = file.getName();
                String region = name.substring(prefix.length(), name.length() - 4);
                if (region.isEmpty()) continue;
                Bitmap bitmap = readCache(context, appId, region);
                if (bitmap != null) return bitmap;
            }
        } catch (Throwable error) {
            Log.w(TAG, "[icon] cache scan failed for " + appId + ": " + error);
        }
        return null;
    }

    private static boolean isOwnApp(Context context) {
        return "com.qinwuse.milinkbridge".equals(context.getPackageName());
    }

    private static String readPackVersion(Context context) {
        if (isOwnApp(context)) {
            try {
                return IconPackImporter.readVersionToken(context);
            } catch (Throwable ignored) {
            }
        }
        try (Cursor cursor = context.getContentResolver().query(
                BridgeContract.URI_ICON_PACK_VERSION, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(BridgeContract.COL_VERSION);
                if (index >= 0) {
                    String value = cursor.getString(index);
                    if (value != null && !value.isEmpty()) return value;
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "[icon] pack version query failed: " + error);
        }
        return "0:" + IconPackImporter.customIconCount(context);
    }

    /** User-imported custom icon (highest priority), versioned so packs reload live. */
    private static Bitmap readCustom(Context context, String appId) {
        String version;
        try {
            version = readPackVersion(context);
        } catch (Throwable ignored) {
            version = "0";
        }
        String key = appId + "|custom";
        synchronized (MEMORY) {
            if (packVersionSeen == null || !packVersionSeen.equals(version)) {
                packVersionSeen = version;
                CUSTOM_MISSING.clear();
                BUNDLED_MISSING.clear();
                java.util.Iterator<String> iterator = MEMORY.keySet().iterator();
                while (iterator.hasNext()) {
                    String existing = iterator.next();
                    if (existing.endsWith("|custom") || existing.endsWith("|bundled")) {
                        iterator.remove();
                    }
                }
            }
            Bitmap hit = MEMORY.get(key);
            if (hit != null) return hit;
        }
        if (CUSTOM_MISSING.contains(appId)) return null;
        byte[] data = loadCustomBytes(context, appId);
        if (data == null || data.length == 0) {
            CUSTOM_MISSING.add(appId);
            return null;
        }
        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (bitmap == null) {
            CUSTOM_MISSING.add(appId);
            return null;
        }
        synchronized (MEMORY) {
            MEMORY.put(key, bitmap);
        }
        return bitmap;
    }

    private static byte[] loadCustomBytes(Context context, String appId) {
        if (isOwnApp(context)) {
            try {
                File file = IconPackImporter.customFile(context, appId);
                if (file.isFile() && file.length() > 0) {
                    try (InputStream in = new FileInputStream(file)) {
                        return readAll(in, MAX_ICON_BYTES);
                    }
                }
            } catch (Throwable error) {
                Log.w(TAG, "[icon] custom icon read failed for " + appId + ": " + error);
            }
            return null;
        }
        try (Cursor cursor = context.getContentResolver().query(
                BridgeContract.customIconUri(appId),
                new String[]{BridgeContract.COL_PNG}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(BridgeContract.COL_PNG);
                if (index >= 0) {
                    byte[] blob = cursor.getBlob(index);
                    if (blob != null && blob.length > 0) return blob;
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "[icon] custom icon query failed for " + appId + ": " + error);
        }
        return null;
    }

    /** Bundled icon shipped in assets/icons/<safe>.png. */
    private static Bitmap readBundled(Context context, String appId) {
        String key = appId + "|bundled";
        synchronized (MEMORY) {
            Bitmap hit = MEMORY.get(key);
            if (hit != null) return hit;
        }
        if (BUNDLED_MISSING.contains(appId)) return null;
        byte[] data = loadBundledBytes(context, appId);
        if (data == null || data.length == 0) {
            BUNDLED_MISSING.add(appId);
            return null;
        }
        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (bitmap == null) {
            BUNDLED_MISSING.add(appId);
            return null;
        }
        synchronized (MEMORY) {
            MEMORY.put(key, bitmap);
        }
        return bitmap;
    }

    private static byte[] loadBundledBytes(Context context, String appId) {
        String assetPath = ASSET_DIR + "/" + safeName(appId) + ".png";
        // In the companion app process the asset can be read directly.
        try {
            if (isOwnApp(context)) {
                try (InputStream in = context.getAssets().open(assetPath)) {
                    return readAll(in, MAX_ICON_BYTES);
                }
            }
        } catch (Throwable ignored) {
            // try the provider below
        }
        // The hook runs inside com.milink.service, so ask our provider for the bytes.
        try (Cursor cursor = context.getContentResolver().query(
                BridgeContract.bundledIconUri(appId),
                new String[]{BridgeContract.COL_PNG}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(BridgeContract.COL_PNG);
                if (index >= 0) {
                    byte[] blob = cursor.getBlob(index);
                    if (blob != null && blob.length > 0) return blob;
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "[icon] bundled icon query failed for " + appId + ": " + error);
        }
        return null;
    }

    private static byte[] readAll(InputStream in, int maxBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) throw new IllegalStateException("icon too large");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void fetch(Context context, String appId, String region) throws Exception {
        String encoded = java.net.URLEncoder.encode(appId, StandardCharsets.UTF_8.name());
        String json = getText("https://itunes.apple.com/lookup?bundleId=" + encoded + "&country=" + region);
        String iconUrl = parseArtworkUrl(json);
        if (iconUrl == null) {
            throw new IllegalStateException("no lookup result in store " + region);
        }
        byte[] icon = getBytes(iconUrl);
        if (icon.length < 200 || icon.length > MAX_ICON_BYTES) {
            throw new IllegalStateException("unexpected icon size " + icon.length);
        }
        Bitmap probe = BitmapFactory.decodeByteArray(icon, 0, icon.length);
        if (probe == null) {
            throw new IllegalStateException("icon not decodable");
        }
        Bitmap rounded = roundCorners(probe, 0.22f);
        if (rounded != null && rounded != probe) {
            Log.i(TAG, "[icon] rounded " + appId
                    + " corner-before=" + Integer.toHexString(probe.getPixel(2, 2))
                    + " corner-after=" + Integer.toHexString(rounded.getPixel(2, 2)));
            if (!probe.isRecycled()) probe.recycle();
            probe = rounded;
        }
        byte[] encodedIcon = encodePng(probe);
        File target = cacheFile(context, appId, region);
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IllegalStateException("cannot create cache dir");
        }
        File temp = new File(parent, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(encodedIcon);
            out.flush();
        }
        if (!temp.renameTo(target)) {
            try (FileOutputStream out = new FileOutputStream(target)) {
                out.write(encodedIcon);
                out.flush();
            }
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
        synchronized (MEMORY) {
            MEMORY.put(appId + "|" + region, probe);
        }
    }

    /** Compresses a bitmap to PNG bytes (preserving the alpha channel). */
    private static byte[] encodePng(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    private static String parseArtworkUrl(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray results = root.optJSONArray("results");
        if (results == null || results.length() == 0) return null;
        JSONObject first = results.optJSONObject(0);
        if (first == null) return null;
        String url = first.optString("artworkUrl512", "");
        if (url.isEmpty()) url = first.optString("artworkUrl100", "");
        if (url.isEmpty()) return null;
        // Prefer the 512px rendition when only artworkUrl100 is available.
        return url.replace("100x100bb", "512x512bb");
    }

    private static String getText(String url) throws Exception {
        byte[] data = getBytes(url, MAX_JSON_BYTES);
        return new String(data, StandardCharsets.UTF_8);
    }

    private static byte[] getBytes(String url) throws Exception {
        return getBytes(url, MAX_ICON_BYTES);
    }

    private static byte[] getBytes(String url, int maxBytes) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "MiLinkBridge/1.0");
            connection.setInstanceFollowRedirects(true);
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > maxBytes) throw new IllegalStateException("response too large");
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    /** Draws the icon inside a squircle mask so it matches launcher rounding. */
    public static Bitmap roundCorners(Bitmap source, float radiusFactor) {
        if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) return null;
        int w = source.getWidth();
        int h = source.getHeight();
        int size = Math.min(w, h);
        try {
            Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            Rect src = new Rect((w - size) / 2, (h - size) / 2, (w + size) / 2, (h + size) / 2);
            Rect dst = new Rect(0, 0, size, size);
            canvas.save();
            android.graphics.Path clip = new android.graphics.Path();
            RectF rect = new RectF(0, 0, size, size);
            float radius = size * radiusFactor;
            clip.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW);
            canvas.clipPath(clip);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setFilterBitmap(true);
            canvas.drawBitmap(source, src, dst, paint);
            canvas.restore();
            return output;
        } catch (Throwable error) {
            Log.w(TAG, "[icon] roundCorners failed: " + error);
            return source;
        }
    }
}
