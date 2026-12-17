package com.qinwuse.milinkbridge.data;

import android.net.Uri;

/** Shared contract between the MiLink hook process and the MiLink Bridge app UI. */
public final class BridgeContract {
    private BridgeContract() {
    }

    public static final String AUTHORITY = "com.qinwuse.milinkbridge.bridge";
    public static final Uri URI_CONFIG = Uri.parse("content://" + AUTHORITY + "/config");
    public static final Uri URI_HISTORY = Uri.parse("content://" + AUTHORITY + "/history");

    /** Config query column: JSON payload {"apps":{"<ios bundle id>":false}}. */
    public static final String COL_JSON = "json";

    // History columns
    public static final String COL_ID = "_id";
    public static final String COL_TIME = "time";
    public static final String COL_APP_ID = "app_id";
    public static final String COL_TITLE = "title";
    public static final String COL_MESSAGE = "message";
    public static final String COL_DEVICE = "device";
    public static final String COL_UID = "uid";
    public static final String COL_STATUS = "status";

    public static final int STATUS_BLOCKED = 0;
    public static final int STATUS_SYNCED = 1;

    /** JSON key holding per-app switches. */
    public static final String KEY_APPS = "apps";

    /** JSON key holding the preferred App Store country code (e.g. "cn", "us"). */
    public static final String KEY_REGION = "region";

    public static final String DEFAULT_REGION = "cn";

    public static final int MAX_HISTORY = 300;
}
