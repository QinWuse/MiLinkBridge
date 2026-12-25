package io.github.qinwuse.milinkbridge.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;

import io.github.qinwuse.milinkbridge.R;

/**
 * 连接守护通知接收器：连接守护脚本通过 am broadcast 触发本接收器，
 * 由应用进程使用自己的通知渠道发出连接状态改变通知，避免 root shell 直接 post 通知被系统忽略。
 */
public class GuardNotifyReceiver extends BroadcastReceiver {
    public static final String ACTION_GUARD_NOTIFY =
            "io.github.qinwuse.milinkbridge.action.GUARD_NOTIFY";
    public static final String EXTRA_TEXT = "text";
    private static final String CHANNEL_ID = "milinkbridge_guard_notify";
    private static final int NOTIF_ID = 0x4d4d;
    private static final String TAG = "MiLinkBridge";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!ACTION_GUARD_NOTIFY.equals(intent.getAction())) return;
        String text = intent.getStringExtra(EXTRA_TEXT);
        Log.i(TAG, "[guard-notify] received text=" + text);
        post(context, text);
    }

    public static void post(Context context, String text) {
        if (context == null || TextUtils.isEmpty(text)) return;
        Context app = context.getApplicationContext();
        try {
            NotificationManager manager =
                    (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) {
                Log.w(TAG, "[guard-notify] NotificationManager unavailable");
                return;
            }
            boolean notificationsEnabled = true;
            if (Build.VERSION.SDK_INT >= 24) {
                notificationsEnabled = manager.areNotificationsEnabled();
            }
            Log.i(TAG, "[guard-notify] post text=" + text
                    + " notificationsEnabled=" + notificationsEnabled);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "连接状态改变通知", NotificationManager.IMPORTANCE_HIGH);
                channel.setDescription("连接守护在断开或恢复时发出的通知");
                channel.enableVibration(true);
                manager.createNotificationChannel(channel);
            }
            Intent launch = new Intent(app, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent contentIntent = PendingIntent.getActivity(
                    app, 1, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(app, CHANNEL_ID)
                    : new Notification.Builder(app);
            builder.setSmallIcon(R.drawable.ic_stat_conn)
                    .setContentTitle("MiLink Bridge")
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setColor(Color.parseColor("#3D7BFF"))
                    .setContentIntent(contentIntent);
            manager.notify(NOTIF_ID, builder.build());
        } catch (Throwable error) {
            Log.w(TAG, "[guard-notify] post failed: " + error, error);
        }
    }
}