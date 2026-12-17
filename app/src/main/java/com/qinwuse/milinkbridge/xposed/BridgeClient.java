package com.qinwuse.milinkbridge.xposed;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.os.SystemClock;
import android.util.Log;

import com.qinwuse.milinkbridge.data.BridgeContract;

import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
    private static volatile long configLoadedAt;
    private static final AtomicBoolean REFRESHING = new AtomicBoolean(false);

    private BridgeClient() {
    }

    /** App Store country code chosen in the companion app (defaults to cn). */
    static String getRegion() {
        String value = appStoreRegion;
        return value == null || value.isEmpty() ? BridgeContract.DEFAULT_REGION : value;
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
        return value == null || value;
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
            String region = root.optString(BridgeContract.KEY_REGION, BridgeContract.DEFAULT_REGION);
            appStoreRegion = com.qinwuse.milinkbridge.icon.IconStore.normalizeRegion(region);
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
