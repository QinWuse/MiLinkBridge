package com.qinwuse.milinkbridge.data;

import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;

/**
 * Exported provider that lets the MiLink hook process read per-app switches
 * and append notification history. All data stays in this app's private
 * database and is only shared over this local provider.
 */
public class BridgeProvider extends ContentProvider {
    private static final String DB_NAME = "bridge.db";
    private static final int DB_VERSION = 1;
    private static final int MATCH_CONFIG = 1;
    private static final int MATCH_HISTORY = 2;
    private static final int MATCH_STATUS = 3;

    private static final String DEFAULT_CONFIG = "{\"apps\":{},\"region\":\"cn\"}";

    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(BridgeContract.AUTHORITY, "config", MATCH_CONFIG);
        MATCHER.addURI(BridgeContract.AUTHORITY, "history", MATCH_HISTORY);
        MATCHER.addURI(BridgeContract.AUTHORITY, "history/#", MATCH_HISTORY);
        MATCHER.addURI(BridgeContract.AUTHORITY, "status", MATCH_STATUS);
    }

    private DbHelper helper;

    @Override
    public boolean onCreate() {
        Context context = getContext();
        if (context == null) return false;
        helper = new DbHelper(context.getApplicationContext());
        return true;
    }

    @Override
    public String getType(Uri uri) {
        switch (MATCHER.match(uri)) {
            case MATCH_CONFIG:
                return "vnd.android.cursor.item/vnd.qinwuse.milinkbridge.config";
            case MATCH_HISTORY:
                return "vnd.android.cursor.dir/vnd.qinwuse.milinkbridge.history";
            case MATCH_STATUS:
                return "vnd.android.cursor.dir/vnd.qinwuse.milinkbridge.status";
            default:
                return null;
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        int match = MATCHER.match(uri);
        if (match == MATCH_CONFIG) {
            MatrixCursor cursor = new MatrixCursor(new String[]{BridgeContract.COL_JSON});
            cursor.addRow(new Object[]{readConfig()});
            return cursor;
        }
        if (match == MATCH_HISTORY) {
            SQLiteDatabase db = helper.getReadableDatabase();
            String[] columns = new String[]{
                    BridgeContract.COL_ID, BridgeContract.COL_TIME, BridgeContract.COL_APP_ID,
                    BridgeContract.COL_TITLE, BridgeContract.COL_MESSAGE,
                    BridgeContract.COL_DEVICE, BridgeContract.COL_UID, BridgeContract.COL_STATUS
            };
            Cursor raw = db.query("history", columns, null, null, null, null,
                    "time DESC, _id DESC", String.valueOf(BridgeContract.MAX_HISTORY));
            MatrixCursor out = new MatrixCursor(columns);
            try {
                while (raw.moveToNext()) {
                    out.addRow(new Object[]{
                            raw.getLong(0), raw.getLong(1), raw.getString(2),
                            raw.getString(3), raw.getString(4),
                            raw.getString(5), raw.getInt(6), raw.getInt(7)
                    });
                }
            } finally {
                raw.close();
            }
            return out;
        }
        if (match == MATCH_STATUS) {
            SQLiteDatabase db = helper.getReadableDatabase();
            String[] columns = new String[]{BridgeContract.COL_KEY, BridgeContract.COL_VALUE};
            Cursor raw = db.query("settings", columns, null, null, null, null, null);
            MatrixCursor out = new MatrixCursor(columns);
            try {
                while (raw.moveToNext()) {
                    out.addRow(new Object[]{raw.getString(0), raw.getString(1)});
                }
            } finally {
                raw.close();
            }
            return out;
        }
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        if (MATCHER.match(uri) != MATCH_HISTORY || values == null) return null;
        String appId = values.getAsString(BridgeContract.COL_APP_ID);
        if (appId == null || appId.isEmpty()) return null;
        SQLiteDatabase db = helper.getWritableDatabase();
        long id = db.insert("history", null, values);
        if (id < 0) return null;
        trimHistory(db);
        notifyChanged(BridgeContract.URI_HISTORY);
        return ContentUris.withAppendedId(BridgeContract.URI_HISTORY, id);
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        if (values == null) return 0;
        int match = MATCHER.match(uri);
        if (match == MATCH_CONFIG) {
            String json = values.getAsString(BridgeContract.COL_JSON);
            if (json == null) return 0;
            SQLiteDatabase db = helper.getWritableDatabase();
            ContentValues row = new ContentValues();
            row.put("key", "config");
            row.put("value", json);
            long result = db.replace("settings", null, row);
            if (result < 0) return 0;
            notifyChanged(BridgeContract.URI_CONFIG);
            return 1;
        }
        if (match == MATCH_STATUS) {
            SQLiteDatabase db = helper.getWritableDatabase();
            int count = 0;
            for (String key : values.keySet()) {
                String value = values.getAsString(key);
                if (key == null || value == null) continue;
                ContentValues row = new ContentValues();
                row.put("key", key);
                row.put("value", value);
                if (db.replace("settings", null, row) >= 0) count++;
            }
            if (count > 0) notifyChanged(BridgeContract.URI_STATUS);
            return count;
        }
        return 0;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        if (MATCHER.match(uri) == MATCH_HISTORY) {
            SQLiteDatabase db = helper.getWritableDatabase();
            int count = db.delete("history", null, null);
            notifyChanged(BridgeContract.URI_HISTORY);
            return count;
        }
        if (MATCHER.match(uri) == MATCH_CONFIG) {
            SQLiteDatabase db = helper.getWritableDatabase();
            db.delete("settings", "key=?", new String[]{"config"});
            notifyChanged(BridgeContract.URI_CONFIG);
            return 1;
        }
        return 0;
    }

    private String readConfig() {
        try {
            SQLiteDatabase db = helper.getReadableDatabase();
            try (Cursor c = db.query("settings", new String[]{"value"},
                    "key=?", new String[]{"config"}, null, null, null)) {
                if (c.moveToFirst()) {
                    String value = c.getString(0);
                    if (value != null && !value.isEmpty()) return value;
                }
            }
        } catch (Throwable ignored) {
            // fall through to default config
        }
        return DEFAULT_CONFIG;
    }

    private void trimHistory(SQLiteDatabase db) {
        try {
            db.execSQL("DELETE FROM history WHERE _id NOT IN "
                    + "(SELECT _id FROM history ORDER BY time DESC, _id DESC LIMIT "
                    + BridgeContract.MAX_HISTORY + ")");
        } catch (Throwable ignored) {
        }
    }

    private void notifyChanged(Uri uri) {
        Context context = getContext();
        if (context != null && context.getContentResolver() != null) {
            try {
                context.getContentResolver().notifyChange(uri, null);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class DbHelper extends SQLiteOpenHelper {
        DbHelper(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE history ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "time INTEGER NOT NULL, "
                    + "app_id TEXT NOT NULL, "
                    + "title TEXT, "
                    + "message TEXT, "
                    + "device TEXT, "
                    + "uid INTEGER, "
                    + "status INTEGER NOT NULL DEFAULT 1)");
            db.execSQL("CREATE INDEX idx_history_time ON history(time DESC)");
            db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            // v1: initial schema
        }
    }
}
