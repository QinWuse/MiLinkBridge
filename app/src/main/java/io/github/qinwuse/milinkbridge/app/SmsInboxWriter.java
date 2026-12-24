package io.github.qinwuse.milinkbridge.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import io.github.qinwuse.milinkbridge.data.BridgeContract;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Flushes pending iPhone SMS rows into the system SMS inbox through root.
 * Shell arguments are read from private temp files so message text is never
 * re-parsed by the shell.
 */
public final class SmsInboxWriter {
    private static final String TAG = "MiLinkBridgeSMS";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Object LOCK = new Object();

    private SmsInboxWriter() {
    }

    public static void flushAsync(Context context) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                flush(app);
            } catch (Throwable error) {
                Log.w(TAG, "flush failed", error);
            }
        });
    }

    private static void flush(Context context) {
        synchronized (LOCK) {
            ContentResolver resolver = context.getContentResolver();
            if (resolver == null) return;
            for (int i = 0; i < 20; i++) {
                Pending row = nextPending(resolver);
                if (row == null) return;
                InsertResult inserted = insertViaRoot(context, row);
                if (!inserted.ok) {
                    Log.w(TAG, "insert failed id=" + row.id);
                    return;
                }
                saveIphoneSms(resolver, row, inserted);
                try {
                    resolver.delete(Uri.withAppendedPath(BridgeContract.URI_SMS,
                            String.valueOf(row.id)), null, null);
                } catch (Throwable ignored) {
                }
                Log.i(TAG, "inserted id=" + row.id + " address=" + row.address
                        + " sms_id=" + inserted.systemId + " thread_id=" + inserted.threadId);
            }
        }
    }

    private static Pending nextPending(ContentResolver resolver) {
        Pending row = null;
        try (Cursor cursor = resolver.query(BridgeContract.URI_SMS, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                row = new Pending();
                row.id = cursor.getLong(cursor.getColumnIndexOrThrow(BridgeContract.COL_ID));
                row.time = cursor.getLong(cursor.getColumnIndexOrThrow(BridgeContract.COL_TIME));
                row.address = cursor.getString(cursor.getColumnIndexOrThrow(BridgeContract.COL_ADDRESS));
                row.body = cursor.getString(cursor.getColumnIndexOrThrow(BridgeContract.COL_BODY));
                row.date = cursor.getLong(cursor.getColumnIndexOrThrow(BridgeContract.COL_DATE));
            }
        } catch (Throwable error) {
            Log.w(TAG, "query pending failed", error);
        }
        return row;
    }

    private static void saveIphoneSms(ContentResolver resolver, Pending row, InsertResult inserted) {
        try {
            ContentValues values = new ContentValues();
            String sender = inserted.resolvedAddress;
            if (sender == null || sender.trim().isEmpty()) sender = row.address;
            values.put(BridgeContract.COL_ADDRESS, sender);
            if (row.address != null && !row.address.equals(sender)) {
                values.put(BridgeContract.COL_NAME, row.address);
            }
            values.put(BridgeContract.COL_BODY, row.body);
            values.put(BridgeContract.COL_DATE, inserted.date);
            values.put(BridgeContract.COL_TIME, row.time > 0 ? row.time : System.currentTimeMillis());
            values.put(BridgeContract.COL_SMS_ID, inserted.systemId);
            values.put(BridgeContract.COL_THREAD_ID, inserted.threadId);
            resolver.insert(BridgeContract.URI_IPHONE_SMS, values);
        } catch (Throwable error) {
            Log.w(TAG, "save iphone sms failed", error);
        }
    }

    private static InsertResult insertViaRoot(Context context, Pending row) {
        InsertResult result = new InsertResult();
        File dir = new File(context.getCacheDir(), "sms_inbox");
        if (!dir.isDirectory() && !dir.mkdirs()) return result;
        File addrFile = new File(dir, "addr.txt");
        File bodyFile = new File(dir, "body.txt");
        try {
            writeText(addrFile, row.address == null ? "" : row.address);
            writeText(bodyFile, row.body == null ? "" : row.body);
            long date = row.date > 1_500_000_000_000L ? row.date : System.currentTimeMillis();
            result.date = date;
            String sender = resolveAddress(addrFile, row.address);
            result.resolvedAddress = sender;
            String script = String.join("\n",
                    "A=$(cat " + shQuote(addrFile.getAbsolutePath()) + ")",
                    "B=$(cat " + shQuote(bodyFile.getAbsolutePath()) + ")",
                    "Q=$(printf '%s' \"$A\" | sed \"s/'/''/g\")",
                    "content insert --uri content://sms/inbox"
                            + " --bind address:s:\"$A\""
                            + " --bind body:s:\"$B\""
                            + " --bind date:l:" + date
                            + " --bind date_sent:l:" + date
                            + " --bind read:i:0 --bind seen:i:0 --bind type:i:1"
                            + " >/dev/null 2>&1",
                    "RC=$?",
                    "echo RC=$RC",
                    "if [ \"$RC\" = \"0\" ]; then"
                            + " L=$(content query --uri content://sms/inbox"
                            + " --projection _id:thread_id"
                            + " --where \"address='$Q' AND date=" + date + "\""
                            + " --sort \"date DESC\" 2>/dev/null | head -n 1);"
                            + " echo \"Q=$L\"; fi");
            if (sender != null && !sender.equals(row.address)) {
                writeText(addrFile, sender);
            }
            String out = LinkGuard.runSu(script);
            if (out == null || !out.contains("RC=0")) return result;
            result.ok = true;
            for (String line : out.split("\n")) {
                if (!line.startsWith("Q=")) continue;
                java.util.regex.Matcher idMatcher =
                        java.util.regex.Pattern.compile("_id=(\\d+)").matcher(line);
                if (idMatcher.find()) {
                    try {
                        result.systemId = Long.parseLong(idMatcher.group(1));
                    } catch (Throwable ignored) {
                    }
                }
                java.util.regex.Matcher threadMatcher =
                        java.util.regex.Pattern.compile("thread_id=(-?\\d+)").matcher(line);
                if (threadMatcher.find()) {
                    try {
                        result.threadId = Long.parseLong(threadMatcher.group(1));
                    } catch (Throwable ignored) {
                    }
                }
            }
            return result;
        } catch (Throwable error) {
            Log.w(TAG, "root insert error", error);
            return result;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            addrFile.delete();
            //noinspection ResultOfMethodCallIgnored
            bodyFile.delete();
        }
    }

    private static String resolveAddress(File addrFile, String sender) {
        if (sender == null) return "";
        String trimmed = sender.trim();
        if (trimmed.isEmpty()) return "";
        boolean numeric = true;
        int digits = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c >= '0' && c <= '9') digits++;
            else if (c != '+' && c != '-' && c != ' ' && c != '(' && c != ')') {
                numeric = false;
                break;
            }
        }
        if (numeric && digits >= 3) return stripNumber(trimmed);
        if (trimmed.contains("'") && trimmed.contains("\n")) return trimmed;
        try {
            String script = String.join("\n",
                    "NAME=$(cat " + shQuote(addrFile.getAbsolutePath()) + ")",
                    "Q=$(printf '%s' \"$NAME\" | sed \"s/'/''/g\")",
                    "content query --uri content://com.android.contacts/data/phones"
                            + " --projection data1"
                            + " --where \"display_name='$Q'\" 2>/dev/null | head -n 10");
            String out = LinkGuard.runSu(script);
            if (out == null) return trimmed;
            for (String line : out.split("\n")) {
                int at = line.indexOf("data1=");
                if (at < 0) continue;
                String value = line.substring(at + 6).trim();
                int comma = value.indexOf(", ");
                if (comma > 0) value = value.substring(0, comma).trim();
                value = stripNumber(value);
                if (hasDigit(value)) return value;
            }
        } catch (Throwable ignored) {
        }
        return trimmed;
    }

    private static boolean hasDigit(String value) {
        if (value == null) return false;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) >= '0' && value.charAt(i) <= '9') return true;
        }
        return false;
    }

    private static String stripNumber(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') out.append(c);
            else if (c == '+' && out.length() == 0) out.append(c);
        }
        return out.toString();
    }

    private static void writeText(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    private static String shQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static final class Pending {
        long id;
        long time;
        String address;
        String body;
        long date;
    }

    private static final class InsertResult {
        boolean ok;
        long systemId;
        long threadId;
        long date;
        String resolvedAddress;
    }
}