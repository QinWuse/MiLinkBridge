package io.github.qinwuse.milinkbridge.xposed;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lets the MiLinkBridge app ask the running MiLink process to present a
 * synthetic incoming "iPhone" notification. MiLink's incoming ANCS path
 * (iPhone -> Xiaomi) is one-way and iOS offers no counterpart for pushing
 * Xiaomi notifications to an iPhone, so instead of a real round trip we call
 * MiLink's own NotificationPresenter with a NotificationData whose source
 * device looks like an iPhone. The result is a genuine MiLink notification
 * (same channel, layout, title suffix and "from" label) without touching
 * the iPhone.
 */
final class TestNotifyInjector {
    static final String ACTION =
            "io.github.qinwuse.milinkbridge.action.SIMULATE_IPHONE_NOTIFICATION";

    private static final String TAG = "MiLinkBridge";
    private static final String PRESENTER =
            "com.xiaomi.dist.notification.handler.NotificationPresenter";
    private static final String DATA =
            "com.xiaomi.dist.notification.handler.data.NotificationData";
    private static final String DATA_BUILDER =
            "com.xiaomi.dist.notification.handler.data.NotificationData$Builder";
    private static final String SOURCE_DEVICE =
            "com.xiaomi.dist.notification.handler.data.SourceDeviceInfo";

    private static BroadcastReceiver receiver;

    private TestNotifyInjector() {
    }

    static void scheduleInstall(ClassLoader classLoader) {
        Handler main = new Handler(Looper.getMainLooper());
        attempt(main, classLoader, 0);
    }

    private static void attempt(Handler main, ClassLoader classLoader, int tries) {
        Context context = currentApplication();
        if (context == null) {
            if (tries < 20) {
                main.postDelayed(() -> attempt(main, classLoader, tries + 1), 500L);
            }
            return;
        }
        install(context, classLoader);
    }

    private static void install(Context context, final ClassLoader classLoader) {
        if (receiver != null) return;
        BroadcastReceiver created = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (intent == null || !ACTION.equals(intent.getAction())) return;
                String appId = value(intent.getStringExtra("app_id"), "io.github.qinwuse.milinkbridge");
                String title = value(intent.getStringExtra("title"), "测试消息");
                String message = value(intent.getStringExtra("message"),
                        "这是一条模拟的iPhone通知，用来预览通知样式和标题竖线后的设备名称。");
                String device = value(intent.getStringExtra("device_name"), "iPhone 17 Pro Max");
                try {
                    present(ctx.getApplicationContext(), classLoader, appId, title, message, device);
                    Log.i(TAG, "[sim-test] simulated iPhone notification shown app=" + appId
                            + " device=" + device);
                } catch (Throwable error) {
                    Log.e(TAG, "[sim-test] failed to show simulated notification", error);
                }
            }
        };
        IntentFilter filter = new IntentFilter(ACTION);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(created, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(created, filter);
            }
            receiver = created;
            Log.i(TAG, "[sim-test] receiver registered");
        } catch (Throwable error) {
            Log.e(TAG, "[sim-test] register failed", error);
        }
    }

    private static void present(Context context, ClassLoader cl, String appId, String title,
                                String message, String deviceName) throws Exception {
        Class<?> presenterClass = cl.loadClass(PRESENTER);
        Object presenter = presenterClass.getConstructor(Context.class).newInstance(context);

        Class<?> sourceClass = cl.loadClass(SOURCE_DEVICE);
        Object source = sourceClass
                .getConstructor(String.class, String.class, String.class, int.class)
                .newInstance("milink-bridge-sim-iphone", deviceName, null, 11);

        Class<?> builderClass = cl.loadClass(DATA_BUILDER);
        Object builder = builderClass.getConstructor().newInstance();
        invoke(builderClass, builder, "setAppIdentifier", new Class<?>[]{String.class}, appId);
        invoke(builderClass, builder, "setDeviceInfo", new Class<?>[]{sourceClass}, source);
        invoke(builderClass, builder, "setTitle", new Class<?>[]{String.class}, title);
        invoke(builderClass, builder, "setMessage", new Class<?>[]{String.class}, message);
        String date = new SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.getDefault())
                .format(new Date());
        invoke(builderClass, builder, "setDate", new Class<?>[]{String.class}, date);
        invoke(builderClass, builder, "setNotificationUid", new Class<?>[]{int.class}, 8801);
        Object data = builderClass.getMethod("build").invoke(builder);

        Class<?> dataClass = cl.loadClass(DATA);
        presenterClass.getMethod("handleNotification", dataClass).invoke(presenter, data);
    }

    private static void invoke(Class<?> type, Object target, String name,
                               Class<?>[] params, Object value) throws Exception {
        Method method = type.getMethod(name, params);
        method.invoke(target, value);
    }

    private static String value(String input, String fallback) {
        return input == null || input.isEmpty() ? fallback : input;
    }

    private static Context currentApplication() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method current = activityThread.getMethod("currentApplication");
            Object app = current.invoke(null);
            return app instanceof Context ? (Context) app : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}