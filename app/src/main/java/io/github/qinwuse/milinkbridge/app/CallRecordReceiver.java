package io.github.qinwuse.milinkbridge.app;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Receives the finished WAV path from the root call-recording daemon, copies it
 * into the shared Music collection (no storage permission needed on Android 10+)
 * and removes the app-private temporary copy once publishing succeeds.
 */
public class CallRecordReceiver extends BroadcastReceiver {
    public static final String ACTION_CALL_RECORDED =
            "io.github.qinwuse.milinkbridge.action.CALL_RECORDED";
    public static final String EXTRA_PATH = "path";
    private static final String TAG = "MiLinkBridgeUI";
    private static final String ALBUM_FOLDER = "MiLinkBridge通话录音";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!ACTION_CALL_RECORDED.equals(intent.getAction())) return;
        String path = intent.getStringExtra(EXTRA_PATH);
        if (path == null || path.trim().isEmpty()) return;
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        Thread thread = new Thread(() -> {
            try {
                publish(app, new File(path));
            } catch (Throwable error) {
                Log.w(TAG, "[callrec] publish failed: " + error);
            } finally {
                try {
                    pending.finish();
                } catch (Throwable ignored) {
                }
            }
        }, "MB-CallRecordPublish");
        thread.setDaemon(true);
        thread.start();
    }

    private static void publish(Context app, File source) {
        if (source == null || !source.isFile() || source.length() <= 44L) {
            if (source != null) {
                // Keep an empty/aborted recording out of the Music library.
                //noinspection ResultOfMethodCallIgnored
                source.delete();
            }
            return;
        }
        String fileName = source.getName();
        String baseName = fileName.endsWith(".wav")
                ? fileName.substring(0, fileName.length() - 4) : fileName;
        String displayTitle = readableTitle(baseName);
        ContentResolver resolver = app.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Audio.Media.DISPLAY_NAME, baseName + ".wav");
        values.put(MediaStore.Audio.Media.TITLE, displayTitle);
        values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav");
        values.put(MediaStore.Audio.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MUSIC + "/" + ALBUM_FOLDER);
        values.put(MediaStore.Audio.Media.IS_PENDING, 1);
        Uri uri = null;
        try {
            uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("MediaStore insert returned null");
            try (FileInputStream in = new FileInputStream(source);
                 OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("MediaStore output is null");
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Audio.Media.IS_PENDING, 0);
            resolver.update(uri, done, null, null);
            //noinspection ResultOfMethodCallIgnored
            source.delete();
            GuardNotifyReceiver.post(app,
                    "iPhone通话录音已保存到「音乐/" + ALBUM_FOLDER + "」");
            Log.i(TAG, "[callrec] published " + displayTitle + " bytes=" + source.length());
        } catch (Throwable error) {
            Log.w(TAG, "[callrec] publish failed: " + error);
            if (uri != null) {
                try {
                    resolver.delete(uri, null, null);
                } catch (Throwable ignored) {
                }
            }
            // Leave the private WAV in place so the user does not lose the call.
            GuardNotifyReceiver.post(app, "iPhone通话录音保存失败，文件保留在应用目录");
        }
    }

    private static String readableTitle(String baseName) {
        // Filename format: iPhoneCall_yyyyMMdd_HHmmss
        try {
            if (baseName.startsWith("iPhoneCall_") && baseName.length() >= 25) {
                String stamp = baseName.substring("iPhoneCall_".length());
                java.text.ParsePosition pos = new java.text.ParsePosition(0);
                SimpleDateFormat parser = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT);
                Date date = parser.parse(stamp, pos);
                if (date != null) {
                    return "iPhone通话 " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                            .format(date);
                }
            }
        } catch (Throwable ignored) {
        }
        return "iPhone通话 " + baseName;
    }
}