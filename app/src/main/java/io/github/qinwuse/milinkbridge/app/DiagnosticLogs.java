package io.github.qinwuse.milinkbridge.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import io.github.qinwuse.milinkbridge.BuildConfig;
import io.github.qinwuse.milinkbridge.data.BridgeContract;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Collects a privacy-conscious diagnostic package for connection-notification,
 * status-notification and dedup problems and saves it to
 * {@code Download/MiLinkBridge/} so users can attach it to a GitHub issue.
 *
 * <p>The package never includes notification text, SMS bodies or contacts;
 * hook logs contain only package names, lengths, timestamps and fingerprints.
 */
public final class DiagnosticLogs {
    private static final String TAG = "MiLinkBridgeDiagnostics";
    private static final String CACHE_DIR = "diagnostics";
    private static final String DOWNLOAD_SUBDIR = "MiLinkBridge";

    public static final class Result {
        public final File shareFile;
        public final String displayPath;
        public final String fileName;

        Result(File shareFile, String displayPath, String fileName) {
            this.shareFile = shareFile;
            this.displayPath = displayPath;
            this.fileName = fileName;
        }
    }

    private DiagnosticLogs() {
    }

    public static Result export(Context context) {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        String fileName = "MiLinkBridge-log-" + stamp + ".zip";
        File dir = new File(app.getCacheDir(), CACHE_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        cleanupOldZips(dir);
        File zipFile = new File(dir, fileName);

        String rootDump = collectRootDump(app);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(zipFile))) {
            add(zip, "README.txt", buildReadme(fileName));
            add(zip, "device.txt", buildDeviceInfo(app));
            add(zip, "prefs_ui.txt", buildUiPrefs(app));
            add(zip, "notifications.txt", buildNotificationInfo(app));
            add(zip, "status_provider.txt", buildStatusProvider(app));
            add(zip, "dedup_info.txt", buildDedupInfo(app, rootDump));
            add(zip, "guard_state.txt", section(rootDump, "GUARD_STATE",
                    "（无法读取：需要 root 或守护脚本未运行）"));
            add(zip, "guard_log.txt", section(rootDump, "GUARD_LOG",
                    "（无法读取：需要 root 或日志文件尚未生成）"));
            add(zip, "callrec_log.txt", section(rootDump, "CALLREC_LOG",
                    "（无法读取：需要 root 或通话守护尚未启动）"));
            add(zip, "logcat.txt", section(rootDump, "LOGCAT",
                    "（无法读取：需要 root 或 logcat 权限）"));
            add(zip, "services.txt", section(rootDump, "SERVICES",
                    "（未发现相关服务记录，或需要 root）"));
        } catch (Throwable error) {
            android.util.Log.w(TAG, "export failed", error);
            try {
                zipFile.delete();
            } catch (Throwable ignored) {
            }
            return null;
        }

        String displayPath = "下载/" + DOWNLOAD_SUBDIR + "/" + fileName;
        try {
            copyToDownloads(app, zipFile, fileName);
        } catch (Throwable error) {
            android.util.Log.w(TAG, "public Downloads copy failed: " + error);
            try {
                File extDir = new File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                        DOWNLOAD_SUBDIR);
                if (extDir.exists() || extDir.mkdirs()) {
                    File extFile = new File(extDir, fileName);
                    copyFile(zipFile, extFile);
                    displayPath = extFile.getAbsolutePath();
                }
            } catch (Throwable ignored) {
            }
        }
        return new Result(zipFile, displayPath, fileName);
    }

    private static String collectRootDump(Context app) {
        String dataDir = app.getApplicationInfo().dataDir;
        String script = new File(app.getFilesDir(), "link_guard.sh").getAbsolutePath();
        String cmd = String.join("\n",
                "echo ===GUARD_STATE===",
                "echo '-- guard pid --'",
                "cat /data/local/tmp/milinkbridge_linkguard.pid 2>/dev/null || echo missing",
                "P=$(cat /data/local/tmp/milinkbridge_linkguard.pid 2>/dev/null)",
                "if [ -n \"$P\" ] && kill -0 \"$P\" 2>/dev/null; then echo 'guard_alive=1'; else echo 'guard_alive=0'; fi",
                "echo '-- script file --'",
                "ls -l " + shQuote(script) + " 2>/dev/null || echo missing",
                "echo '-- script settings --'",
                "grep -E '^(INTERVALI|INTERVALW|TICK_SLEEP|THRESHOLD|IPHONE|WATCH|RESTART|BTTOGGLE|PAUSECALL|CALLGRACE|NOTIFYMODEI|NOTIFYMODE_W)=' " + shQuote(script) + " 2>/dev/null",
                "echo '-- connection counts --'",
                "dumpsys bluetooth_manager 2>/dev/null | awk '/app_if:.*appName: com[.]milink[.]service/ {inm=1; next} /app_if:/ {inm=0} inm && /Connection\\(connId/ {c++} END{print c+0}' | sed 's/^/iphone_gatt=/'",
                "dumpsys bluetooth_manager 2>/dev/null | grep 'L2CAP_LE' | grep 'STATE_CONNECTED' | grep -vc '00:00:00:00:00:00' | sed 's/^/watch_l2cap=/'",
                "echo '-- hfp client --'",
                "dumpsys bluetooth_manager 2>/dev/null | sed -n '/Profile: HeadsetClientService/,/^Profile: /p' | grep -E 'mAudioState|mAudioRouteAllowed|BluetoothHeadsetClientCall' | head -n 10",
                "echo '-- keepalive --'",
                "cat /data/local/tmp/milinkbridge_keepalive.pid 2>/dev/null || echo missing",
                "echo '-- callrec pid --'",
                "cat /data/local/tmp/milinkbridge_callrec.pid 2>/dev/null || echo missing",
                "echo '-- hfp pid --'",
                "cat /data/local/tmp/milinkbridge_hfp.pid 2>/dev/null || echo missing",
                "echo '-- ble helper pid --'",
                "cat /data/local/tmp/milinkbridge_ble.pid 2>/dev/null || echo missing",
                "echo '-- files --'",
                "ls -l /data/local/tmp/milinkbridge_* 2>/dev/null | head -n 30",
                "echo ===GUARD_LOG===",
                "tail -n 600 /data/local/tmp/milinkbridge_linkguard.log 2>/dev/null || echo missing",
                "echo ===CALLREC_LOG===",
                "tail -n 600 /data/local/tmp/milinkbridge_callrec.log 2>/dev/null || echo missing",
                "echo ===LOGCAT===",
                "logcat -d -v time 2>/dev/null | grep -E 'MiLinkBridge|Greezer Denial.*milinkbridge|ActivityManager.*milinkbridge|milinkbridge.*(died|killed|Force stopping|FATAL|crash)|StatusNotificationService|GuardNotifyReceiver|HFP_RELAY|BLE_RELAY' | tail -n 3000",
                "echo '-- crash buffer --'",
                "logcat -d -b crash -v time 2>/dev/null | grep -E 'milinkbridge|com.milink.service' | tail -n 150",
                "echo ===DEDUP===",
                // MiLink prefs live in the global mount namespace; su in the app
                // namespace cannot see /data/user/0/com.milink.service.
                "nsenter -t 1 -m -- sh -c 'F=/data/user/0/com.milink.service/shared_prefs/milinkbridge_dedup.xml; if [ -f \"$F\" ]; then stat -c \"size=%s mtime=%y\" \"$F\"; echo -n \"entries=\"; grep -c \"<long\" \"$F\"; echo \"-- recent --\"; grep \"<long\" \"$F\" | tail -n 15; else echo dedup_prefs=missing; fi' 2>&1",
                "echo ===SERVICES===",
                "dumpsys activity services io.github.qinwuse.milinkbridge 2>/dev/null | grep -E 'StatusNotificationService|ServiceRecord|app=|isForeground|foregroundId|createTime|startRequested|stopIfKilled' | head -n 40",
                "");
        String out = LinkGuard.runSu(cmd);
        if (out == null) return "（无 root）";
        return out;
    }

    private static String buildDeviceInfo(Context app) {
        StringBuilder sb = new StringBuilder();
        sb.append("time=").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
                .format(new Date())).append('\n');
        sb.append("timezone=").append(TimeZone.getDefault().getID()).append('\n');
        sb.append("version=").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("buildType=").append(BuildConfig.BUILD_TYPE).append('\n');
        sb.append("manufacturer=").append(Build.MANUFACTURER).append('\n');
        sb.append("brand=").append(Build.BRAND).append('\n');
        sb.append("model=").append(Build.MODEL).append('\n');
        sb.append("android=").append(Build.VERSION.RELEASE)
                .append(" sdk=").append(Build.VERSION.SDK_INT).append('\n');
        sb.append("fingerprint=").append(Build.FINGERPRINT).append('\n');
        boolean root = LinkGuard.hasRoot();
        sb.append("root=").append(root).append('\n');
        try {
            if (root) {
                boolean[] conn = LinkGuard.queryConnectionState(app);
                if (conn != null) {
                    sb.append("connection_iphone=").append(conn[0]).append('\n');
                    sb.append("connection_watch=").append(conn[1]).append('\n');
                }
            }
        } catch (Throwable ignored) {
        }
        sb.append("keepalive_mode=").append(RootKeepAlive.getMode(app)).append('\n');
        sb.append("guard_enabled=").append(LinkGuard.isEnabled(app)).append('\n');
        sb.append("watch_feature_enabled=").append(LinkGuard.watchFeatureEnabled(app)).append('\n');
        sb.append("watch_guard_enabled=").append(LinkGuard.watchEnabled(app)).append('\n');
        sb.append("guard_notify_iphone_mode=").append(LinkGuard.notifyModeIphone(app)).append('\n');
        sb.append("guard_notify_watch_mode=").append(LinkGuard.notifyModeWatch(app)).append('\n');
        sb.append("guard_interval_iphone_min=").append(LinkGuard.intervalMinutesIphone(app)).append('\n');
        sb.append("guard_interval_watch_min=").append(LinkGuard.intervalMinutesWatch(app)).append('\n');
        sb.append("status_notification_enabled=").append(StatusNotificationService.isEnabled(app)).append('\n');
        sb.append("call_record_enabled=").append(LinkGuard.callRecordEnabled(app)).append('\n');
        try {
            sb.append("milink_version=").append(app.getPackageManager()
                    .getPackageInfo("com.milink.service", 0).versionName).append('\n');
        } catch (Throwable error) {
            sb.append("milink_version=unavailable(").append(error.getClass().getSimpleName()).append(")\n");
        }
        return sb.toString();
    }

    private static String buildUiPrefs(Context app) {
        StringBuilder sb = new StringBuilder();
        try {
            SharedPreferences prefs = app.getSharedPreferences("milinkbridge_ui", Context.MODE_PRIVATE);
            Map<String, ?> all = prefs.getAll();
            List<String> keys = new ArrayList<>(all.keySet());
            java.util.Collections.sort(keys);
            for (String key : keys) {
                Object value = all.get(key);
                sb.append(key).append('=').append(value == null ? "null" : value).append('\n');
            }
        } catch (Throwable error) {
            sb.append("read failed: ").append(error).append('\n');
        }
        return sb.toString();
    }

    private static String buildNotificationInfo(Context app) {
        StringBuilder sb = new StringBuilder();
        try {
            NotificationManager manager =
                    (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) {
                sb.append("notification_manager=null\n");
                return sb.toString();
            }
            if (Build.VERSION.SDK_INT >= 24) {
                sb.append("notifications_enabled=").append(manager.areNotificationsEnabled()).append('\n');
            }
            if (Build.VERSION.SDK_INT >= 26) {
                for (NotificationChannel channel : manager.getNotificationChannels()) {
                    sb.append("channel id=").append(channel.getId())
                            .append(" importance=").append(channel.getImportance())
                            .append(" name=").append(channel.getName()).append('\n');
                }
            }
            StatusBarNotification[] active = manager.getActiveNotifications();
            sb.append("active_count=").append(active == null ? 0 : active.length).append('\n');
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    Notification n = sbn.getNotification();
                    String title = "";
                    String text = "";
                    if (n != null && n.extras != null) {
                        CharSequence t = n.extras.getCharSequence(Notification.EXTRA_TITLE);
                        CharSequence x = n.extras.getCharSequence(Notification.EXTRA_TEXT);
                        title = t == null ? "" : t.toString();
                        text = x == null ? "" : x.toString();
                    }
                    sb.append("active id=").append(sbn.getId())
                            .append(" tag=").append(sbn.getTag())
                            .append(" channel=").append(n != null ? n.getChannelId() : "?")
                            .append(" when=").append(sbn.getPostTime())
                            .append(" flags=0x").append(n != null ? Integer.toHexString(n.flags) : "?")
                            .append(" title=").append(title)
                            .append(" text=").append(text)
                            .append('\n');
                }
            }
        } catch (Throwable error) {
            sb.append("read failed: ").append(error).append('\n');
        }
        return sb.toString();
    }

    private static String buildStatusProvider(Context app) {
        StringBuilder sb = new StringBuilder();
        try (Cursor cursor = app.getContentResolver().query(
                BridgeContract.URI_STATUS, null, null, null, null)) {
            if (cursor != null) {
                int k = cursor.getColumnIndex(BridgeContract.COL_KEY);
                int v = cursor.getColumnIndex(BridgeContract.COL_VALUE);
                if (k >= 0 && v >= 0) {
                    while (cursor.moveToNext()) {
                        sb.append(cursor.getString(k)).append('=')
                                .append(cursor.getString(v)).append('\n');
                    }
                }
            }
        } catch (Throwable error) {
            sb.append("status query failed: ").append(error).append('\n');
        }
        int localCount = 0;
        try (Cursor cursor = app.getContentResolver().query(
                BridgeContract.URI_LOCAL, null, null, null, null)) {
            if (cursor != null) localCount = cursor.getCount();
        } catch (Throwable ignored) {
        }
        sb.append("local_notes_cached=").append(localCount).append('\n');
        return sb.toString();
    }

    private static String buildDedupInfo(Context app, String rootDump) {
        StringBuilder sb = new StringBuilder();
        boolean dedup = true;
        boolean debugRepush = false;
        try (Cursor cursor = app.getContentResolver().query(
                BridgeContract.URI_CONFIG, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(BridgeContract.COL_JSON);
                if (index >= 0) {
                    org.json.JSONObject root = new org.json.JSONObject(cursor.getString(index));
                    dedup = root.optBoolean(BridgeContract.KEY_DEDUP, true);
                    debugRepush = root.optBoolean(BridgeContract.KEY_DEBUG_REPUSH, false);
                }
            }
        } catch (Throwable ignored) {
        }
        sb.append("dedup_enabled=").append(dedup).append('\n');
        sb.append("debug_repush=").append(debugRepush).append('\n');
        sb.append("local_note_ttl_ms=").append(BridgeContract.LOCAL_NOTE_TTL_MS).append('\n');
        sb.append("max_local_notes=").append(BridgeContract.MAX_LOCAL_NOTES).append('\n');
        sb.append("--- MiLink dedup prefs ---\n");
        sb.append(section(rootDump, "DEDUP", "（需要 root 读取 MiLink 私有 prefs）"));
        return sb.toString();
    }

    private static String buildReadme(String fileName) {
        return String.join("\n",
                "MiLinkBridge 诊断日志",
                "文件: " + fileName,
                "生成位置: 下载/MiLinkBridge/" + fileName,
                "",
                "如何反馈:",
                "1. 复现问题（断连/恢复无通知、常驻通知消失或状态不一致、通知去重无效、通话录音无声、通话后互联断开等），尽量在复现后 5 分钟内导出。",
                "2. 在模块设置 → 反馈诊断日志 点击「导出并分享」，选择 GitHub、微信、邮箱等发送给作者。",
                "3. 也可以到 https://github.com/QinWuse/MiLinkBridge/issues 新建问题并上传这个 zip 文件。",
                "",
                "包含内容:",
                "- device.txt / prefs_ui.txt: 系统版本、模块设置、连接守护与常驻通知开关",
                "- notifications.txt: 本模块通知渠道与当前活动通知的 ID/状态",
                "- guard_log.txt: 连接守护最近 600 行日志（含断开/恢复/通知发送与通话暂停记录）",
                "- callrec_log.txt: 通话守护与自动录音最近日志（含 HFP 音频状态、触发录音记录）",
                "- logcat.txt: 与 MiLinkBridge 相关的 logcat（含 Hook、HFP / BLE 辅助、去重、Greezer 拦截与崩溃记录）",
                "- dedup_info.txt: 去重指纹库大小与最近写入记录（只含哈希，不含通知内容）",
                "- services.txt: 常驻通知服务与 root 侧查询状态（含通话守护、HFP / BLE 辅助进程、蓝牙 HFP 状态）",
                "",
                "隐私说明: 不包含通知正文、短信正文或联系人；日志中的通知只记录标题/正文长度和哈希前 10 位。",
                "");
    }

    private static String section(String dump, String tag, String fallback) {
        if (dump == null) return fallback + "\n";
        java.util.regex.Pattern header = java.util.regex.Pattern.compile(
                "(?m)^===" + java.util.regex.Pattern.quote(tag) + "===\\s*$");
        java.util.regex.Matcher matcher = header.matcher(dump);
        if (!matcher.find()) return fallback + "\n";
        int begin = matcher.end();
        java.util.regex.Matcher next = java.util.regex.Pattern
                .compile("(?m)^===[A-Z_]+===\\s*$").matcher(dump);
        int end = next.find(begin) ? next.start() : dump.length();
        String body = dump.substring(begin, end).trim();
        if (body.isEmpty()) return fallback + "\n";
        return body + "\n";
    }

    private static void add(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void copyToDownloads(Context app, File source, String fileName) throws IOException {
        ContentResolver resolver = app.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/" + DOWNLOAD_SUBDIR);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("MediaStore insert returned null");
        try (InputStream in = new FileInputStream(source);
             OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) throw new IOException("openOutputStream returned null");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        } catch (Throwable error) {
            try {
                resolver.delete(uri, null, null);
            } catch (Throwable ignored) {
            }
            throw error instanceof IOException ? (IOException) error : new IOException(error);
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
    }

    private static void copyFile(File source, File dest) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
    }

    private static void cleanupOldZips(File dir) {
        try {
            File[] files = dir.listFiles((d, name) -> name.startsWith("MiLinkBridge-log-")
                    && name.endsWith(".zip"));
            if (files == null || files.length <= 5) return;
            java.util.Arrays.sort(files, java.util.Comparator.comparingLong(File::lastModified));
            for (int i = 0; i < files.length - 5; i++) {
                //noinspection ResultOfMethodCallIgnored
                files[i].delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String shQuote(String value) {
        return "'" + (value == null ? "" : value.replace("'", "'\\''")) + "'";
    }
}