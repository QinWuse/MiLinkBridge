package io.github.qinwuse.milinkbridge.data;

import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;

import io.github.qinwuse.milinkbridge.app.SmsInboxWriter;
import io.github.qinwuse.milinkbridge.icon.IconPackImporter;
import io.github.qinwuse.milinkbridge.icon.IconStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * Exported provider that lets the MiLink hook process read per-app switches
 * and append notification history. All data stays in this app's private
 * database and is only shared over this local provider.
 */
public class BridgeProvider extends ContentProvider {
    private static final String DB_NAME = "bridge.db";
    private static final int DB_VERSION = 4;
    private static final int MATCH_CONFIG = 1;
    private static final int MATCH_HISTORY = 2;
    private static final int MATCH_STATUS = 3;
    private static final int MATCH_LOCAL = 4;
    private static final int MATCH_CUSTOM = 5;
    private static final int MATCH_PACK_VERSION = 6;
    private static final int MATCH_SMS = 7;
    private static final int MATCH_IPHONE_SMS = 8;

    private static final String DEFAULT_CONFIG = "{\"apps\":{},\"region\":\"cn\"}";

    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(BridgeContract.AUTHORITY, "config", MATCH_CONFIG);
        MATCHER.addURI(BridgeContract.AUTHORITY, "history", MATCH_HISTORY);
        MATCHER.addURI(BridgeContract.AUTHORITY, "history/#", MATCH_HISTORY);
        MATCHER.addURI(BridgeContract.AUTHORITY, "status", MATCH_STATUS);
        MATCHER.addURI(BridgeContract.AUTHORITY, "local", MATCH_LOCAL);
        MATCHER.addURI(BridgeContract.AUTHORITY, "custom_icon/*", MATCH_CUSTOM);
        MATCHER.addURI(BridgeContract.AUTHORITY, "icon_pack_version", MATCH_PACK_VERSION);
        MATCHER.addURI(BridgeContract.AUTHORITY, "sms_pending", MATCH_SMS);
        MATCHER.addURI(BridgeContract.AUTHORITY, "sms_pending/#", MATCH_SMS);
        MATCHER.addURI(BridgeContract.AUTHORITY, "iphone_sms", MATCH_IPHONE_SMS);
        MATCHER.addURI(BridgeContract.AUTHORITY, "iphone_sms/#", MATCH_IPHONE_SMS);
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
                return "vnd.android.cursor.item/vnd.io.github.qinwuse.milinkbridge.config";
            case MATCH_HISTORY:
                return "vnd.android.cursor.dir/vnd.io.github.qinwuse.milinkbridge.history";
            case MATCH_STATUS:
                return "vnd.android.cursor.dir/vnd.io.github.qinwuse.milinkbridge.status";
            case MATCH_LOCAL:
                return "vnd.android.cursor.dir/vnd.io.github.qinwuse.milinkbridge.local";
            case MATCH_CUSTOM:
                return "vnd.android.cursor.item/vnd.io.github.qinwuse.milinkbridge.custom_icon";
            case MATCH_PACK_VERSION:
                return "vnd.android.cursor.item/vnd.io.github.qinwuse.milinkbridge.icon_pack_version";
            case MATCH_SMS:
                return "vnd.android.cursor.dir/vnd.io.github.qinwuse.milinkbridge.sms_pending";
            case MATCH_IPHONE_SMS:
                return "vnd.android.cursor.dir/vnd.io.github.qinwuse.milinkbridge.iphone_sms";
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
                    "time DESC, _id DESC", historyQueryLimit());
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
        if (match == MATCH_LOCAL) {
            SQLiteDatabase db = helper.getReadableDatabase();
            String[] columns = new String[]{
                    BridgeContract.COL_ID, BridgeContract.COL_TIME, BridgeContract.COL_PKG,
                    BridgeContract.COL_TITLE, BridgeContract.COL_TEXT
            };
            long cutoff = System.currentTimeMillis() - BridgeContract.LOCAL_NOTE_TTL_MS;
            Cursor raw = db.query("local_notes", columns, "time>=?",
                    new String[]{String.valueOf(cutoff)}, null, null,
                    "time DESC, _id DESC", String.valueOf(BridgeContract.MAX_LOCAL_NOTES));
            MatrixCursor out = new MatrixCursor(columns);
            try {
                while (raw.moveToNext()) {
                    out.addRow(new Object[]{
                            raw.getLong(0), raw.getLong(1), raw.getString(2),
                            raw.getString(3), raw.getString(4)
                    });
                }
            } finally {
                raw.close();
            }
            return out;
        }
        if (match == MATCH_CUSTOM) {
            MatrixCursor out = new MatrixCursor(new String[]{BridgeContract.COL_PNG});
            byte[] png = readCustomIcon(uri.getLastPathSegment());
            if (png != null && png.length > 0) {
                out.addRow(new Object[]{png});
            }
            return out;
        }
        if (match == MATCH_PACK_VERSION) {
            MatrixCursor out = new MatrixCursor(new String[]{BridgeContract.COL_VERSION});
            Context context = getContext();
            String version = context == null
                    ? "0:0" : IconPackImporter.readVersionToken(context);
            out.addRow(new Object[]{version});
            return out;
        }
        if (match == MATCH_SMS) {
            SQLiteDatabase db = helper.getReadableDatabase();
            String[] columns = new String[]{BridgeContract.COL_ID, BridgeContract.COL_TIME,
                    BridgeContract.COL_ADDRESS, BridgeContract.COL_BODY, BridgeContract.COL_DATE};
            Cursor raw = db.query("pending_sms", columns, null, null, null, null,
                    "_id ASC", "20");
            MatrixCursor out = new MatrixCursor(columns);
            try {
                while (raw.moveToNext()) {
                    out.addRow(new Object[]{
                            raw.getLong(0), raw.getLong(1), raw.getString(2),
                            raw.getString(3), raw.getLong(4)
                    });
                }
            } finally {
                raw.close();
            }
            return out;
        }
        if (match == MATCH_IPHONE_SMS) {
            SQLiteDatabase db = helper.getReadableDatabase();
            String[] columns = new String[]{
                    BridgeContract.COL_ID, BridgeContract.COL_TIME, BridgeContract.COL_ADDRESS,
                    BridgeContract.COL_NAME, BridgeContract.COL_BODY, BridgeContract.COL_DATE,
                    BridgeContract.COL_SMS_ID, BridgeContract.COL_THREAD_ID
            };
            Cursor raw = db.query("iphone_sms", columns, null, null, null, null,
                    "date DESC, _id DESC", "500");
            MatrixCursor out = new MatrixCursor(columns);
            try {
                while (raw.moveToNext()) {
                    out.addRow(new Object[]{
                            raw.getLong(0), raw.getLong(1), raw.getString(2),
                            raw.getString(3), raw.getString(4), raw.getLong(5),
                            raw.getLong(6), raw.getLong(7)
                    });
                }
            } finally {
                raw.close();
            }
            return out;
        }
        return null;
    }

    /** Reads the PNG bytes for a user-imported custom icon. */
    private byte[] readCustomIcon(String appId) {
        if (appId == null || appId.isEmpty()) return null;
        Context context = getContext();
        if (context == null) return null;
        String safe = IconStore.safeName(appId);
        File custom = new File(new File(context.getFilesDir(), IconPackImporter.DIR_NAME),
                safe + ".png");
        if (custom.isFile() && custom.length() > 0) {
            try (InputStream in = new FileInputStream(custom)) {
                return readStream(in);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static byte[] readStream(InputStream in) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > 4 * 1024 * 1024) return null;
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        if (values == null) return null;
        int match = MATCHER.match(uri);
        if (match == MATCH_HISTORY) {
            String appId = values.getAsString(BridgeContract.COL_APP_ID);
            if (appId == null || appId.isEmpty()) return null;
            SQLiteDatabase db = helper.getWritableDatabase();
            long id = db.insert("history", null, values);
            if (id < 0) return null;
            trimHistory(db);
            notifyChanged(BridgeContract.URI_HISTORY);
            return ContentUris.withAppendedId(BridgeContract.URI_HISTORY, id);
        }
        if (match == MATCH_LOCAL) {
            String pkg = values.getAsString(BridgeContract.COL_PKG);
            if (pkg == null || pkg.isEmpty()) return null;
            if (!values.containsKey(BridgeContract.COL_TIME)) {
                values.put(BridgeContract.COL_TIME, System.currentTimeMillis());
            }
            SQLiteDatabase db = helper.getWritableDatabase();
            long id = db.insert("local_notes", null, values);
            if (id < 0) return null;
            trimLocalNotes(db);
            notifyChanged(BridgeContract.URI_LOCAL);
            return ContentUris.withAppendedId(BridgeContract.URI_LOCAL, id);
        }
        if (match == MATCH_SMS) {
            String body = values.getAsString(BridgeContract.COL_BODY);
            String address = values.getAsString(BridgeContract.COL_ADDRESS);
            if (body == null || body.isEmpty() || address == null || address.trim().isEmpty()) {
                return null;
            }
            long now = System.currentTimeMillis();
            if (!values.containsKey(BridgeContract.COL_TIME)) {
                values.put(BridgeContract.COL_TIME, now);
            }
            if (!values.containsKey(BridgeContract.COL_DATE)) {
                values.put(BridgeContract.COL_DATE, now);
            }
            SQLiteDatabase db = helper.getWritableDatabase();
            long id = db.insert("pending_sms", null, values);
            if (id < 0) return null;
            Context context = getContext();
            if (context != null) {
                SmsInboxWriter.flushAsync(context);
            }
            return ContentUris.withAppendedId(BridgeContract.URI_SMS, id);
        }
        if (match == MATCH_IPHONE_SMS) {
            String body = values.getAsString(BridgeContract.COL_BODY);
            String address = values.getAsString(BridgeContract.COL_ADDRESS);
            if (body == null || body.isEmpty() || address == null || address.trim().isEmpty()) {
                return null;
            }
            long now = System.currentTimeMillis();
            if (!values.containsKey(BridgeContract.COL_TIME)) {
                values.put(BridgeContract.COL_TIME, now);
            }
            if (!values.containsKey(BridgeContract.COL_DATE)) {
                values.put(BridgeContract.COL_DATE, now);
            }
            SQLiteDatabase db = helper.getWritableDatabase();
            long id = db.insert("iphone_sms", null, values);
            if (id < 0) return null;
            trimSmsHistory(db);
            notifyChanged(BridgeContract.URI_IPHONE_SMS);
            return ContentUris.withAppendedId(BridgeContract.URI_IPHONE_SMS, id);
        }
        return null;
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
            int count;
            if (selection != null && !selection.trim().isEmpty()) {
                count = db.delete("history", selection, selectionArgs);
            } else {
                count = db.delete("history", null, null);
            }
            notifyChanged(BridgeContract.URI_HISTORY);
            return count;
        }
        if (MATCHER.match(uri) == MATCH_CONFIG) {
            SQLiteDatabase db = helper.getWritableDatabase();
            db.delete("settings", "key=?", new String[]{"config"});
            notifyChanged(BridgeContract.URI_CONFIG);
            return 1;
        }
        if (MATCHER.match(uri) == MATCH_SMS) {
            String id = uri.getLastPathSegment();
            if (id == null || !id.matches("\\d+")) return 0;
            SQLiteDatabase db = helper.getWritableDatabase();
            return db.delete("pending_sms", "_id=?", new String[]{id});
        }
        if (MATCHER.match(uri) == MATCH_IPHONE_SMS) {
            SQLiteDatabase db = helper.getWritableDatabase();
            int count;
            if (selection != null && !selection.trim().isEmpty()) {
                count = db.delete("iphone_sms", selection, selectionArgs);
            } else {
                String id = uri.getLastPathSegment();
                if (id != null && id.matches("\\d+")) {
                    count = db.delete("iphone_sms", "_id=?", new String[]{id});
                } else {
                    count = db.delete("iphone_sms", null, null);
                }
            }
            notifyChanged(BridgeContract.URI_IPHONE_SMS);
            return count;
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

    /** 永久保存时不限制条数；否则只返回最近 MAX_HISTORY 条。 */
    private String historyQueryLimit() {
        return retentionForever() ? null : String.valueOf(BridgeContract.MAX_HISTORY);
    }

    private boolean retentionForever() {
        try {
            Context context = getContext();
            if (context == null) return false;
            SharedPreferences prefs = context.getSharedPreferences(
                    BridgeContract.PREFS_NAME, Context.MODE_PRIVATE);
            return prefs.getBoolean(BridgeContract.PREF_HISTORY_RETENTION_FOREVER, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void trimHistory(SQLiteDatabase db) {
        try {
            Context context = getContext();
            boolean forever = false;
            int days = BridgeContract.DEFAULT_HISTORY_RETENTION_DAYS;
            if (context != null) {
                SharedPreferences prefs = context.getSharedPreferences(
                        BridgeContract.PREFS_NAME, Context.MODE_PRIVATE);
                forever = prefs.getBoolean(BridgeContract.PREF_HISTORY_RETENTION_FOREVER, false);
                days = prefs.getInt(BridgeContract.PREF_HISTORY_RETENTION_DAYS, days);
            }
            if (days < 1) days = 1;
            if (days > 30) days = 30;
            if (forever) {
                // 永久保存：既不按天数清理，也不限制条数
                return;
            }
            long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
            db.delete("history", "time<?", new String[]{String.valueOf(cutoff)});
            db.execSQL("DELETE FROM history WHERE _id NOT IN "
                    + "(SELECT _id FROM history ORDER BY time DESC, _id DESC LIMIT "
                    + BridgeContract.MAX_HISTORY + ")");
        } catch (Throwable ignored) {
        }
    }

    private void trimLocalNotes(SQLiteDatabase db) {
        try {
            long cutoff = System.currentTimeMillis() - BridgeContract.LOCAL_NOTE_TTL_MS;
            db.delete("local_notes", "time<?", new String[]{String.valueOf(cutoff)});
            db.execSQL("DELETE FROM local_notes WHERE _id NOT IN "
                    + "(SELECT _id FROM local_notes ORDER BY time DESC, _id DESC LIMIT "
                    + BridgeContract.MAX_LOCAL_NOTES + ")");
        } catch (Throwable ignored) {
        }
    }

    private void trimSmsHistory(SQLiteDatabase db) {
        try {
            db.delete("iphone_sms", "date<?", new String[]{
                    String.valueOf(System.currentTimeMillis() - 90L * 24L * 60L * 60L * 1000L)});
            db.execSQL("DELETE FROM iphone_sms WHERE _id NOT IN "
                    + "(SELECT _id FROM iphone_sms ORDER BY date DESC, _id DESC LIMIT 500)");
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
            createLocalNotes(db);
            createPendingSms(db);
            createIphoneSms(db);
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 2) {
                createLocalNotes(db);
            }
            if (oldVersion < 3) {
                createPendingSms(db);
            }
            if (oldVersion < 4) {
                createIphoneSms(db);
            }
        }

        private static void createIphoneSms(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS iphone_sms ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "time INTEGER NOT NULL, "
                    + "address TEXT NOT NULL, "
                    + "name TEXT, "
                    + "body TEXT NOT NULL, "
                    + "date INTEGER NOT NULL, "
                    + "sms_id INTEGER NOT NULL DEFAULT 0, "
                    + "thread_id INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_iphone_sms_date ON iphone_sms(date DESC)");
        }

        private static void createPendingSms(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS pending_sms ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "time INTEGER NOT NULL, "
                    + "address TEXT NOT NULL, "
                    + "body TEXT NOT NULL, "
                    + "date INTEGER NOT NULL)");
        }

        private static void createLocalNotes(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS local_notes ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "time INTEGER NOT NULL, "
                    + "pkg TEXT NOT NULL, "
                    + "title TEXT, "
                    + "text TEXT)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_local_notes_time ON local_notes(time DESC)");
        }
    }
}
