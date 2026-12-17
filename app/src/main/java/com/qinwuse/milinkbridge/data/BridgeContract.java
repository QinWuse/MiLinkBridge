package com.qinwuse.milinkbridge.data;

import android.net.Uri;

/** Shared contract between the MiLink hook process and the MiLink Bridge app UI. */
public final class BridgeContract {
    private BridgeContract() {
    }

    public static final String AUTHORITY = "com.qinwuse.milinkbridge.bridge";
    public static final Uri URI_CONFIG = Uri.parse("content://" + AUTHORITY + "/config");
    public static final Uri URI_HISTORY = Uri.parse("content://" + AUTHORITY + "/history");
    public static final Uri URI_STATUS = Uri.parse("content://" + AUTHORITY + "/status");
    /** Recent notifications posted natively on the Xiaomi phone, used for duplicate detection. */
    public static final Uri URI_LOCAL = Uri.parse("content://" + AUTHORITY + "/local");

    /** Config query column: JSON payload {"apps":{"<ios bundle id>":false}}. */
    public static final String COL_JSON = "json";

    // Status key/value columns (backed by the settings table)
    public static final String COL_KEY = "key";
    public static final String COL_VALUE = "value";

    /** Last time (epoch ms) the hook process reported a heartbeat. */
    public static final String STATUS_HEARTBEAT = "heartbeat";
    /** Hook install summary, e.g. "persistent=6/6;out=3/3". */
    public static final String STATUS_HOOKS = "hooks";
    /** Last time (epoch ms) an iPhone notification was observed. */
    public static final String STATUS_LAST_NOTIFICATION = "last_notification";
    /** Device name of the last paired iPhone that sent a notification. */
    public static final String STATUS_LAST_DEVICE = "last_device";
    /** Version of the MiLink service the hook attached to. */
    public static final String STATUS_MILINK_VERSION = "milink_version";
    /** How long a heartbeat stays fresh (ms). */
    public static final long HEARTBEAT_FRESH_MS = 120_000L;
    /** How recently a notification must be to consider the iPhone "connected". */
    public static final long DEVICE_CONNECTED_MS = 600_000L;

    // History columns
    public static final String COL_ID = "_id";
    public static final String COL_TIME = "time";
    public static final String COL_APP_ID = "app_id";
    public static final String COL_TITLE = "title";
    public static final String COL_MESSAGE = "message";
    public static final String COL_DEVICE = "device";
    public static final String COL_UID = "uid";
    public static final String COL_STATUS = "status";

    // Local notification columns (reuse COL_TIME / COL_TITLE)
    public static final String COL_PKG = "pkg";
    public static final String COL_TEXT = "text";
    /** How long a native Xiaomi notification stays eligible for duplicate matching. */
    public static final long LOCAL_NOTE_TTL_MS = 30 * 60 * 1000L;
    /** Maximum number of recent native notifications kept for matching. */
    public static final int MAX_LOCAL_NOTES = 80;

    public static final int STATUS_BLOCKED = 0;
    public static final int STATUS_SYNCED = 1;

    /** JSON key holding per-app switches. */
    public static final String KEY_APPS = "apps";

    /** JSON key holding the preferred App Store country code (e.g. "cn", "us"). */
    public static final String KEY_REGION = "region";

    /** JSON key holding whether notification deduplication is enabled (default true). */
    public static final String KEY_DEDUP = "dedup";

    public static final String DEFAULT_REGION = "cn";

    public static final int MAX_HISTORY = 300;
}
