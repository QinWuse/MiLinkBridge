package com.qinwuse.milinkbridge.icon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;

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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * On-demand icon library backed by the public iTunes lookup API.
 *
 * <p>Given an iOS bundle id (e.g. {@code net.colorfulclouds.app.pro}), we ask
 * {@code itunes.apple.com/lookup?bundleId=...} for the official App Store icon
 * and cache the image under MiLink's cache dir. Downloads run on a background
 * thread; the first notification for an unknown app still renders the local
 * lettermark badge and later notifications pick up the downloaded icon.
 */
public final class IconStore {
    private static final String TAG = "MiLinkBridge";
    private static final String DIR_NAME = "mb_icons";
    private static final int MAX_ICON_BYTES = 4 * 1024 * 1024;
    private static final int MAX_JSON_BYTES = 256 * 1024;

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-IconFetch");
        thread.setDaemon(true);
        return thread;
    });
    private static final Set<String> IN_FLIGHT =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> FAILED =
            Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, Bitmap> MEMORY = new HashMap<>();

    private IconStore() {
    }

    /** Normalizes an App Store country code; defaults to cn. */
    public static String normalizeRegion(String region) {
        if (region == null) return "cn";
        String trimmed = region.trim().toLowerCase(java.util.Locale.ROOT);
        if (trimmed.length() != 2 || !trimmed.matches("[a-z]{2}")) return "cn";
        return trimmed;
    }

    /** Returns the cached App Store icon for this region, or null and kicks off a download. */
    public static Bitmap cachedOrFetch(Context context, String appId, String region) {
        String selected = normalizeRegion(region);
        Bitmap cached = readCache(context, appId, selected);
        if (cached != null) return cached;
        schedule(context, appId, selected);
        return null;
    }

    /**
     * Synchronously downloads the official icon for the given region, replacing any
     * cached copy. Intended to be called from a background thread (manual pull button).
     */
    public static Bitmap fetchIconNow(Context context, String appId, String region) throws Exception {
        String selected = normalizeRegion(region);
        String key = appId + "|" + selected;
        FAILED.remove(key);
        synchronized (MEMORY) {
            MEMORY.remove(key);
        }
        File existing = cacheFile(context, appId, selected);
        if (existing.exists() && !existing.delete()) {
            // Overwrite below anyway; a failed delete only means we reuse the same path.
        }
        fetch(context.getApplicationContext(), appId, selected);
        Bitmap result = readCache(context, appId, selected);
        if (result == null) throw new IllegalStateException("icon cache missing after fetch");
        return result;
    }

    private static File cacheFile(Context context, String appId, String region) {
        String safe = appId.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.length() > 90) safe = safe.substring(0, 90);
        File dir = new File(context.getCacheDir(), DIR_NAME);
        return new File(dir, safe + "." + region + ".img");
    }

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

    private static void schedule(Context context, String appId, String region) {
        if (appId == null || appId.isEmpty()) return;
        String key = appId + "|" + region;
        if (FAILED.contains(key)) return;
        if (!IN_FLIGHT.add(key)) return;
        Context appContext = context.getApplicationContext();
        POOL.execute(() -> {
            try {
                fetch(appContext, appId, region);
                Log.i(TAG, "[icon] fetched " + appId + " (" + region + ") from App Store");
            } catch (Throwable error) {
                FAILED.add(key);
                Log.w(TAG, "[icon] fetch failed for " + appId + " (" + region + "): " + error);
            } finally {
                IN_FLIGHT.remove(key);
            }
        });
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
    private static Bitmap roundCorners(Bitmap source, float radiusFactor) {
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
