package io.github.qinwuse.milinkbridge.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.qinwuse.milinkbridge.R;
import io.github.qinwuse.milinkbridge.data.BridgeContract;

/**
 * 连接状态常驻通知：以前台服务在通知栏持续显示 iPhone 与 Apple Watch 的当前连接状态。
 * 连接状态通过 root 读取 dumpsys bluetooth_manager（与连接守护同一套判断逻辑），
 * 无 root 时 iPhone 回退到模块心跳 + 最近设备名，Apple Watch 显示状态未知。
 */
public class StatusNotificationService extends Service {
    private static final String TAG = "MiLinkBridgeStatus";
    public static final String PREFS = "milinkbridge_ui";
    public static final String KEY_ENABLED = "status_notification_enabled";
    public static final String KEY_TITLE = "status_notification_title";
    public static final String KEY_NAME_IPHONE = "status_notification_name_iphone";
    public static final String KEY_NAME_WATCH = "status_notification_name_watch";
    public static final String DEFAULT_TITLE = "MiLink Bridge";
    private static final String ACTION_REFRESH = "io.github.qinwuse.milinkbridge.action.REFRESH_STATUS_NOTIFICATION";
    private static final String CHANNEL_ID = "milinkbridge_conn_status";
    private static final int NOTIF_ID = 0x4d4c; // "ML"
    private static final long POLL_MS = 15_000L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MB-StatusNotif");
        t.setDaemon(true);
        return t;
    });
    private volatile boolean running = false;
    private NotificationManager notificationManager;
    private String cachedWatchModel;
    private int pollCount;
    private StatusSnapshot lastSnapshot = new StatusSnapshot(false, "正在读取连接状态…", false,
            false, "正在读取连接状态…", "正在读取连接状态…");

    public static boolean isEnabled(Context context) {
        SharedPreferences p = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return p.getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        SharedPreferences p = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    private static String cleanText(String value, int maxLength) {
        if (value == null) return "";
        String cleaned = value.replace('\n', ' ').replace('\r', ' ').trim();
        if (cleaned.length() > maxLength) cleaned = cleaned.substring(0, maxLength).trim();
        return cleaned;
    }

    private static String readPref(Context context, String key) {
        SharedPreferences p = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return cleanText(p.getString(key, ""), 24);
    }

    public static String getTitle(Context context) {
        String value = readPref(context, KEY_TITLE);
        return value.isEmpty() ? DEFAULT_TITLE : value;
    }

    public static void setTitle(Context context, String value) {
        SharedPreferences p = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY_TITLE, cleanText(value, 24)).apply();
    }

    /** 留空表示跟随实际设备名称。 */
    public static String getNameIphone(Context context) {
        return readPref(context, KEY_NAME_IPHONE);
    }

    public static void setNameIphone(Context context, String value) {
        SharedPreferences p = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY_NAME_IPHONE, cleanText(value, 24)).apply();
    }

    /** 留空表示跟随实际设备型号。 */
    public static String getNameWatch(Context context) {
        return readPref(context, KEY_NAME_WATCH);
    }

    public static void setNameWatch(Context context, String value) {
        SharedPreferences p = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY_NAME_WATCH, cleanText(value, 24)).apply();
    }

    /** 请求常驻通知立即用最新标题/设备名称刷新。 */
    public static void requestRefresh(Context context) {
        try {
            Intent intent = new Intent(context.getApplicationContext(), StatusNotificationService.class)
                    .setAction(ACTION_REFRESH);
            context.getApplicationContext().startService(intent);
        } catch (Throwable error) {
            Log.w(TAG, "refresh failed: " + error);
        }
    }

    public static void start(Context context) {
        try {
            Intent intent = new Intent(context.getApplicationContext(), StatusNotificationService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                context.getApplicationContext().startForegroundService(intent);
            } else {
                context.getApplicationContext().startService(intent);
            }
        } catch (Throwable error) {
            Log.w(TAG, "start failed: " + error);
        }
    }

    public static void stop(Context context) {
        try {
            context.getApplicationContext().stopService(
                    new Intent(context.getApplicationContext(), StatusNotificationService.class));
        } catch (Throwable error) {
            Log.w(TAG, "stop failed: " + error);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        createChannel();
        // 必须在 onCreate/onStartCommand 内尽快进入前台，先显示占位内容
        if (!showForeground(lastSnapshot)) {
            running = false;
            stopSelf();
            return;
        }
        Log.i(TAG, "service created");
        mainHandler.postDelayed(pollRunnable, 300);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running) return START_NOT_STICKY;
        // 每次收到启动/刷新请求都重新声明前台状态，避免系统回收前台标记后常驻通知消失
        if (!showForeground(lastSnapshot)) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            mainHandler.removeCallbacks(pollRunnable);
            mainHandler.post(pollRunnable);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        mainHandler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ignored) {
        }
        Log.i(TAG, "service destroyed");
        super.onDestroy();
    }

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            worker.execute(() -> {
                if (!running) return;
                final StatusSnapshot snapshot = readSnapshot();
                mainHandler.post(() -> {
                    if (!running) return;
                    lastSnapshot = snapshot;
                    // 通过 startForeground 刷新同一个通知 ID，确保前台服务标记与常驻通知保持有效
                    if (!showForeground(snapshot)) {
                        running = false;
                        stopSelf();
                        return;
                    }
                    if (running) mainHandler.postDelayed(pollRunnable, POLL_MS);
                });
            });
        }
    };

    private boolean showForeground(StatusSnapshot snapshot) {
        try {
            Notification notification = buildNotification(snapshot, true);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, notification);
            }
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "startForeground failed: " + error, error);
            return false;
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26 || notificationManager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "连接状态", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("常驻显示设备连接状态");
        channel.setShowBadge(false);
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        notificationManager.createNotificationChannel(channel);
    }

    private Notification buildNotification(StatusSnapshot s, boolean foregroundMask) {
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(R.drawable.ic_stat_conn)
                .setContentTitle(getTitle(this))
                .setContentText(s.summary)
                .setStyle(new Notification.BigTextStyle()
                        .bigText(s.summary))
                .setSubText("连接状态")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setAutoCancel(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setColor(Color.parseColor("#3D7BFF"))
                .setContentIntent(contentIntent)
                .build();
    }

    private static final class StatusSnapshot {
        final boolean iphoneConnected;
        final String iphoneLine;
        final boolean rootOk;
        final boolean watchConnected;
        final String watchLine;
        final String summary;

        StatusSnapshot(boolean iphoneConnected, String iphoneLine, boolean rootOk,
                       boolean watchConnected, String watchLine, String summary) {
            this.iphoneConnected = iphoneConnected;
            this.iphoneLine = iphoneLine;
            this.rootOk = rootOk;
            this.watchConnected = watchConnected;
            this.watchLine = watchLine;
            this.summary = summary;
        }
    }

    private StatusSnapshot readSnapshot() {
        String lastDevice = "";
        boolean moduleActive = false;
        try (Cursor cursor = getContentResolver().query(BridgeContract.URI_STATUS, null, null, null, null)) {
            long heartbeat = -1L;
            if (cursor != null) {
                int k = cursor.getColumnIndex(BridgeContract.COL_KEY);
                int v = cursor.getColumnIndex(BridgeContract.COL_VALUE);
                if (k >= 0 && v >= 0) {
                    while (cursor.moveToNext()) {
                        String key = cursor.getString(k);
                        String value = cursor.getString(v);
                        if (BridgeContract.STATUS_LAST_DEVICE.equals(key)) {
                            lastDevice = value == null ? "" : value;
                        } else if (BridgeContract.STATUS_HEARTBEAT.equals(key)) {
                            try {
                                heartbeat = Long.parseLong(value == null ? "" : value.trim());
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            }
            moduleActive = heartbeat >= 0
                    && System.currentTimeMillis() - heartbeat <= BridgeContract.HEARTBEAT_FRESH_MS;
        } catch (Throwable error) {
            Log.w(TAG, "status query failed: " + error);
        }

        boolean[] conn = LinkGuard.queryConnectionStateStable(this);
        boolean rootOk = conn != null || lastSnapshot.rootOk;
        boolean iphoneConn;
        boolean watchConn = false;
        if (conn != null) {
            iphoneConn = conn[0];
            watchConn = conn[1];
        } else if (lastSnapshot.rootOk) {
            // 临时 root 查询失败时沿用上一次确认状态，避免通知栏闪成「状态未知 / 未连接」
            iphoneConn = lastSnapshot.iphoneConnected;
            watchConn = lastSnapshot.watchConnected;
        } else {
            iphoneConn = moduleActive && !lastDevice.isEmpty();
        }
        if (conn != null && (conn[0] != lastSnapshot.iphoneConnected
                || conn[1] != lastSnapshot.watchConnected)) {
            Log.i(TAG, "connection state iphone=" + conn[0] + " watch=" + conn[1]);
        }

        String customIphone = getNameIphone(this);
        String iphoneLine;
        String iphoneShort;
        if (iphoneConn) {
            String shown = customIphone.isEmpty()
                    ? (lastDevice.isEmpty() ? "iPhone" : lastDevice)
                    : customIphone;
            iphoneLine = shown + "：正在同步通知";
            iphoneShort = shown + " 已连接";
        } else {
            String shown = customIphone.isEmpty() ? "iPhone" : customIphone;
            iphoneLine = shown + "：未连接";
            iphoneShort = shown + " 未连接";
        }

        String watchLine = "";
        String summary;
        if (LinkGuard.watchFeatureEnabled(this)) {
            String watchShort;
            String customWatch = getNameWatch(this);
            String watchModel = resolveWatchModel(rootOk);
            String watchLabel = compactWatchLabel(watchModel);
            String watchBase = customWatch.isEmpty() ? watchLabel : customWatch;
            if (!rootOk) {
                watchLine = watchBase + "：状态未知";
                watchShort = fitWatchStatus(watchBase, "状态未知");
            } else if (watchConn) {
                watchLine = watchBase + "：已连接";
                watchShort = fitWatchStatus(watchBase, "已连接");
            } else {
                watchLine = watchBase + "：未连接";
                watchShort = fitWatchStatus(watchBase, "未连接");
            }
            // 手机和手表分成两行显示，手表使用完整型号名，避免与手机用点拼接后自动折行
            summary = iphoneShort + "\n" + watchShort;
        } else {
            // 关闭 Apple Watch 功能后，通知栏只显示 iPhone 状态
            summary = iphoneShort;
        }
        return new StatusSnapshot(iphoneConn, iphoneLine, rootOk, watchConn, watchLine, summary);
    }

    /**
     * 通知卡片一行能容纳的宽度有限，把型号里的 (GPS+Cellular) / (GPS) 转成更紧凑的中文写法，
     * 这样完整型号和连接状态可以在同一行内显示，不会被系统省略号截断。
     */
    private static String compactWatchLabel(String model) {
        if (model == null || model.trim().isEmpty()) return "Apple Watch";
        String label = model.trim()
                .replace("（", "(").replace("）", ")")
                .replaceAll("\\s*\\(GPS\\s*\\+\\s*Cellular\\)", " 蜂窝版")
                .replaceAll("\\s*\\(GPS\\s*\\+\\s*LTE\\)", " 蜂窝版")
                .replaceAll("\\s*\\(Cellular\\)", " 蜂窝版")
                .replaceAll("\\s*\\(GPS\\)", " GPS版");
        return label.trim();
    }

    /**
     * 型号 + 状态过长时（例如 Apple Watch Series 10 46mm 蜂窝版已连接），省略 Apple Watch
     * 品牌前缀但保留 Series/SE/Ultra、尺寸与蜂窝版等完整型号信息，保证整行不被截断。
     */
    private static String joinWatchStatus(String label, String status) {
        if (label == null || label.isEmpty()) return status;
        char last = label.charAt(label.length() - 1);
        if (last < 0x2E80 && last != ' ') return label + " " + status;
        return label + status;
    }

    private static String fitWatchStatus(String label, String status) {
        String full = joinWatchStatus(label, status);
        if (visualUnits(full) <= 18.5f) return full;
        // 保留 Apple Watch 品牌，Series 10 这类较长型号用官方常用缩写 S10
        String compactSeries = label.replace("Apple Watch Series ", "Apple Watch S");
        if (!compactSeries.equals(label)) {
            String shortenedSeries = joinWatchStatus(compactSeries, status);
            if (visualUnits(shortenedSeries) <= 18.5f) return shortenedSeries;
        }
        String prefix = "Apple Watch ";
        if (label.startsWith(prefix)) {
            String shortened = joinWatchStatus(label.substring(prefix.length()).trim(), status);
            if (visualUnits(shortened) <= 18.5f) return shortened;
        }
        return full;
    }

    private static float visualUnits(String text) {
        float units = 0f;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c > 0x2E80) units += 1f;
            else if (c == ' ') units += 0.33f;
            else units += 0.58f;
        }
        return units;
    }

    private String resolveWatchModel(boolean rootOk) {
        if (!rootOk) return cachedWatchModel;
        pollCount++;
        // 型号基本固定，不必每 15 秒都调用 root 读取；首次读取后每 5 分钟刷新一次
        if (cachedWatchModel == null || pollCount % 20 == 0) {
            String model = LinkGuard.queryWatchModel();
            if (model != null && !model.trim().isEmpty()) {
                cachedWatchModel = model.trim();
            }
        }
        return cachedWatchModel;
    }
}