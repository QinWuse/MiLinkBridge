package io.github.qinwuse.milinkbridge.xposed;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.os.SystemClock;
import android.util.Log;

import io.github.qinwuse.milinkbridge.data.BridgeContract;
import io.github.qinwuse.milinkbridge.icon.IconStore;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client used inside the MiLink process to sync with the MiLink Bridge app:
 * reads per-app switches from the exported provider (cached briefly) and
 * appends notification history entries asynchronously.
 */
final class BridgeClient {
    private static final String TAG = "MiLinkBridge";
    private static final long CONFIG_TTL_MS = 2000;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-BridgeClient");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile Map<String, Boolean> appSwitches;
    private static volatile String appStoreRegion = BridgeContract.DEFAULT_REGION;
    private static volatile List<String> appStoreRegions = IconStore.defaultRegions();
    private static volatile boolean dedupEnabled = true;
    private static volatile boolean debugRepushEnabled = false;
    private static volatile boolean autoIconEnabled = true;
    private static volatile String fromName = "";
    private static volatile boolean flipAutoInnerEnabled = false;
    private static volatile boolean tabletSpoofEnabled = false;
    private static volatile boolean smsSyncEnabled = true;
    private static volatile boolean dialerIphoneSelectorEnabled = true;
    private static volatile String defaultDialRoute = "";
    private static volatile long configLoadedAt;
    private static final AtomicBoolean REFRESHING = new AtomicBoolean(false);

    private static volatile ScheduledExecutorService heartbeatScheduler;
    private static volatile Context heartbeatContext;
    private static volatile String hooksSummary = "unknown";
    private static volatile String hookDetail = "";
    private static volatile String milinkVersion = "unknown";
    private static volatile String hostProcess = "";

    private BridgeClient() {
    }

    /** Stores the hook install summary (safe to call without a Context). */
    static void configure(String hooks, String version) {
        configure(hooks, version, "");
    }

    static void configure(String hooks, String version, String detail) {
        hooksSummary = hooks == null || hooks.isEmpty() ? "unknown" : hooks;
        hookDetail = detail == null ? "" : detail;
        if (version != null && !version.isEmpty()) milinkVersion = version;
        if (hostProcess.isEmpty()) hostProcess = currentProcessName();
    }

    private static String currentProcessName() {
        try {
            String name = android.app.Application.getProcessName();
            return name == null ? "" : name;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String safeProcessKey() {
        String proc = hostProcess;
        if (proc == null || proc.isEmpty()) {
            proc = currentProcessName();
            if (!proc.isEmpty()) hostProcess = proc;
        }
        if (proc == null || proc.isEmpty()) return "";
        return proc.replaceAll("[^A-Za-z0-9_.-]", "_");
    }

    /**
     * Binds a host Application context without calling back into
     * ConnectionHooks (used by ConnectionHooks after it obtains a late context).
     */
    static void attachHostContext(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        if (appContext == null) appContext = context;
        heartbeatContext = appContext;
        if ("unknown".equals(milinkVersion)) {
            try {
                String version = appContext.getPackageManager()
                        .getPackageInfo("com.milink.service", 0).versionName;
                if (version != null && !version.isEmpty()) milinkVersion = version;
            } catch (Throwable ignored) {
            }
        }
        writeHeartbeat();
        startHeartbeatScheduler();
    }

    /**
     * Ensures the periodic heartbeat is running. Called lazily from hooks that
     * already hold a valid Context, because the host Application may be null
     * at module-load time.
     */
    static void ensureHeartbeat(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        if (appContext == null) appContext = context;
        heartbeatContext = appContext;
        ConnectionHooks.attachContext(appContext);
        attachHostContext(appContext);
    }

    private static void startHeartbeatScheduler() {
        if (heartbeatScheduler != null) return;
        synchronized (BridgeClient.class) {
            if (heartbeatScheduler != null) return;
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "MB-Heartbeat");
                thread.setDaemon(true);
                return thread;
            });
            scheduler.scheduleAtFixedRate(() -> {
                try {
                    writeHeartbeat();
                } catch (Throwable ignored) {
                }
            }, 30, 30, TimeUnit.SECONDS);
            heartbeatScheduler = scheduler;
        }
    }

    private static void writeHeartbeat() {
        Context context = heartbeatContext;
        if (context == null) return;
        ContentValues values = new ContentValues();
        values.put(BridgeContract.STATUS_HEARTBEAT, String.valueOf(System.currentTimeMillis()));
        values.put(BridgeContract.STATUS_HOOKS, hooksSummary);
        values.put(BridgeContract.STATUS_MILINK_VERSION, milinkVersion);
        String procKey = safeProcessKey();
        if (!procKey.isEmpty()) {
            values.put("hooks:" + procKey, hooksSummary);
            if (!hookDetail.isEmpty()) values.put("hookdetail:" + procKey, hookDetail);
        }
        try {
            context.getContentResolver().update(BridgeContract.URI_STATUS, values, null, null);
        } catch (Throwable error) {
            Log.w(TAG, "[sync] heartbeat write failed: " + error);
        }
    }

    /** Records that an iPhone notification was just observed (connection signal). */
    static void noteDeviceActivity(Context context, String device) {
        if (context == null) return;
        ensureHeartbeat(context);
        Context appContext = context.getApplicationContext();
        IO.execute(() -> {
            try {
                ContentValues values = new ContentValues();
                values.put(BridgeContract.STATUS_LAST_NOTIFICATION, String.valueOf(System.currentTimeMillis()));
                if (device != null && !device.isEmpty()) {
                    values.put(BridgeContract.STATUS_LAST_DEVICE, device);
                }
                appContext.getContentResolver().update(BridgeContract.URI_STATUS, values, null, null);
            } catch (Throwable error) {
                Log.w(TAG, "[sync] device activity write failed: " + error);
            }
        });
    }

    /** First App Store country code in the priority list (defaults to cn). */
    static String getRegion() {
        String value = appStoreRegion;
        return value == null || value.isEmpty() ? BridgeContract.DEFAULT_REGION : value;
    }

    /** Ordered App Store region priority list for automatic icon downloads. */
    static List<String> getRegions() {
        List<String> regions = appStoreRegions;
        return regions == null || regions.isEmpty() ? IconStore.defaultRegions() : regions;
    }

    /** Whether notification deduplication is enabled in the companion app (defaults to true). */
    static boolean isDedupEnabled(Context context) {
        refreshConfigIfStale(context);
        return dedupEnabled;
    }

    /**
     * Debug mode: show every notification MiLink re-pushes after a restart and
     * bypass deduplication. Disabled by default for daily use.
     */
    static boolean isDebugRepushEnabled(Context context) {
        refreshConfigIfStale(context);
        return debugRepushEnabled;
    }

    /** Whether missing app icons are fetched automatically (defaults to true). */
    static boolean isAutoIconEnabled(Context context) {
        refreshConfigIfStale(context);
        return autoIconEnabled;
    }

    /**
     * Custom label replacing the iPhone device name in notification titles
     * ("… | iPhone") and "来自 iPhone" subtitles. Empty means use the real name.
     */
    static String getFromName(Context context) {
        refreshConfigIfStale(context);
        String value = fromName;
        return value == null ? "" : value;
    }

    /** Experimental: switch MIX Flip 2 to the inner screen while mirroring to iPhone (default false). */
    static boolean isFlipAutoInnerEnabled(Context context) {
        refreshConfigIfStale(context);
        return flipAutoInnerEnabled;
    }

    /** Whether incoming iPhone SMS should be written to the system Messages inbox (default true). */
    static boolean isSmsSyncEnabled(Context context) {
        refreshConfigIfStale(context);
        return smsSyncEnabled;
    }

    /** Whether the Phone app should show the top-left iPhone/SIM route selector (default true). */
    static boolean isDialerIphoneSelectorEnabled(Context context) {
        refreshConfigIfStale(context);
        return dialerIphoneSelectorEnabled;
    }

    /** Configured default dial route; empty means not explicitly set (legacy/auto). */
    static String getDefaultDialRoute(Context context) {
        refreshConfigIfStale(context);
        String value = defaultDialRoute;
        return value == null ? "" : value;
    }

    /** Forces a synchronous config reload after the caller updates the provider. */
    static void reloadConfig(Context context) {
        if (context != null) loadConfigSync(context);
    }

    /** Queues an incoming iPhone SMS for insertion into the system inbox. */
    static void syncSms(Context context, String appId, String title, String subtitle,
                        String message, String date) {
        if (context == null || message == null || message.trim().isEmpty()) return;
        String bundle = appId == null ? "" : appId.trim();
        if (!bundle.equalsIgnoreCase("com.apple.mobilesms")) return;
        if (!isSmsSyncEnabled(context)) return;
        String address = title == null ? "" : title.trim();
        if (address.isEmpty()) address = subtitle == null ? "" : subtitle.trim();
        if (address.isEmpty()) address = "iPhone";
        final String sender = address;
        final String body = message;
        Long parsed = NotificationDedup.parseAncsDate(date);
        final long time = parsed == null || parsed <= 0 ? System.currentTimeMillis() : parsed;
        final Context appContext = context.getApplicationContext();
        IO.execute(() -> {
            try {
                ContentValues values = new ContentValues();
                values.put(BridgeContract.COL_TIME, System.currentTimeMillis());
                values.put(BridgeContract.COL_DATE, time);
                values.put(BridgeContract.COL_ADDRESS, sender);
                values.put(BridgeContract.COL_BODY, body);
                appContext.getContentResolver().insert(BridgeContract.URI_SMS, values);
            } catch (Throwable error) {
                Log.w(TAG, "[sms] queue failed: " + error);
            }
        });
    }

    /** Last Application context seen by the hook process, when available. */
    static Context peekContext() {
        return heartbeatContext;
    }

    private static void refreshConfigIfStale(Context context) {
        if (context == null) return;
        Map<String, Boolean> map = appSwitches;
        long now = SystemClock.elapsedRealtime();
        if (map == null) {
            loadConfigSync(context);
        } else if (now - configLoadedAt > CONFIG_TTL_MS) {
            refreshAsync(context);
        }
    }

    /** Returns true when notifications from this iOS bundle id may be shown. */
    static boolean isAppEnabled(Context context, String appId) {
        if (context == null || appId == null || appId.isEmpty()) return true;
        Map<String, Boolean> map = appSwitches;
        long now = SystemClock.elapsedRealtime();
        if (map == null) {
            map = loadConfigSync(context);
        } else if (now - configLoadedAt > CONFIG_TTL_MS) {
            refreshAsync(context);
        }
        Boolean value = map.get(appId);
        if (value == null && "com.xiaomi.hyperConnect".equals(appId)) {
            // 小米互联服务会镜像本机通知，默认关闭以避免在两个设备之间反复横跳
            return false;
        }
        return value == null || value;
    }

    /** Returns whether the Xiaomi tablet should advertise itself as a phone. */
    static boolean isTabletSpoofEnabled(Context context) {
        if (context == null) return tabletSpoofEnabled;
        Map<String, Boolean> map = appSwitches;
        long now = SystemClock.elapsedRealtime();
        if (map == null) {
            loadConfigSync(context);
        } else if (now - configLoadedAt > CONFIG_TTL_MS) {
            refreshAsync(context);
        }
        return tabletSpoofEnabled;
    }

    /** Snapshot of a notification posted natively on the Xiaomi phone. */
    static final class LocalNote {
        final String pkg;
        final String title;
        final String text;
        final long time;

        LocalNote(String pkg, String title, String text, long time) {
            this.pkg = pkg == null ? "" : pkg;
            this.title = title == null ? "" : title;
            this.text = text == null ? "" : text;
            this.time = time;
        }
    }

    /**
     * Stores a native Xiaomi notification so that a matching iPhone mirror can
     * be skipped. Written synchronously from the outgoing hook to avoid racing
     * with the incoming notification that usually arrives right after it.
     */
    static void recordLocalNotification(Context context, String pkg, String title, String text) {
        if (context == null || pkg == null || pkg.isEmpty()) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        try {
            ContentValues values = new ContentValues();
            values.put(BridgeContract.COL_TIME, System.currentTimeMillis());
            values.put(BridgeContract.COL_PKG, pkg);
            values.put(BridgeContract.COL_TITLE, title == null ? "" : title);
            values.put(BridgeContract.COL_TEXT, text == null ? "" : text);
            app.getContentResolver().insert(BridgeContract.URI_LOCAL, values);
        } catch (Throwable error) {
            Log.w(TAG, "[sync] local note write failed: " + error);
        }
    }

    /** Reads recent native Xiaomi notifications for duplicate matching. */
    static List<LocalNote> queryLocalNotes(Context context) {
        if (context == null) return Collections.emptyList();
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        List<LocalNote> notes = new ArrayList<>();
        try (Cursor cursor = app.getContentResolver().query(
                BridgeContract.URI_LOCAL, null, null, null, null)) {
            if (cursor == null) return notes;
            int pkgIndex = cursor.getColumnIndex(BridgeContract.COL_PKG);
            int titleIndex = cursor.getColumnIndex(BridgeContract.COL_TITLE);
            int textIndex = cursor.getColumnIndex(BridgeContract.COL_TEXT);
            int timeIndex = cursor.getColumnIndex(BridgeContract.COL_TIME);
            while (cursor.moveToNext()) {
                notes.add(new LocalNote(
                        pkgIndex >= 0 ? cursor.getString(pkgIndex) : "",
                        titleIndex >= 0 ? cursor.getString(titleIndex) : "",
                        textIndex >= 0 ? cursor.getString(textIndex) : "",
                        timeIndex >= 0 ? cursor.getLong(timeIndex) : 0L));
            }
        } catch (Throwable error) {
            Log.w(TAG, "[sync] local note query failed: " + error);
        }
        return notes;
    }

    /** Stores one notification history record (fire-and-forget). */
    static void recordHistory(Context context, String appId, String title, String message,
                              String device, int uid, int status) {
        if (context == null || appId == null || appId.isEmpty()) return;
        Context appContext = context.getApplicationContext();
        IO.execute(() -> {
            try {
                ContentResolver resolver = appContext.getContentResolver();
                ContentValues values = new ContentValues();
                values.put(BridgeContract.COL_TIME, System.currentTimeMillis());
                values.put(BridgeContract.COL_APP_ID, appId);
                values.put(BridgeContract.COL_TITLE, title == null ? "" : title);
                values.put(BridgeContract.COL_MESSAGE, message == null ? "" : message);
                values.put(BridgeContract.COL_DEVICE, device == null ? "" : device);
                values.put(BridgeContract.COL_UID, uid);
                values.put(BridgeContract.COL_STATUS, status);
                resolver.insert(BridgeContract.URI_HISTORY, values);
            } catch (Throwable error) {
                Log.w(TAG, "[sync] history write failed: " + error);
            }
        });
    }

    private static void refreshAsync(Context context) {
        if (!REFRESHING.compareAndSet(false, true)) return;
        Context appContext = context.getApplicationContext();
        IO.execute(() -> {
            try {
                loadConfigSync(appContext);
            } finally {
                REFRESHING.set(false);
            }
        });
    }

    private static Map<String, Boolean> loadConfigSync(Context context) {
        try {
            String json = queryConfig(context);
            Map<String, Boolean> parsed = parseConfig(json);
            appSwitches = parsed;
            configLoadedAt = SystemClock.elapsedRealtime();
            return parsed;
        } catch (Throwable error) {
            Log.w(TAG, "[sync] config read failed: " + error);
            // Keep previous snapshot when possible; otherwise allow everything.
            Map<String, Boolean> previous = appSwitches;
            if (previous != null) {
                configLoadedAt = SystemClock.elapsedRealtime();
                return previous;
            }
            return Collections.emptyMap();
        }
    }

    private static String queryConfig(Context context) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(BridgeContract.URI_CONFIG, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(BridgeContract.COL_JSON);
                if (index >= 0) return cursor.getString(index);
            }
        }
        return null;
    }

    private static Map<String, Boolean> parseConfig(String json) {
        Map<String, Boolean> map = new HashMap<>();
        if (json == null || json.isEmpty()) return map;
        try {
            JSONObject root = new JSONObject(json);
            List<String> regions = IconStore.regionsFromConfig(root);
            appStoreRegions = regions;
            appStoreRegion = regions.isEmpty()
                    ? BridgeContract.DEFAULT_REGION
                    : regions.get(0);
            IconStore.setPreferredRegions(regions);
            dedupEnabled = root.optBoolean(BridgeContract.KEY_DEDUP, true);
            debugRepushEnabled = root.optBoolean(BridgeContract.KEY_DEBUG_REPUSH, false);
            autoIconEnabled = root.optBoolean(BridgeContract.KEY_AUTO_ICON, true);
            fromName = root.optString(BridgeContract.KEY_FROM_NAME, "").trim();
            flipAutoInnerEnabled = root.optBoolean(BridgeContract.KEY_FLIP_AUTO_INNER, false);
            tabletSpoofEnabled = root.optBoolean(BridgeContract.KEY_TABLET_SPOOF, false);
            smsSyncEnabled = root.optBoolean(BridgeContract.KEY_SMS_SYNC, true);
            dialerIphoneSelectorEnabled = root.optBoolean(BridgeContract.KEY_DIALER_IPHONE_SELECTOR, true);
            defaultDialRoute = root.optString(BridgeContract.KEY_DEFAULT_DIAL_ROUTE, "").trim();
            JSONObject apps = root.optJSONObject(BridgeContract.KEY_APPS);
            if (apps == null) return map;
            Iterator<String> keys = apps.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                map.put(key, apps.optBoolean(key, true));
            }
        } catch (Throwable error) {
            Log.w(TAG, "[sync] config parse failed: " + error);
        }
        return map;
    }
}
