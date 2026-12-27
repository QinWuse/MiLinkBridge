package io.github.qinwuse.milinkbridge.data;

import android.net.Uri;

/** Shared contract between the MiLink hook process and the MiLink Bridge app UI. */
public final class BridgeContract {
    private BridgeContract() {
    }

    public static final String AUTHORITY = "io.github.qinwuse.milinkbridge.bridge";
    public static final Uri URI_CONFIG = Uri.parse("content://" + AUTHORITY + "/config");
    public static final Uri URI_HISTORY = Uri.parse("content://" + AUTHORITY + "/history");
    public static final Uri URI_STATUS = Uri.parse("content://" + AUTHORITY + "/status");
    /** Recent notifications posted natively on the Xiaomi phone, used for duplicate detection. */
    public static final Uri URI_LOCAL = Uri.parse("content://" + AUTHORITY + "/local");

    /** Pending iPhone SMS rows waiting to be inserted into the system inbox via root. */
    public static final Uri URI_SMS = Uri.parse("content://" + AUTHORITY + "/sms_pending");

    /** iPhone SMS rows that were written into the system inbox, used by "来自iPhone的消息". */
    public static final Uri URI_IPHONE_SMS = Uri.parse("content://" + AUTHORITY + "/iphone_sms");

    // Pending SMS columns
    public static final String COL_ADDRESS = "address";
    public static final String COL_BODY = "body";
    public static final String COL_DATE = "date";
    public static final String COL_NAME = "name";
    public static final String COL_SMS_ID = "sms_id";
    public static final String COL_THREAD_ID = "thread_id";

    /** Status flag published by the Bluetooth HFP hook: "1" while iPhone HFP client is connected. */
    public static final String STATUS_HFP_CONNECTED = "hfp_connected";

    /**
     * Per-process GATT connection state reported by the MiLink hook:
     * "1" connected / "0" disconnected. Keyed by process name so multiple
     * MiLink processes never overwrite each other's state.
     */
    public static final String STATUS_GATT_STATE_PREFIX = "gatt_state:";
    /** Heartbeat timestamp (epoch ms) for a process's GATT state. */
    public static final String STATUS_GATT_UPDATED_PREFIX = "gatt_updated:";
    /** Last time (epoch ms) the process's GATT state actually changed. */
    public static final String STATUS_GATT_CHANGED_PREFIX = "gatt_changed:";
    /** A process's GATT state stays authoritative for this long without a refresh. */
    public static final long GATT_HOOK_FRESH_MS = 90_000L;

    public static String gattStateKey(String processName) {
        return STATUS_GATT_STATE_PREFIX + (processName == null ? "" : processName);
    }

    public static String gattUpdatedKey(String processName) {
        return STATUS_GATT_UPDATED_PREFIX + (processName == null ? "" : processName);
    }

    public static String gattChangedKey(String processName) {
        return STATUS_GATT_CHANGED_PREFIX + (processName == null ? "" : processName);
    }

    /** Base URI for user-imported custom icon pack entries. */
    public static final String URI_CUSTOM_BASE = "content://" + AUTHORITY + "/custom_icon/";

    /** Returns the provider URI that serves a custom PNG for an iOS bundle id. */
    public static Uri customIconUri(String appId) {
        return Uri.parse(URI_CUSTOM_BASE + Uri.encode(appId == null ? "" : appId));
    }

    /** Provider URI returning the current custom icon pack version token. */
    public static final Uri URI_ICON_PACK_VERSION =
            Uri.parse("content://" + AUTHORITY + "/icon_pack_version");

    /** Column holding the icon pack version token. */
    public static final String COL_VERSION = "version";

    /** Column holding PNG bytes for custom icon queries. */
    public static final String COL_PNG = "png";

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

    /** JSON key holding the ordered App Store region priority list for icon lookup. */
    public static final String KEY_REGIONS = "regions";

    /** JSON key holding whether notification deduplication is enabled (default true). */
    public static final String KEY_DEDUP = "dedup";

    /** JSON key holding debug re-push mode: show every MiLink notification after restart (default false). */
    public static final String KEY_DEBUG_REPUSH = "debugRepush";

    /** JSON key holding whether missing app icons are fetched automatically (default true). */
    public static final String KEY_AUTO_ICON = "autoIcon";

    /** JSON key holding the custom "from <name>" label shown on mirrored iPhone notifications (empty = real device name). */
    public static final String KEY_FROM_NAME = "fromName";

    /** JSON key holding the experimental flip-phone auto inner-screen mirroring switch (default false). */
    public static final String KEY_FLIP_AUTO_INNER = "flipAutoInner";

    /** JSON key holding whether incoming iPhone SMS are written to the system Messages inbox (default true). */
    public static final String KEY_SMS_SYNC = "smsSync";

    /** JSON key holding whether a Xiaomi tablet is advertised as a phone for iPhone notification sync (default false). */
    public static final String KEY_TABLET_SPOOF = "tabletSpoof";

    /** JSON key holding whether the Phone app shows the top-left iPhone route selector (default true). */
    public static final String KEY_DIALER_IPHONE_SELECTOR = "dialerIphoneSelector";

    /** JSON key holding the default outgoing dial route: auto / iphone / sim:auto / sim:0 / sim:1. */
    public static final String KEY_DEFAULT_DIAL_ROUTE = "defaultDialRoute";

    public static final String DIAL_ROUTE_AUTO = "auto";
    public static final String DIAL_ROUTE_IPHONE = "iphone";
    public static final String DIAL_ROUTE_SIM_PREFIX = "sim:";
    public static final String DIAL_ROUTE_SIM_AUTO = "sim:auto";

    public static final String DEFAULT_REGION = "cn";

    public static final int MAX_HISTORY = 300;

    /** Shared preferences used by the UI process for local-only settings. */
    public static final String PREFS_NAME = "milinkbridge_ui";
    public static final String PREF_HISTORY_RETENTION_DAYS = "history_retention_days";
    public static final String PREF_HISTORY_RETENTION_FOREVER = "history_retention_forever";
    public static final int DEFAULT_HISTORY_RETENTION_DAYS = 30;
}
