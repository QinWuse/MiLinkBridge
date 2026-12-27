package io.github.qinwuse.milinkbridge.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Build;
import android.util.Log;

import io.github.qinwuse.milinkbridge.data.BridgeContract;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 连接守护（实验性）：把「iPhone 蓝牙自动重连」类内核模块的能力搬进本应用。
 *
 * <p>通过 root 运行一个轻量守护脚本，分别周期检测两条链路：
 * iPhone 走 GATT（{@code appName: com.milink.service} 的 LE Connection），
 * Apple Watch 走 L2CAP_LE（Socket Events 里的 STATE_CONNECTED）。
 * 任一链路连续多次断开时，依次唤醒互联服务运行态、重启互联服务，
 * 必要时关开蓝牙，并按 10/20/40/80 分钟退避。恢复手段由共享开关控制。
 */
public final class LinkGuard {
    private static final String TAG = "MiLinkBridgeUI";
    private static final String PREFS = "milinkbridge_ui";

    public static final String KEY_ENABLED = "guard_enabled";
    public static final String KEY_RESTART = "guard_restart";
    public static final String KEY_BT_TOGGLE = "guard_bt_toggle";
    public static final String KEY_PAUSE_CALL = "guard_pause_call";
    public static final String KEY_NOTIFY_MODE_IPHONE = "guard_notify_mode_iphone";
    public static final String KEY_NOTIFY_MODE_WATCH = "guard_notify_mode_watch";
    public static final String KEY_WATCH = "guard_watch";
    public static final String KEY_WATCH_FEATURE = "watch_feature_enabled";
    public static final String KEY_INTERVAL = "guard_interval_min";
    public static final String KEY_INTERVAL_IPHONE = "guard_interval_min_iphone";
    public static final String KEY_INTERVAL_WATCH = "guard_interval_min_watch";
    public static final String KEY_CALL_RECORD = "iphone_call_record";

    private static final String SCRIPT_FILE = "link_guard.sh";
    private static final String CALL_SCRIPT_FILE = "call_recorder.sh";
    private static final String PID_FILE = "/data/local/tmp/milinkbridge_linkguard.pid";
    private static final String LOG_FILE = "/data/local/tmp/milinkbridge_linkguard.log";
    private static final String CALL_PID_FILE = "/data/local/tmp/milinkbridge_callrec.pid";
    private static final String CALL_CHILD_PID_FILE = "/data/local/tmp/milinkbridge_callrec_child.pid";
    private static final String CALL_STOP_FILE = "/data/local/tmp/milinkbridge_callrec.stop";
    private static final String CALL_CURRENT_FILE = "/data/local/tmp/milinkbridge_callrec.current";
    private static final String CALL_VERSION_FILE = "/data/local/tmp/milinkbridge_callrec.ver";
    private static final String CALL_VERSION = "3";
    private static final String CALL_LOG_FILE = "/data/local/tmp/milinkbridge_callrec.log";
    private static final String CALL_TRIGGER_FILE = "/data/local/tmp/milinkbridge_callrec.trigger";
    private static final String CALL_HFP_STOP_FILE = "/data/local/tmp/milinkbridge_hfp.stop";
    private static final String CALL_HFP_PID_FILE = "/data/local/tmp/milinkbridge_hfp.pid";
    public static final String CALL_ARCHIVE_DIR = "CallRecordings";
    private static final String MARKER_OK = "MILINK_OK";
    private static final String MARKER_FAIL = "MILINK_FAIL";

    private static final String[] SU_BINARIES = {
            "su", "/data/adb/ksu/bin/su", "/data/adb/magisk/su", "/system/bin/su"
    };

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MB-LinkGuard");
        t.setDaemon(true);
        return t;
    });

    private LinkGuard() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context c) {
        return prefs(c).getBoolean(KEY_ENABLED, false);
    }

    public static boolean restartService(Context c) {
        return prefs(c).getBoolean(KEY_RESTART, true);
    }

    public static boolean toggleBluetooth(Context c) {
        return prefs(c).getBoolean(KEY_BT_TOGGLE, false);
    }

    public static boolean pauseInCall(Context c) {
        return prefs(c).getBoolean(KEY_PAUSE_CALL, true);
    }

    /** 实验性：检测到 iPhone 跨设备通话时自动录音（默认关闭）。 */
    public static boolean callRecordEnabled(Context c) {
        return prefs(c).getBoolean(KEY_CALL_RECORD, false);
    }

    public static void setCallRecordEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(KEY_CALL_RECORD, enabled).apply();
    }

    /** 连接状态通知：0 不通知 / 1 断开时 / 2 恢复时 / 3 断开和恢复时都通知。 */
    public static int notifyModeIphone(Context c) {
        int v = prefs(c).getInt(KEY_NOTIFY_MODE_IPHONE, 0);
        return (v >= 0 && v <= 3) ? v : 0;
    }

    public static void setNotifyModeIphone(Context c, int mode) {
        prefs(c).edit().putInt(KEY_NOTIFY_MODE_IPHONE, mode).apply();
    }

    public static int notifyModeWatch(Context c) {
        int v = prefs(c).getInt(KEY_NOTIFY_MODE_WATCH, 0);
        return (v >= 0 && v <= 3) ? v : 0;
    }

    public static void setNotifyModeWatch(Context c, int mode) {
        prefs(c).edit().putInt(KEY_NOTIFY_MODE_WATCH, mode).apply();
    }

    public static boolean watchEnabled(Context c) {
        return prefs(c).getBoolean(KEY_WATCH, false);
    }

    /** Apple Watch 功能总开关；关闭后隐藏手表状态并停用所有手表相关功能。 */
    public static boolean watchFeatureEnabled(Context c) {
        return prefs(c).getBoolean(KEY_WATCH_FEATURE, true);
    }

    public static void setWatchFeatureEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(KEY_WATCH_FEATURE, enabled).apply();
    }

    private static boolean watchGuardActive(Context c) {
        return watchFeatureEnabled(c) && watchEnabled(c);
    }

    private static int normalizeInterval(int v) {
        return (v == 0 || v == 1 || v == 2 || v == 5) ? v : 1;
    }

    /** iPhone 独立检测间隔；旧版本只有共享间隔时沿用旧值。 */
    public static int intervalMinutesIphone(Context c) {
        SharedPreferences p = prefs(c);
        return normalizeInterval(p.getInt(KEY_INTERVAL_IPHONE, p.getInt(KEY_INTERVAL, 1)));
    }

    /** Apple Watch 独立检测间隔；未单独设置过时沿用旧共享间隔或 iPhone 设置。 */
    public static int intervalMinutesWatch(Context c) {
        SharedPreferences p = prefs(c);
        int fallback = p.contains(KEY_INTERVAL_IPHONE)
                ? p.getInt(KEY_INTERVAL_IPHONE, 1)
                : p.getInt(KEY_INTERVAL, 1);
        return normalizeInterval(p.getInt(KEY_INTERVAL_WATCH, fallback));
    }

    public static void setBoolean(Context c, String key, boolean value) {
        prefs(c).edit().putBoolean(key, value).apply();
    }

    public static void setIntervalIphone(Context c, int minutes) {
        prefs(c).edit()
                .putInt(KEY_INTERVAL_IPHONE, minutes)
                .putInt(KEY_INTERVAL, minutes)
                .apply();
    }

    public static void setIntervalWatch(Context c, int minutes) {
        prefs(c).edit().putInt(KEY_INTERVAL_WATCH, minutes).apply();
    }

    /** 按当前开关重建 / 停止守护脚本。 */
    public static void syncAsync(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                if (isEnabled(app) || watchGuardActive(app)) {
                    // 先停掉旧脚本，确保修改后的开关和间隔立即生效。
                    runSu(disableScript());
                    File script = writeScript(app);
                    String out = runSu(enableLauncher(script.getAbsolutePath()));
                    Log.i(TAG, "[guard] start ok=" + out.contains(MARKER_OK) + " " + out.trim());
                } else {
                    String out = runSu(disableScript());
                    Log.i(TAG, "[guard] stop " + out.trim());
                }
            } catch (Throwable error) {
                Log.w(TAG, "[guard] sync failed: " + error, error);
            }
        });
    }

    /** 按当前开关启动或停止 iPhone 通话守护（自动录音关闭时仍保留音频路由协助）。 */
    public static void syncCallRecorderAsync(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                String currentApk = shQuote(app.getApplicationInfo().sourceDir);
                String expectedVersion = CALL_VERSION + "-" + (callRecordEnabled(app) ? "1" : "0");
                String state = runSu(String.join("\n",
                        "if [ -f " + CALL_PID_FILE + " ]; then",
                        "  P=$(cat " + CALL_PID_FILE + " 2>/dev/null)",
                        "  if [ -n \"$P\" ] && kill -0 \"$P\" 2>/dev/null; then",
                        "    V=$(cat " + CALL_VERSION_FILE + " 2>/dev/null | tr -d '\\r\\n ')",
                        "    A=$(grep -m1 '^APK=' " + shQuote(new File(app.getFilesDir(), CALL_SCRIPT_FILE).getAbsolutePath()) + " 2>/dev/null | cut -d= -f2-)",
                        "    if [ \"$V\" = \"" + expectedVersion + "\" ] && [ \"$A\" = " + currentApk + " ]; then echo MILINK_RUNNING; exit 0; fi",
                        "  fi",
                        "fi",
                        "echo MILINK_NEED",
                        ""));
                if (state.contains("MILINK_RUNNING")) {
                    Log.i(TAG, "[callrec] already running mode=" + expectedVersion);
                    return;
                }
                runSu(disableCallRecorderScript(app));
                File script = writeCallRecorderScript(app);
                String out = runSu(enableCallLauncher(script.getAbsolutePath()));
                Log.i(TAG, "[callrec] start ok=" + out.contains(MARKER_OK) + " mode=" + expectedVersion + " " + out.trim());
            } catch (Throwable error) {
                Log.w(TAG, "[callrec] sync failed: " + error, error);
            }
        });
    }

    public static String callRecorderLogTail(int lines) {
        String out = runSu("tail -n " + lines + " " + CALL_LOG_FILE + " 2>/dev/null");
        return out == null ? "" : out;
    }

    public static String logTail(Context context, int lines) {
        String out = runSu("tail -n " + lines + " " + LOG_FILE + " 2>/dev/null");
        return out == null ? "" : out;
    }

    /**
     * 检测当前设备是否具备可用的 root 权限。仅用于界面启用状态与点击提示，不执行任何业务操作。
     */
    public static boolean hasRoot() {
        String out = runSu("id");
        if (out == null) return false;
        String trimmed = out.trim();
        if (trimmed.isEmpty() || "NO_SU".equals(trimmed) || "TIMEOUT".equals(trimmed)) return false;
        return out.contains("uid=0");
    }

    private static volatile boolean[] stableConnectionState;
    private static int stableIphoneMisses;
    private static int stableWatchMisses;
    private static volatile boolean lastIphoneHookAuthoritative;

    /**
     * 经过防抖的连接状态：连接恢复立即生效；断开需要连续两次检测不到才确认，
     * 避免互联服务短时重注册 / GATT 抖动导致通知栏与 App 状态来回跳。
     * 读取失败时沿用上一次确认状态，不把临时异常显示成断开。
     */
    public static synchronized boolean[] queryConnectionStateStable(Context context) {
        boolean[] raw = queryConnectionState(context);
        if (raw == null) {
            return stableConnectionState == null ? null : stableConnectionState.clone();
        }
        if (stableConnectionState == null) {
            stableConnectionState = raw.clone();
            stableIphoneMisses = 0;
            stableWatchMisses = 0;
            return stableConnectionState.clone();
        }
        if (raw[0]) {
            stableIphoneMisses = 0;
            stableConnectionState[0] = true;
        } else if (lastIphoneHookAuthoritative) {
            // Hook GATT callback 给出的是精确状态，断开时不需要再等两轮
            stableIphoneMisses = 0;
            stableConnectionState[0] = false;
        } else if (++stableIphoneMisses >= 2) {
            stableConnectionState[0] = false;
        }
        if (raw[1]) {
            stableWatchMisses = 0;
            stableConnectionState[1] = true;
        } else if (++stableWatchMisses >= 2) {
            stableConnectionState[1] = false;
        }
        return stableConnectionState.clone();
    }

    public static synchronized void resetStableConnectionState() {
        stableConnectionState = null;
        stableIphoneMisses = 0;
        stableWatchMisses = 0;
        lastIphoneHookAuthoritative = false;
    }

    /**
     * 通过 root + 互联服务 GATT hook 读取当前连接状态，返回
     * [iPhone 已连接, Apple Watch 已连接]；无 root 或读取失败时返回 null。
     *
     * <p>Android 17 的 GATT dump 含 Connection(connId)，旧版 awk 可继续使用；
     * Android 16 / HyperOS 3 不再输出该行，因此优先采用 hook 在
     * com.milink.service 进程内监听到的 BluetoothGatt 连接状态。
     */
    public static synchronized boolean[] queryConnectionState(Context context) {
        lastIphoneHookAuthoritative = false;
        String script = String.join("\n",
                "F=/data/local/tmp/milinkbridge_conn_$$.txt",
                "dumpsys bluetooth_manager 2>/dev/null > \"$F\" || { rm -f \"$F\"; exit 1; }",
                "IC=$(awk '/app_if:.*appName: com[.]milink[.]service/ {inm=1; next} /app_if:/ {inm=0} inm && /Connection\\(connId/ {c++} END{print c+0}' \"$F\" 2>/dev/null)",
                "WC=$(grep 'L2CAP_LE' \"$F\" 2>/dev/null | grep 'STATE_CONNECTED' | grep -vc '00:00:00:00:00:00')",
                "rm -f \"$F\"",
                "[ -z \"$IC\" ] && IC=0",
                "[ -z \"$WC\" ] && WC=0",
                "echo \"CONN $IC $WC\"");
        String out = runSu(script);
        if (out == null || "NO_SU".equals(out.trim())) return null;
        boolean dumpsysIphone = false;
        boolean dumpsysWatch = false;
        boolean parsed = false;
        for (String raw : out.split("\n")) {
            String line = raw.trim();
            if (!line.startsWith("CONN ")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length < 3) continue;
            try {
                dumpsysIphone = Integer.parseInt(parts[1]) > 0;
                dumpsysWatch = Integer.parseInt(parts[2]) > 0;
                parsed = true;
            } catch (NumberFormatException ignored) {
            }
        }
        if (!parsed) return null;

        Map<String, String> status = readBridgeStatus(context);
        long now = System.currentTimeMillis();
        long lastNotif = parseLong(status.get(BridgeContract.STATUS_LAST_NOTIFICATION));
        boolean hookKnown = false;
        boolean hookConnected = false;
        long hookChanged = 0L;
        for (Map.Entry<String, String> entry : status.entrySet()) {
            String key = entry.getKey();
            if (key == null || !key.startsWith(BridgeContract.STATUS_GATT_STATE_PREFIX)) continue;
            String proc = key.substring(BridgeContract.STATUS_GATT_STATE_PREFIX.length());
            long updated = parseLong(status.get(BridgeContract.gattUpdatedKey(proc)));
            if (updated <= 0 || now - updated > BridgeContract.GATT_HOOK_FRESH_MS) continue;
            String state = entry.getValue();
            if (!"1".equals(state) && !"0".equals(state)) continue;
            hookKnown = true;
            long changed = parseLong(status.get(BridgeContract.gattChangedKey(proc)));
            if (changed > hookChanged) hookChanged = changed;
            if ("1".equals(state)) hookConnected = true;
        }

        boolean iphoneConnected;
        if (dumpsysIphone || (hookKnown && hookConnected)) {
            iphoneConnected = true;
        } else if (hookKnown) {
            // hook 明确为断开；仅当之后又有新的 iPhone 通知到达，才认为 hook 漏了回连事件
            iphoneConnected = lastNotif > 0 && lastNotif > hookChanged
                    && now - lastNotif <= BridgeContract.DEVICE_CONNECTED_MS;
        } else {
            // Android 16 及以下 dump 不含 GATT 连接；hook 还没上报时用最近的
            // iPhone 通知兜底，避免刚同步完通知仍显示未连接。Android 17+
            // 继续以 dumpsys 为准，不用通知时间延长断连状态。
            iphoneConnected = Build.VERSION.SDK_INT <= 36
                    && lastNotif > 0
                    && now - lastNotif <= BridgeContract.DEVICE_CONNECTED_MS;
        }
        lastIphoneHookAuthoritative = hookKnown;
        return new boolean[]{iphoneConnected, dumpsysWatch};
    }

    private static Map<String, String> readBridgeStatus(Context context) {
        Map<String, String> status = new HashMap<>();
        if (context == null) return status;
        try (Cursor cursor = context.getContentResolver().query(
                BridgeContract.URI_STATUS, null, null, null, null)) {
            if (cursor == null) return status;
            int keyIndex = cursor.getColumnIndex(BridgeContract.COL_KEY);
            int valueIndex = cursor.getColumnIndex(BridgeContract.COL_VALUE);
            if (keyIndex < 0 || valueIndex < 0) return status;
            while (cursor.moveToNext()) {
                String key = cursor.getString(keyIndex);
                if (key != null) status.put(key, cursor.getString(valueIndex));
            }
        } catch (Throwable error) {
            Log.w(TAG, "read status failed: " + error);
        }
        return status;
    }

    private static long parseLong(String value) {
        if (value == null) return 0L;
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    /**
     * 读取小米互联保存的 Apple Watch 类型（如 Series / SE / Ultra）。
     * 该信息不包含 GPS/蜂窝版本，也未提供具体代数编号，无法读取时返回 null。
     */
    public static String queryDefaultOutgoingRoute() {
        String out = runSu("dumpsys telecom 2>/dev/null | grep -m1 'defaultOutgoing:'");
        if (out == null) return "未知";
        String line = out.trim();
        if (line.isEmpty() || "NO_SU".equals(line) || "TIMEOUT".equals(line)) return "未知";
        if (line.contains("com.android.bluetooth")) return "iPhone（经iPhone拨出）";
        if (line.contains("com.android.phone")) return "本机SIM卡";
        if (line.contains("null")) return "未设置";
        return "未知";
    }

    /**
     * 通过 root 读取已插入 SIM 卡的槽位与显示名称，返回 "slot|name" 列表。
     * 读不到时返回空列表，由调用方回退为通用的「本机SIM卡」选项。
     */
    public static List<String> queryActiveSimSlots() {
        List<String> result = new ArrayList<>();
        try {
            String raw = runSu("content query --uri content://telephony/siminfo "
                    + "--projection slot_index:display_name:name 2>/dev/null");
            if (raw == null || raw.trim().isEmpty() || "NO_SU".equals(raw.trim())
                    || "TIMEOUT".equals(raw.trim())) {
                return result;
            }
            TreeMap<Integer, String> slots = new TreeMap<>();
            Pattern slotPattern = Pattern.compile("slot_index=(\\d+)");
            Pattern displayPattern = Pattern.compile("display_name=([^,}\\n]*)");
            Pattern namePattern = Pattern.compile("(?:^|,\\s*)name=([^,}\\n]*)");
            for (String line : raw.split("\n")) {
                Matcher slotMatcher = slotPattern.matcher(line);
                if (!slotMatcher.find()) continue;
                int slot;
                try {
                    slot = Integer.parseInt(slotMatcher.group(1));
                } catch (NumberFormatException ignored) {
                    continue;
                }
                String label = "";
                Matcher displayMatcher = displayPattern.matcher(line);
                if (displayMatcher.find()) label = displayMatcher.group(1).trim();
                if (label.isEmpty()) {
                    Matcher nameMatcher = namePattern.matcher(line);
                    if (nameMatcher.find()) label = nameMatcher.group(1).trim();
                }
                if ("null".equalsIgnoreCase(label)) label = "";
                slots.put(slot, label);
            }
            for (Map.Entry<Integer, String> entry : slots.entrySet()) {
                result.add(entry.getKey() + "|" + entry.getValue());
            }
        } catch (Throwable error) {
            Log.w(TAG, "queryActiveSimSlots failed: " + error);
        }
        return result;
    }

    public static String queryWatchModel() {
        String appList = runSu("nsenter -t 1 -m -- cat /data/data/com.milink.service/shared_prefs/app_list_prefs.xml 2>/dev/null || cat /data/data/com.milink.service/shared_prefs/app_list_prefs.xml 2>/dev/null");
        if (appList != null && !"NO_SU".equals(appList.trim())) {
            String decoded = appList.replace("&quot;", "\"").replace("&amp;", "&");
            Matcher full = Pattern.compile("\"deviceName\"\\s*:\\s*\"([^\"]*)\"").matcher(decoded);
            while (full.find()) {
                String name = full.group(1).trim();
                if (name.toLowerCase(Locale.ROOT).contains("apple watch")) return name;
            }
        }
        String xml = runSu("nsenter -t 1 -m -- cat /data/data/com.milink.service/shared_prefs/apple_watch_storage.xml 2>/dev/null || cat /data/data/com.milink.service/shared_prefs/apple_watch_storage.xml 2>/dev/null");
        if (xml == null || xml.trim().isEmpty() || "NO_SU".equals(xml.trim())) return null;
        String decoded = xml.replace("&quot;", "\"").replace("&amp;", "&");
        Matcher matcher = Pattern.compile("\"awModel\"\\s*:\\s*\"([^\"]*)\"").matcher(decoded);
        if (!matcher.find()) return null;
        String model = matcher.group(1).trim();
        if (model.isEmpty()) return null;
        String lower = model.toLowerCase();
        if (lower.equals("series")) return "Apple Watch Series";
        if (lower.equals("se")) return "Apple Watch SE";
        if (lower.equals("ultra")) return "Apple Watch Ultra";
        if (lower.startsWith("apple watch")) return model;
        return "Apple Watch " + model;
    }

    
    /**
     * 尝试读取 Apple Watch 的设备名称（例如用户自定义的名称）；系统蓝牙信息通常只暴露名称
     * “Apple Watch”，不包含 Series/Ultra/SE 这类具体型号。无 root 或未找到时返回 null。
     */
    public static String queryWatchName() {
        String out = runSu("nsenter -t 1 -m -- grep '^Name = ' /data/misc/bluedroid/bt_remote_dev_info.conf 2>/dev/null || grep '^Name = ' /data/misc/bluedroid/bt_remote_dev_info.conf 2>/dev/null");
        if (out == null || "NO_SU".equals(out.trim())) return null;
        String found = null;
        for (String raw : out.split("\n")) {
            String line = raw.trim();
            if (!line.startsWith("Name = ")) continue;
            String name = line.substring(7).trim();
            if (name.isEmpty()) continue;
            String lower = name.toLowerCase();
            if (!lower.contains("watch")) continue;
            if (lower.contains("huawei") || lower.contains("xiaomi") || lower.contains("redmi")
                    || lower.contains("oppo") || lower.contains("oneplus") || lower.contains("ticwatch")) {
                continue;
            }
            if (found == null || lower.contains("apple")) found = name;
        }
        return found;
    }

    /**
     * 通过连接守护的同一通道发送一条测试通知，用于验证连接状态改变通知能否正常送达。
     * 优先走 root 广播唤醒 GuardNotifyReceiver，无 root 时直接由应用发出通知。
     */
    public static void sendTestNotification(Context context, String label) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        final String who = (label == null || label.trim().isEmpty()) ? "Apple Watch" : label.trim();
        final String text = who + "连接状态改变通知测试";
        IO.execute(() -> {
            String safe = text.replace("\\", "").replace("\"", "").replace("`", "");
            String cmd = "am broadcast --receiver-foreground --include-stopped-packages"
                    + " -a io.github.qinwuse.milinkbridge.action.GUARD_NOTIFY"
                    + " -n io.github.qinwuse.milinkbridge/.app.GuardNotifyReceiver"
                    + " --es text \"" + safe + "\" 2>&1";
            String out = runSu(cmd);
            if (out == null || "NO_SU".equals(out.trim()) || out.contains("Error:")) {
                GuardNotifyReceiver.post(app, text);
            }
        });
    }

    private static File writeScript(Context app) throws IOException {
        File file = new File(app.getFilesDir(), SCRIPT_FILE);
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(buildScript(app).getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
        return file;
    }

    private static File writeCallRecorderScript(Context app) throws IOException {
        File dir = new File(app.getFilesDir(), CALL_ARCHIVE_DIR);
        if (!dir.exists()) dir.mkdirs();
        File file = new File(app.getFilesDir(), CALL_SCRIPT_FILE);
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(buildCallRecorderScript(app).getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
        return file;
    }

    private static String shQuote(String value) {
        return "'" + (value == null ? "" : value.replace("'", "'\\''")) + "'";
    }

    /**
     * Root daemon for experimental iPhone call recording. It watches the
     * mirror_call_relay_active global setting written by Xiaomi Mirror while
     * an iPhone call is relayed, starts CallRecorderMain through app_process,
     * and asks it to finalise the WAV when the relay ends.
     */
    private static String buildCallRecorderScript(Context app) {
        String apk = app.getApplicationInfo().sourceDir;
        String outDir = new File(app.getFilesDir(), CALL_ARCHIVE_DIR).getAbsolutePath();
        String dataDir = app.getApplicationInfo().dataDir;
        String recordMode = callRecordEnabled(app) ? "1" : "0";
        return String.join("\n",
                "#!/system/bin/sh",
                "# MiLink Bridge iPhone call relay + optional recorder daemon",
                "PIDFILE=" + CALL_PID_FILE,
                "RECPIDFILE=" + CALL_CHILD_PID_FILE,
                "STOPFILE=" + CALL_STOP_FILE,
                "CURFILE=" + CALL_CURRENT_FILE,
                "TRIGGER=" + CALL_TRIGGER_FILE,
                "HFPSTOP=" + CALL_HFP_STOP_FILE,
                "HFPPID=" + CALL_HFP_PID_FILE,
                "LOG=" + CALL_LOG_FILE,
                "APK=" + shQuote(apk),
                "OUTDIR=" + shQuote(outDir),
                "APP_DATA=" + shQuote(dataDir),
                "RECORD=" + recordMode,
                "if [ -f \"$PIDFILE\" ]; then",
                "  OLD=$(cat \"$PIDFILE\" 2>/dev/null)",
                "  if [ -n \"$OLD\" ] && kill -0 \"$OLD\" 2>/dev/null; then exit 0; fi",
                "fi",
                "echo $$ > \"$PIDFILE\"",
                "echo " + CALL_VERSION + "-" + recordMode + " > " + CALL_VERSION_FILE,
                "mkdir -p \"$OUTDIR\"",
                "APPUID=$(stat -c %u \"$APP_DATA\" 2>/dev/null)",
                "settings put global milinkbridge_call_record_enabled 1 >/dev/null 2>&1",
                "rm -f \"$TRIGGER\" \"$HFPSTOP\" \"$HFPPID\"",
                "HFPSTART=0",
                "log() { echo \"$(date '+%m-%d %H:%M:%S') $1\" >> \"$LOG\"; }",
                "is_rec() { [ -f \"$RECPIDFILE\" ] && RP=$(cat \"$RECPIDFILE\" 2>/dev/null) && [ -n \"$RP\" ] && kill -0 \"$RP\" 2>/dev/null; }",
                "is_hfp() { [ -f \"$HFPPID\" ] && HP=$(cat \"$HFPPID\" 2>/dev/null) && [ -n \"$HP\" ] && kill -0 \"$HP\" 2>/dev/null; }",
                "log \"通话守护启动 record=$RECORD\"",
                "while true; do",
                "  NOW=$(date +%s 2>/dev/null)",
                "  [ -z \"$NOW\" ] && NOW=0",
                "  if ! is_hfp; then",
                "    rm -f \"$TRIGGER\"",
                "    if [ $((NOW - HFPSTART)) -ge 5 ]; then",
                "      HFPSTART=$NOW",
                "      rm -f \"$HFPPID\" \"$HFPSTOP\"",
                "      CLASSPATH=\"$APK\" /system/bin/su 2000 -c \"CLASSPATH='$APK' /system/bin/app_process /system/bin --nice-name=mlb_hfp io.github.qinwuse.milinkbridge.app.HfpRelayMain $RECORD\" >> \"$LOG\" 2>&1 &",
                "      log \"通话接力启动 record=$RECORD\"",
                "    fi",
                "  fi",
                "  if [ -f \"$TRIGGER\" ] && is_hfp && [ \"$RECORD\" = \"1\" ]; then",
                "    if ! is_rec; then",
                "      TS=$(date +%Y%m%d_%H%M%S)",
                "      OUT=\"$OUTDIR/iPhoneCall_${TS}.wav\"",
                "      echo \"$OUT\" > \"$CURFILE\"",
                "      rm -f \"$STOPFILE\"",
                "      CLASSPATH=\"$APK\" app_process /system/bin io.github.qinwuse.milinkbridge.app.CallRecorderMain \"$OUT\" \"$STOPFILE\" >> \"$LOG\" 2>&1 &",
                "      echo $! > \"$RECPIDFILE\"",
                "      log \"开始录音 $OUT\"",
                "    fi",
                "  else",
                "    if is_rec; then",
                "      touch \"$STOPFILE\"",
                "      sleep 1",
                "      RP=$(cat \"$RECPIDFILE\" 2>/dev/null)",
                "      if [ -n \"$RP\" ] && kill -0 \"$RP\" 2>/dev/null; then kill \"$RP\" 2>/dev/null; fi",
                "      rm -f \"$RECPIDFILE\" \"$STOPFILE\"",
                "      CUR=$(cat \"$CURFILE\" 2>/dev/null)",
                "      if [ -n \"$CUR\" ] && [ -f \"$CUR\" ]; then",
                "        [ -n \"$APPUID\" ] && chown \"$APPUID:$APPUID\" \"$CUR\" 2>/dev/null",
                "        chmod 600 \"$CUR\" 2>/dev/null",
                "        log \"录音结束 $CUR\"",
                "        am broadcast --include-stopped-packages -a io.github.qinwuse.milinkbridge.action.CALL_RECORDED -n io.github.qinwuse.milinkbridge/.app.CallRecordReceiver --es path \"$CUR\" >/dev/null 2>&1",
                "      fi",
                "      rm -f \"$CURFILE\"",
                "    fi",
                "  fi",
                "  sleep 1",
                "done",
                "");
    }

    private static String enableCallLauncher(String scriptPath) {
        return String.join("\n",
                "if command -v nohup >/dev/null 2>&1; then",
                "  nohup sh '" + scriptPath + "' >/dev/null 2>&1 &",
                "else",
                "  sh '" + scriptPath + "' >/dev/null 2>&1 &",
                "fi",
                "sleep 1",
                "PIDFILE=" + CALL_PID_FILE,
                "if [ -f \"$PIDFILE\" ] && kill -0 \"$(cat \"$PIDFILE\")\" 2>/dev/null; then",
                "  echo " + MARKER_OK,
                "else",
                "  echo " + MARKER_FAIL,
                "fi",
                "");
    }

    private static String disableCallRecorderScript(Context app) {
        String dataDir = app.getApplicationInfo().dataDir;
        return String.join("\n",
                "touch " + CALL_STOP_FILE + " 2>/dev/null",
                "PIDFILE=" + CALL_PID_FILE,
                "RECPIDFILE=" + CALL_CHILD_PID_FILE,
                "STOPFILE=" + CALL_STOP_FILE,
                "CURFILE=" + CALL_CURRENT_FILE,
                "TRIGGER=" + CALL_TRIGGER_FILE,
                "HFPSTOP=" + CALL_HFP_STOP_FILE,
                "HFPPID=" + CALL_HFP_PID_FILE,
                "touch \"$HFPSTOP\" 2>/dev/null",
                "rm -f \"$TRIGGER\" 2>/dev/null",
                "if [ -f \"$PIDFILE\" ]; then",
                "  OLD=$(cat \"$PIDFILE\" 2>/dev/null)",
                "  [ -n \"$OLD\" ] && kill \"$OLD\" 2>/dev/null",
                "  rm -f \"$PIDFILE\"",
                "fi",
                "if [ -f \"$HFPPID\" ]; then",
                "  HP=$(cat \"$HFPPID\" 2>/dev/null)",
                "  [ -n \"$HP\" ] && kill \"$HP\" 2>/dev/null",
                "  rm -f \"$HFPPID\"",
                "fi",
                "pkill -f mlb_hfp 2>/dev/null",
                "settings delete global milinkbridge_call_record_enabled >/dev/null 2>&1",
                "if [ -f \"$RECPIDFILE\" ]; then",
                "  RP=$(cat \"$RECPIDFILE\" 2>/dev/null)",
                "  [ -n \"$RP\" ] && kill -0 \"$RP\" 2>/dev/null && touch \"$STOPFILE\"",
                "  sleep 1",
                "  [ -n \"$RP\" ] && kill -0 \"$RP\" 2>/dev/null && kill \"$RP\" 2>/dev/null",
                "  rm -f \"$RECPIDFILE\" \"$STOPFILE\"",
                "  CUR=$(cat \"$CURFILE\" 2>/dev/null)",
                "  if [ -n \"$CUR\" ] && [ -f \"$CUR\" ]; then",
                "    APPUID=$(stat -c %u " + shQuote(dataDir) + " 2>/dev/null)",
                "    [ -n \"$APPUID\" ] && chown \"$APPUID:$APPUID\" \"$CUR\" 2>/dev/null",
                "    chmod 600 \"$CUR\" 2>/dev/null",
                "    am broadcast --include-stopped-packages -a io.github.qinwuse.milinkbridge.action.CALL_RECORDED -n io.github.qinwuse.milinkbridge/.app.CallRecordReceiver --es path \"$CUR\" >/dev/null 2>&1",
                "  fi",
                "fi",
                "rm -f \"$STOPFILE\" \"$CURFILE\" \"$HFPSTOP\" \"$HFPPID\" \"$TRIGGER\" " + CALL_VERSION_FILE,
                "echo " + MARKER_OK,
                "");
    }

    private static String buildScript(Context app) {
        int iphoneMinutes = intervalMinutesIphone(app);
        int watchMinutes = intervalMinutesWatch(app);
        int iphoneIntervalSeconds = iphoneMinutes == 0 ? 10 : iphoneMinutes * 60;
        int watchIntervalSeconds = watchMinutes == 0 ? 10 : watchMinutes * 60;
        boolean iphoneOn = isEnabled(app);
        boolean watchOn = watchGuardActive(app);
        int tickSeconds;
        if (iphoneOn && watchOn) tickSeconds = Math.min(iphoneIntervalSeconds, watchIntervalSeconds);
        else if (iphoneOn) tickSeconds = iphoneIntervalSeconds;
        else if (watchOn) tickSeconds = watchIntervalSeconds;
        else tickSeconds = 10;
        return String.join("\n",
                "#!/system/bin/sh",
                "# MiLink Bridge link guard",
                "PIDFILE=" + PID_FILE,
                "LOG=" + LOG_FILE,
                "BTFILE=/data/local/tmp/milinkbridge_bt.txt",
                "APK=" + shQuote(app.getApplicationInfo().sourceDir),
                "CALLGRACE=120",
                "INTERVALI=" + iphoneIntervalSeconds,
                "INTERVALW=" + watchIntervalSeconds,
                "TICK_SLEEP=" + tickSeconds,
                "THRESHOLD=3",
                "IPHONE=" + (isEnabled(app) ? 1 : 0),
                "WATCH=" + (watchGuardActive(app) ? 1 : 0),
                "RESTART=" + (restartService(app) ? 1 : 0),
                "BTTOGGLE=" + (toggleBluetooth(app) ? 1 : 0),
                "PAUSECALL=" + (pauseInCall(app) ? 1 : 0),
                "NOTIFYMODEI=" + notifyModeIphone(app),
                "NOTIFYMODE_W=" + notifyModeWatch(app),
                "if [ -f \"$PIDFILE\" ]; then",
                "  OLD=$(cat \"$PIDFILE\" 2>/dev/null)",
                "  if [ -n \"$OLD\" ] && kill -0 \"$OLD\" 2>/dev/null; then exit 0; fi",
                "fi",
                "echo $$ > \"$PIDFILE\"",
                "IMISS=0",
                "WMISS=0",
                "IROUND=0",
                "WROUND=0",
                "INEXT=0",
                "WNEXT=0",
                "INEXTCHECK=0",
                "WNEXTCHECK=0",
                "CALLSTATE=0",
                "LASTCALL=0",
                // -1 = 启动时尚未确认状态；0 = 已连接；1 = 已断开
                "ILOST=-1",
                "WLOST=-1",
                "IFAILDONE=0",
                "WFAILDONE=0",
                "TICK=0",
                "log() { echo \"$(date '+%m-%d %H:%M:%S') $1\" >> \"$LOG\"; }",
                // --receiver-foreground：避免 HyperOS Greezer 在应用被冻结时丢弃普通广播
                "notify() { R=$(am broadcast --receiver-foreground --include-stopped-packages -a io.github.qinwuse.milinkbridge.action.GUARD_NOTIFY -n io.github.qinwuse.milinkbridge/.app.GuardNotifyReceiver --es text \"$1\" 2>&1); if echo \"$R\" | grep -qiE 'Error|Exception|denial'; then log \"通知发送失败: $1 $(echo \\\"$R\\\" | tr '\\n' ' ' | cut -c1-120)\"; else log \"通知已广播: $1\"; fi; }",
                "log \"守护启动 iphone_interval=${INTERVALI}s watch_interval=${INTERVALW}s iphone=$IPHONE watch=$WATCH\"",
                "refresh_bt() { dumpsys bluetooth_manager 2>/dev/null > \"$BTFILE\"; }",
                // GATT dump 在 Android 16 / HyperOS 3 不再列出活跃 Connection，
                // 优先读互联服务内 BluetoothGatt 回调写出的状态文件；旧格式仍保留兜底
                "hook_conn() {",
                "  for HF in /storage/emulated/0/Android/data/com.milink.service/files/milinkbridge_gatt.state /data/user/0/com.milink.service/files/milinkbridge_gatt.state; do",
                "    [ -f \"$HF\" ] || continue",
                "    S=$(cat \"$HF\" 2>/dev/null)",
                "    ST=${S%% *}",
                "    TS=${S#* }",
                "    case \"$ST\" in 1|0) ;; *) continue;; esac",
                "    NOW=$(date +%s 2>/dev/null)",
                "    [ -z \"$NOW\" ] && NOW=0; [ -z \"$TS\" ] && TS=0",
                "    if [ \"$NOW\" -gt 0 ] && [ $((NOW - TS)) -le 180 ]; then echo \"$ST\"; return; fi",
                "  done",
                "  echo \"\"",
                "}",
                "iphone_conn() {",
                "  C=$(awk '/app_if:.*appName: com[.]milink[.]service/ {inm=1; next} /app_if:/ {inm=0} inm && /Connection\\(connId/ {c++} END{print c+0}' \"$BTFILE\" 2>/dev/null)",
                "  [ -z \"$C\" ] && C=0",
                "  if [ \"$C\" -gt 0 ]; then echo \"$C\"; return; fi",
                "  H=$(hook_conn)",
                "  if [ \"$H\" = \"1\" ]; then echo 1; elif [ \"$H\" = \"0\" ]; then echo 0; else echo \"$C\"; fi",
                "}",
                "iphone_mac() { awk '/^  Bonded devices:/ {inb=1; next} inb && /^  [^ ]/ {inb=0} inb && /^    [^ ]+\\(/ {mac=$1; sub(/\\(.*/, \"\", mac); next} inb && /0000111f/ && mac != \"\" {print mac; exit}' \"$BTFILE\" 2>/dev/null; }",
                "call_active() {",
                "  CS=$(dumpsys telephony.registry 2>/dev/null | grep -m1 'mCallState=' | tr -dc '0-9')",
                "  if [ -n \"$CS\" ] && [ \"$CS\" != \"0\" ]; then return 0; fi",
                "  if [ \"$IPHONE\" = \"1\" ]; then",
                "    HFP=$(dumpsys bluetooth_manager 2>/dev/null | sed -n '/Profile: HeadsetClientService/,/^Profile: /p' | awk '/^    mCalls:/ {line=$0; sub(/^    mCalls:[ ]*/, \"\", line); if (length(line)>0) found=1; inCalls=1; next} /^    [A-Za-z]/ {inCalls=0} inCalls && NF {found=1} END{print found+0}')",
                "    if [ -n \"$HFP\" ] && [ \"$HFP\" -gt 0 ]; then return 0; fi",
                "  fi",
                "  return 1",
                "}",
                "wake_ble() {",
                "  MAC=$(iphone_mac)",
                "  case \"$MAC\" in [0-9A-Fa-f][0-9A-Fa-f]:*) ;; *) MAC=\"-\";; esac",
                "  BPID=/data/local/tmp/milinkbridge_ble.pid",
                "  if [ -f \"$BPID\" ]; then BP=$(cat \"$BPID\" 2>/dev/null); if [ -n \"$BP\" ] && kill -0 \"$BP\" 2>/dev/null; then return 0; fi; fi",
                "  CLASSPATH=\"$APK\" /system/bin/su 2000 -c \"CLASSPATH='$APK' /system/bin/app_process /system/bin --nice-name=mlb_ble io.github.qinwuse.milinkbridge.app.BleRelayMain '$MAC' 20000\" >> \"$LOG\" 2>&1 &",
                "  log \"辅助蓝牙回连已启动 mac=$MAC\"",
                "  return 0",
                "}",
                "watch_conn() { grep 'L2CAP_LE' \"$BTFILE\" 2>/dev/null | grep 'STATE_CONNECTED' | grep -vc '00:00:00:00:00:00'; }",
                "recover() {",
                "  T=\"$1\"",
                "  ROUND=\"$2\"",
                "  case \"$ROUND\" in 1) WAIT=600;; 2) WAIT=1200;; 3) WAIT=2400;; *) WAIT=5400;; esac",
                "  cmd deviceidle whitelist +com.milink.service >/dev/null 2>&1",
                "  cmd appops set com.milink.service RUN_IN_BACKGROUND allow >/dev/null 2>&1",
                "  cmd appops set com.milink.service RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1",
                "  am set-standby-bucket com.milink.service active >/dev/null 2>&1",
                "  if [ \"$T\" = \"iPhone\" ] && [ \"$RESTART\" = \"1\" ]; then",
                "    log \"阶段1 唤醒iPhone蓝牙辅助连接 ($T)\"",
                "    wake_ble",
                "    sleep 5",
                "    refresh_bt",
                "    ICONN_R=$(iphone_conn); [ -z \"$ICONN_R\" ] && ICONN_R=0",
                "    if [ \"$ICONN_R\" -gt 0 ]; then",
                "      log \"$T辅助回连成功\"",
                "      echo 0",
                "      return",
                "    fi",
                "  fi",
                "  if [ \"$RESTART\" = \"1\" ]; then",
                "    log \"阶段2 重启互联服务 ($T)\"",
                "    am force-stop com.milink.service >/dev/null 2>&1",
                "    sleep 2",
                "    monkey -p com.milink.service -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1",
                "    am start -a android.intent.action.MAIN -p com.milink.service >/dev/null 2>&1",
                "    if [ \"$T\" = \"iPhone\" ]; then wake_ble; fi",
                "  fi",
                "  if [ \"$BTTOGGLE\" = \"1\" ]; then",
                "    log \"阶段3 关开蓝牙 ($T)\"",
                "    svc bluetooth disable >/dev/null 2>&1",
                "    sleep 4",
                "    svc bluetooth enable >/dev/null 2>&1",
                "  fi",
                "  log \"$T第 $ROUND 轮结束，$((WAIT/60)) 分钟后允许再试\"",
                "  echo \"$WAIT\"",
                "}",
                "while true; do",
                "  NOW=$(date +%s)",
                "  if [ \"$PAUSECALL\" = \"1\" ]; then",
                "    if call_active; then",
                "      LASTCALL=$NOW",
                "      if [ \"$CALLSTATE\" != \"1\" ]; then CALLSTATE=1; log \"检测到通话中，暂缓连接检测与恢复\"; fi",
                "      sleep \"$TICK_SLEEP\"; continue",
                "    fi",
                "    if [ \"$CALLSTATE\" = \"1\" ]; then CALLSTATE=0; log \"通话结束，${CALLGRACE}秒后恢复连接检测\"; fi",
                "    if [ \"$LASTCALL\" != \"0\" ] && [ $((NOW - LASTCALL)) -lt \"$CALLGRACE\" ]; then sleep \"$TICK_SLEEP\"; continue; fi",
                "  fi",
                "  if [ \"$IPHONE\" = \"1\" ] || [ \"$WATCH\" = \"1\" ]; then",
                "    BON=$(settings get global bluetooth_on 2>/dev/null)",
                "    if [ \"$BON\" != \"1\" ]; then svc bluetooth enable >/dev/null 2>&1; sleep 3; fi",
                "  fi",
                "  INEED=0; WNEED=0",
                "  if [ \"$IPHONE\" = \"1\" ] && [ \"$NOW\" -ge \"$INEXTCHECK\" ]; then INEED=1; INEXTCHECK=$((NOW+INTERVALI)); fi",
                "  if [ \"$WATCH\" = \"1\" ] && [ \"$NOW\" -ge \"$WNEXTCHECK\" ]; then WNEED=1; WNEXTCHECK=$((NOW+INTERVALW)); fi",
                "  if [ \"$INEED\" = \"1\" ] || [ \"$WNEED\" = \"1\" ]; then refresh_bt; fi",
                "  TICK=$((TICK+1))",
                "  if [ $((TICK % 30)) -eq 0 ]; then log \"守护运行中 已检查 $TICK 次\"; fi",
                // 只看互联服务自己的 GATT 连接，避免把耳机、电脑等设备的连接算成「链路正常」
                "  if [ \"$IPHONE\" = \"1\" ] && [ \"$INEED\" = \"1\" ]; then",
                "    ICONN=$(iphone_conn); [ -z \"$ICONN\" ] && ICONN=0",
                "    if [ \"$ICONN\" -gt 0 ]; then",
                "      PREV=\"$ILOST\"",
                "      if [ \"$PREV\" = \"1\" ] || [ \"$IMISS\" -gt 0 ] || [ \"$IROUND\" -gt 0 ]; then",
                "        log \"iPhone链路已恢复\"",
                "        if [ \"$PREV\" = \"1\" ] && [ $((NOTIFYMODEI / 2)) -eq 1 ]; then notify \"iPhone连接已恢复\"; fi",
                "      elif [ \"$PREV\" = \"-1\" ]; then",
                "        log \"iPhone当前已连接\"",
                "      fi",
                "      IMISS=0; ILOST=0; IROUND=0; IFAILDONE=0; INEXT=0",
                "    else",
                "      IMISS=$((IMISS+1))",
                "      if [ \"$IMISS\" = \"1\" ]; then log \"未检测到 iPhone 连接\"; fi",
                "      if [ \"$ILOST\" = \"0\" ] && [ \"$IMISS\" = \"1\" ]; then",
                "        ILOST=1",
                "        log \"iPhone连接已断开\"",
                "        if [ $((NOTIFYMODEI % 2)) -eq 1 ]; then notify \"iPhone连接已断开\"; fi",
                "      elif [ \"$ILOST\" = \"-1\" ] && [ \"$IMISS\" = \"1\" ]; then",
                "        ILOST=1",
                "        log \"iPhone当前未连接\"",
                "      fi",
                "      if [ \"$IMISS\" -ge \"$THRESHOLD\" ] && [ \"$NOW\" -ge \"$INEXT\" ]; then",
                "        IROUND=$((IROUND+1))",
                "        log \"开始恢复 iPhone 第 $IROUND 轮\"",
                "        WAIT=$(recover \"iPhone\" \"$IROUND\")",
                "        sleep 8",
                "        refresh_bt",
                "        ICONN2=$(iphone_conn); [ -z \"$ICONN2\" ] && ICONN2=0",
                "        if [ \"$ICONN2\" -gt 0 ]; then",
                "          log \"iPhone恢复成功\"",
                "          IMISS=0; ILOST=0; IROUND=0; IFAILDONE=0; INEXT=0",
                "          if [ $((NOTIFYMODEI / 2)) -eq 1 ]; then notify \"iPhone连接已恢复\"; fi",
                "        else",
                "          log \"iPhone自动恢复失败，仍处于断开状态\"",
                "          IMISS=0",
                "          INEXT=$((NOW+WAIT))",
                "        fi",
                "      fi",
                "    fi",
                "  fi",
                // Apple Watch 走 L2CAP_LE，而非 GATT Connection，需单独检测
                "  if [ \"$WATCH\" = \"1\" ] && [ \"$WNEED\" = \"1\" ]; then",
                "    WCONN=$(watch_conn); [ -z \"$WCONN\" ] && WCONN=0",
                "    if [ \"$WCONN\" -gt 0 ]; then",
                "      WPREV=\"$WLOST\"",
                "      if [ \"$WPREV\" = \"1\" ] || [ \"$WMISS\" -gt 0 ] || [ \"$WROUND\" -gt 0 ]; then",
                "        log \"Apple Watch链路已恢复\"",
                "        if [ \"$WPREV\" = \"1\" ] && [ $((NOTIFYMODE_W / 2)) -eq 1 ]; then notify \"Apple Watch连接已恢复\"; fi",
                "      elif [ \"$WPREV\" = \"-1\" ]; then",
                "        log \"Apple Watch当前已连接\"",
                "      fi",
                "      WMISS=0; WLOST=0; WROUND=0; WFAILDONE=0; WNEXT=0",
                "    else",
                "      WMISS=$((WMISS+1))",
                "      if [ \"$WMISS\" = \"1\" ]; then log \"未检测到Apple Watch连接\"; fi",
                "      if [ \"$WLOST\" = \"0\" ] && [ \"$WMISS\" = \"1\" ]; then",
                "        WLOST=1",
                "        log \"Apple Watch连接已断开\"",
                "        if [ $((NOTIFYMODE_W % 2)) -eq 1 ]; then notify \"Apple Watch连接已断开\"; fi",
                "      elif [ \"$WLOST\" = \"-1\" ] && [ \"$WMISS\" = \"1\" ]; then",
                "        WLOST=1",
                "        log \"Apple Watch当前未连接\"",
                "      fi",
                "      if [ \"$WMISS\" -ge \"$THRESHOLD\" ] && [ \"$NOW\" -ge \"$WNEXT\" ]; then",
                "        WROUND=$((WROUND+1))",
                "        log \"开始恢复Apple Watch第 $WROUND 轮\"",
                "        WAIT=$(recover \"Apple Watch\" \"$WROUND\")",
                "        sleep 8",
                "        refresh_bt",
                "        WCONN2=$(watch_conn); [ -z \"$WCONN2\" ] && WCONN2=0",
                "        if [ \"$WCONN2\" -gt 0 ]; then",
                "          log \"Apple Watch恢复成功\"",
                "          WMISS=0; WLOST=0; WROUND=0; WFAILDONE=0; WNEXT=0",
                "          if [ $((NOTIFYMODE_W / 2)) -eq 1 ]; then notify \"Apple Watch连接已恢复\"; fi",
                "        else",
                "          log \"Apple Watch自动恢复失败，仍处于断开状态\"",
                "          WMISS=0",
                "          WNEXT=$((NOW+WAIT))",
                "        fi",
                "      fi",
                "    fi",
                "  fi",
                "  sleep \"$TICK_SLEEP\"",
                "done",
                "");
    }

    private static String enableLauncher(String scriptPath) {
        return String.join("\n",
                "if command -v nohup >/dev/null 2>&1; then",
                "  nohup sh '" + scriptPath + "' >/dev/null 2>&1 &",
                "else",
                "  sh '" + scriptPath + "' >/dev/null 2>&1 &",
                "fi",
                "sleep 1",
                "PIDFILE=" + PID_FILE,
                "if [ -f \"$PIDFILE\" ] && kill -0 \"$(cat \"$PIDFILE\")\" 2>/dev/null; then",
                "  echo " + MARKER_OK,
                "else",
                "  echo " + MARKER_FAIL,
                "fi",
                "");
    }

    private static String disableScript() {
        return String.join("\n",
                "PIDFILE=" + PID_FILE,
                "if [ -f \"$PIDFILE\" ]; then",
                "  OLD=$(cat \"$PIDFILE\" 2>/dev/null)",
                "  [ -n \"$OLD\" ] && kill \"$OLD\" 2>/dev/null",
                "  rm -f \"$PIDFILE\"",
                "fi",
                "echo " + MARKER_OK,
                "");
    }

    static String runSu(String script) {
        for (String su : SU_BINARIES) {
            Process process = null;
            try {
                ProcessBuilder builder = new ProcessBuilder(su, "-c", "sh");
                builder.redirectErrorStream(true);
                process = builder.start();
                try (OutputStream stdin = process.getOutputStream()) {
                    stdin.write(script.getBytes(StandardCharsets.UTF_8));
                    stdin.flush();
                }
                boolean finished = process.waitFor(45, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroy();
                    return "TIMEOUT";
                }
                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (output.length() > 0) output.append('\n');
                        output.append(line);
                    }
                }
                int code = process.exitValue();
                String text = output.toString();
                if (code == 0 || text.contains(MARKER_OK) || text.contains(MARKER_FAIL)) {
                    return text;
                }
                Log.w(TAG, "[guard] " + su + " exit=" + code + " out=" + text);
            } catch (IOException missing) {
                Log.d(TAG, "[guard] su candidate failed: " + su);
            } catch (Throwable error) {
                Log.w(TAG, "[guard] su candidate error: " + su + " " + error);
            } finally {
                if (process != null) process.destroy();
            }
        }
        return "NO_SU";
    }
}