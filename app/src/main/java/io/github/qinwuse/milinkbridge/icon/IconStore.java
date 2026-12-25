package io.github.qinwuse.milinkbridge.icon;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.Log;

import io.github.qinwuse.milinkbridge.data.BridgeContract;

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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Icon library backed by the local cache and the public iTunes lookup API.
 *
 * <p>Lookup order when rendering: user-imported custom icon, preferred-region
 * cache, any cached region (so changing the App Store region order never makes
 * a previously fetched icon disappear). When no icon is available and automatic
 * fetching is enabled, the configured App Store region priority list is tried
 * in order until one store returns the icon. For the very first notification
 * of a new iOS app, {@link #fetchForNotificationSync(Context, String, long)}
 * waits briefly for the prefetched icon so it can be shown immediately instead
 * of falling back to a letter badge.
 */
public final class IconStore {
    private static final String TAG = "MiLinkBridge";
    private static final String DIR_NAME = "mb_icons";
    private static final int MAX_ICON_BYTES = 4 * 1024 * 1024;
    private static final int MAX_JSON_BYTES = 256 * 1024;
    private static final long NOTIFICATION_PREFETCH_WAIT_MS = 5000L;

    /**
     * All App Store storefront regions. The selectable region picker shows
     * every code in this order, while only regions explicitly selected by the
     * user (default: mainland China only) are used for icon lookup.
     */
    private static final String[] ALL_REGION_CODES = {
            "cn", "hk", "tw", "mo", "us", "jp", "kr", "sg", "gb", "de",
            "fr", "ca", "au", "my", "th", "vn", "id", "ph", "in", "it",
            "es", "nl", "se", "ch", "ru", "br", "mx", "tr", "ae", "sa",
            "il", "nz", "ie", "be", "at", "pt", "pl", "cz", "dk", "no",
            "fi", "gr", "hu", "ro", "za", "eg", "ar", "cl", "co", "pe",
            "af", "ag", "ai", "al", "am", "ao", "az", "ba", "bb", "bf",
            "bg", "bh", "bj", "bm", "bn", "bo", "bs", "bt", "bw", "by",
            "bz", "cd", "cg", "ci", "cm", "cr", "cv", "cy", "dm", "do",
            "dz", "ec", "ee", "fj", "ga", "gd", "ge", "gh", "gm", "gt",
            "gw", "gy", "hn", "hr", "iq", "is", "jm", "jo", "ke", "kg",
            "kh", "kn", "kw", "ky", "kz", "la", "lb", "lc", "lk", "lr",
            "lt", "lu", "lv", "ly", "ma", "md", "me", "mg", "mk", "ml",
            "mm", "mn", "mr", "ms", "mt", "mu", "mv", "mw", "mz", "na",
            "ne", "ng", "ni", "np", "om", "pa", "pg", "pk", "py", "qa",
            "rs", "rw", "sb", "sc", "si", "sk", "sl", "sm", "sn", "sr",
            "st", "sv", "sz", "tc", "td", "tj", "tm", "tn", "tt", "tz",
            "ua", "ug", "uy", "uz", "vc", "ve", "vg", "vu", "ws", "xk",
            "ye", "zm", "zw"
    };
    private static final List<String> ALL_REGIONS =
            Collections.unmodifiableList(Arrays.asList(ALL_REGION_CODES));
    /** Default selection: mainland China only; other storefronts are opt-in. */
    private static final List<String> DEFAULT_REGIONS =
            Collections.unmodifiableList(Collections.singletonList("cn"));

    private static final Map<String, String> REGION_NAME_OVERRIDES = new HashMap<>();

    static {
        REGION_NAME_OVERRIDES.put("cn", "中国大陆");
        REGION_NAME_OVERRIDES.put("hk", "中国香港");
        REGION_NAME_OVERRIDES.put("tw", "中国台湾");
        REGION_NAME_OVERRIDES.put("mo", "中国澳门");
        REGION_NAME_OVERRIDES.put("us", "美国");
        REGION_NAME_OVERRIDES.put("jp", "日本");
        REGION_NAME_OVERRIDES.put("kr", "韩国");
        REGION_NAME_OVERRIDES.put("sg", "新加坡");
        REGION_NAME_OVERRIDES.put("gb", "英国");
        REGION_NAME_OVERRIDES.put("de", "德国");
        REGION_NAME_OVERRIDES.put("fr", "法国");
        REGION_NAME_OVERRIDES.put("ca", "加拿大");
        REGION_NAME_OVERRIDES.put("au", "澳大利亚");
        REGION_NAME_OVERRIDES.put("nz", "新西兰");
        REGION_NAME_OVERRIDES.put("ru", "俄罗斯");
        REGION_NAME_OVERRIDES.put("br", "巴西");
        REGION_NAME_OVERRIDES.put("mx", "墨西哥");
        REGION_NAME_OVERRIDES.put("tr", "土耳其");
        REGION_NAME_OVERRIDES.put("ae", "阿联酋");
        REGION_NAME_OVERRIDES.put("sa", "沙特阿拉伯");
        REGION_NAME_OVERRIDES.put("za", "南非");
        REGION_NAME_OVERRIDES.put("in", "印度");
        REGION_NAME_OVERRIDES.put("id", "印度尼西亚");
        REGION_NAME_OVERRIDES.put("my", "马来西亚");
        REGION_NAME_OVERRIDES.put("th", "泰国");
        REGION_NAME_OVERRIDES.put("vn", "越南");
        REGION_NAME_OVERRIDES.put("ph", "菲律宾");
    }

    private static volatile List<String> preferredRegions = DEFAULT_REGIONS;
    private static volatile String packVersionSeen;

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-IconFetch");
        thread.setDaemon(true);
        return thread;
    });
    /** Dedicated pool so notification waiting never blocks the UI's manual pull queue. */
    private static final ExecutorService NOTIFICATION_POOL = Executors.newFixedThreadPool(2, r -> {
        Thread thread = new Thread(r, "MB-IconNotify");
        thread.setDaemon(true);
        return thread;
    });
    private static final Set<String> IN_FLIGHT =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> FAILED =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> CUSTOM_MISSING =
            Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, Bitmap> MEMORY = new HashMap<>();

    private IconStore() {
    }

    /** Normalizes an App Store country code; defaults to cn. */
    public static String normalizeRegion(String region) {
        if (region == null) return "cn";
        String trimmed = region.trim().toLowerCase(Locale.ROOT);
        if (trimmed.length() != 2 || !trimmed.matches("[a-z]{2}")) return "cn";
        return trimmed;
    }

    /** Every selectable App Store storefront, in the picker's display order. */
    public static List<String> allRegions() {
        return new ArrayList<>(ALL_REGIONS);
    }

    /** Default lookup priority: mainland China only until other regions are added. */
    public static List<String> defaultRegions() {
        return new ArrayList<>(DEFAULT_REGIONS);
    }

    /** Current region priority used by automatic and manual icon downloads. */
    public static List<String> getPreferredRegions() {
        List<String> regions = preferredRegions;
        return regions == null || regions.isEmpty()
                ? defaultRegions()
                : new ArrayList<>(regions);
    }

    /** Replaces the selected region priority list, dropping duplicates/invalid codes. */
    public static void setPreferredRegions(List<String> regions) {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        if (regions != null) {
            for (String region : regions) {
                if (region == null) continue;
                String trimmed = region.trim().toLowerCase(Locale.ROOT);
                if (trimmed.length() == 2 && trimmed.matches("[a-z]{2}")) {
                    ordered.add(trimmed);
                }
            }
        }
        if (ordered.isEmpty()) ordered.addAll(DEFAULT_REGIONS);
        preferredRegions = Collections.unmodifiableList(new ArrayList<>(ordered));
    }

    /**
     * Reads the user's selected region priority list from shared config. Only
     * explicitly selected regions are returned (default: cn). Old single-region
     * configs keep that region as the selection. A saved list that exactly
     * matches the old "all regions" default is migrated to cn-only so upgrading
     * users also get the new opt-in behavior.
     */
    public static List<String> regionsFromConfig(JSONObject root) {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        boolean hasArray = false;
        if (root != null) {
            JSONArray array = root.optJSONArray(BridgeContract.KEY_REGIONS);
            if (array != null) {
                hasArray = true;
                for (int i = 0; i < array.length(); i++) {
                    String code = array.optString(i, "").trim().toLowerCase(Locale.ROOT);
                    if (code.length() == 2 && code.matches("[a-z]{2}")) ordered.add(code);
                }
            }
            if (!hasArray) {
                String legacy = root.optString(BridgeContract.KEY_REGION, "")
                        .trim().toLowerCase(Locale.ROOT);
                if (legacy.length() == 2 && legacy.matches("[a-z]{2}")) ordered.add(legacy);
            }
        }
        if (hasArray && new ArrayList<>(ordered).equals(ALL_REGIONS)) {
            // Legacy v1.1.5 saved its all-regions default whenever any setting changed.
            ordered.clear();
            ordered.addAll(DEFAULT_REGIONS);
        }
        if (ordered.isEmpty()) ordered.addAll(DEFAULT_REGIONS);
        return new ArrayList<>(ordered);
    }

    /** Human-readable storefront name with its two-letter code, e.g. 中国大陆(CN). */
    public static String regionDisplayName(String region) {
        String code = normalizeRegion(region);
        String upper = code.toUpperCase(Locale.ROOT);
        String name = REGION_NAME_OVERRIDES.get(code);
        if (name == null) {
            try {
                name = new Locale.Builder().setRegion(upper).build()
                        .getDisplayCountry(Locale.SIMPLIFIED_CHINESE);
            } catch (Throwable ignored) {
                name = null;
            }
            if (name == null || name.isEmpty() || name.equalsIgnoreCase(upper)) name = upper;
        }
        return name + "(" + upper + ")";
    }

    /** Safe file stem used for cache files and custom icon files. */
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
     * custom icon first, then preferred-region cache and any other cached region.
     */
    public static Bitmap getCachedIcon(Context context, String appId, String region) {
        if (context == null || appId == null || appId.isEmpty()) return null;
        Bitmap custom = readCustom(context, appId);
        if (custom != null) return custom;
        String selected = normalizeRegion(region);
        return readAnyCache(context, appId, selected);
    }

    /** Drops in-memory icon caches; call after importing or clearing a custom pack. */
    public static void clearMemoryCache() {
        synchronized (MEMORY) {
            MEMORY.clear();
            CUSTOM_MISSING.clear();
            packVersionSeen = null;
        }
    }

    /**
     * Returns the best cached icon, or schedules an automatic fetch
     * (configured App Store region priority) when {@code allowFetch} is true
     * and nothing exists.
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

    /** True when an icon exists in any cache region, memory, or the custom pack. */
    public static boolean hasIcon(Context context, String appId) {
        return getCachedIcon(context, appId, preferredRegion()) != null;
    }

    /**
     * Synchronously ensures an icon for the app exists. Tries the configured
     * App Store region priority order and returns true when an icon is
     * available after the attempt. Existing icons are never re-downloaded.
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

    /** Background automatic prefetch using the configured region priority order. */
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

    /**
     * Used right before a notification is built: if the app icon is not cached
     * yet, starts (or joins) a background fetch and waits a short bounded time
     * for it so the very first notification can already show the real icon.
     * The fetch continues in the background even if the wait times out.
     */
    public static Bitmap fetchForNotificationSync(Context context, String appId, long timeoutMs) {
        if (context == null || appId == null || appId.isEmpty()) return null;
        Context resolved = context.getApplicationContext();
        final Context app = resolved == null ? context : resolved;
        Bitmap cached = readAvailableCache(app, appId);
        if (cached != null) return cached;
        String key = "auto|" + appId;
        if (FAILED.contains(key)) return null;
        long waitMs = timeoutMs > 0 ? timeoutMs : NOTIFICATION_PREFETCH_WAIT_MS;
        long start = SystemClock.elapsedRealtime();
        if (IN_FLIGHT.add(key)) {
            NOTIFICATION_POOL.execute(() -> {
                try {
                    if (readAvailableCache(app, appId) != null) return;
                    if (!fetchWithFallback(app, appId)) FAILED.add(key);
                } catch (Throwable error) {
                    FAILED.add(key);
                    Log.w(TAG, "[icon] notification fetch failed for " + appId + ": " + error);
                } finally {
                    IN_FLIGHT.remove(key);
                }
            });
        }
        long deadline = start + waitMs;
        while (SystemClock.elapsedRealtime() < deadline) {
            Bitmap hit = readAvailableCache(app, appId);
            if (hit != null) {
                Log.i(TAG, "[icon] first-notification prefetch ok " + appId
                        + " waited=" + (SystemClock.elapsedRealtime() - start) + "ms");
                return hit;
            }
            if (!IN_FLIGHT.contains(key)) break;
            try {
                Thread.sleep(70L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        Bitmap result = readAvailableCache(app, appId);
        if (result == null) {
            Log.i(TAG, "[icon] first-notification prefetch wait over " + appId
                    + " waited=" + (SystemClock.elapsedRealtime() - start) + "ms");
        }
        return result;
    }

    private static String preferredRegion() {
        List<String> regions = preferredRegions;
        return regions == null || regions.isEmpty() ? "cn" : regions.get(0);
    }

    private static Bitmap readAvailableCache(Context app, String appId) {
        return readAnyCache(app, appId, preferredRegion());
    }

    private static boolean fetchWithFallback(Context app, String appId) {
        List<String> regions = getPreferredRegions();
        int consecutiveNetworkErrors = 0;
        for (int i = 0; i < regions.size(); i++) {
            String region = regions.get(i);
            try {
                fetch(app, appId, region);
                Log.i(TAG, "[icon] fetched " + appId + " (" + region + ") from App Store"
                        + " priority=" + (i + 1) + "/" + regions.size());
                return true;
            } catch (NoLookupResultException notFound) {
                // This storefront does not carry the app: continue with the next region.
                consecutiveNetworkErrors = 0;
            } catch (Throwable error) {
                consecutiveNetworkErrors++;
                Log.w(TAG, "[icon] fetch failed for " + appId + " (" + region + "): " + error);
                // Two consecutive network-level failures mean the App Store host is
                // unreachable; stop instead of waiting through every storefront.
                if (consecutiveNetworkErrors >= 2) {
                    Log.w(TAG, "[icon] fallback aborted for " + appId + " after network errors"
                            + " tried=" + (i + 1) + "/" + regions.size());
                    break;
                }
            }
        }
        Log.w(TAG, "[icon] no App Store icon for " + appId
                + " after trying " + regions.size() + " regions");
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
        return "io.github.qinwuse.milinkbridge".equals(context.getPackageName());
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
                java.util.Iterator<String> iterator = MEMORY.keySet().iterator();
                while (iterator.hasNext()) {
                    String existing = iterator.next();
                    if (existing.endsWith("|custom")) {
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

    /** Raised when a storefront has no lookup result for this bundle id. */
    private static final class NoLookupResultException extends Exception {
        NoLookupResultException(String message) {
            super(message);
        }
    }

    private static void fetch(Context context, String appId, String region) throws Exception {
        String encoded = java.net.URLEncoder.encode(appId, StandardCharsets.UTF_8.name());
        String json = getText("https://itunes.apple.com/lookup?bundleId=" + encoded + "&country=" + region);
        String iconUrl = parseArtworkUrl(json);
        if (iconUrl == null) {
            throw new NoLookupResultException("no lookup result in store " + region);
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
