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
        showForeground(new StatusSnapshot(false, "正在读取连接状态…", true,
                "Apple Watch：正在读取连接状态…", "正在读取连接状态…"));
        mainHandler.postDelayed(pollRunnable, 300);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        mainHandler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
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
                    try {
                        if (notificationManager != null) {
                            notificationManager.notify(NOTIF_ID, buildNotification(snapshot, false));
                        }
                    } catch (Throwable error) {
                        Log.w(TAG, "notify failed: " + error);
                    }
                    if (running) mainHandler.postDelayed(pollRunnable, POLL_MS);
                });
            });
        }
    };

    private void showForeground(StatusSnapshot snapshot) {
        Notification notification = buildNotification(snapshot, true);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notification);
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26 || notificationManager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "连接状态", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("常驻显示 iPhone 与 Apple Watch 的连接状态");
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
                .setContentTitle("MiLink Bridge")
                .setContentText(s.summary)
                .setStyle(new Notification.BigTextStyle()
                        .bigText(s.iphoneLine + "\n" + s.watchLine))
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
        final String watchLine;
        final String summary;

        StatusSnapshot(boolean iphoneConnected, String iphoneLine, boolean rootOk,
                       String watchLine, String summary) {
            this.iphoneConnected = iphoneConnected;
            this.iphoneLine = iphoneLine;
            this.rootOk = rootOk;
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

        boolean[] conn = LinkGuard.queryConnectionState();
        boolean rootOk = conn != null;
        boolean iphoneConn;
        boolean watchConn = false;
        if (rootOk) {
            iphoneConn = conn[0];
            watchConn = conn[1];
        } else {
            iphoneConn = moduleActive && !lastDevice.isEmpty();
        }

        String iphoneLine;
        String iphoneShort;
        if (iphoneConn) {
            if (!lastDevice.isEmpty()) {
                iphoneLine = lastDevice + "：正在同步通知";
                iphoneShort = lastDevice + " 已连接";
            } else {
                iphoneLine = "iPhone：已连接";
                iphoneShort = "iPhone 已连接";
            }
        } else {
            iphoneLine = "iPhone：未连接";
            iphoneShort = "iPhone 未连接";
        }

        String watchLine;
        String watchShort;
        if (!rootOk) {
            watchLine = "Apple Watch：状态未知";
            watchShort = "Apple Watch 状态未知";
        } else if (watchConn) {
            watchLine = "Apple Watch：已连接";
            watchShort = "Apple Watch 已连接";
        } else {
            watchLine = "Apple Watch：未连接";
            watchShort = "Apple Watch 未连接";
        }
        String summary = iphoneShort + " · " + watchShort;
        return new StatusSnapshot(iphoneConn, iphoneLine, rootOk, watchLine, summary);
    }
}