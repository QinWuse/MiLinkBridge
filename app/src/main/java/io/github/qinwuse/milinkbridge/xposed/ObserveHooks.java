package io.github.qinwuse.milinkbridge.xposed;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PowerManager;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import io.github.qinwuse.milinkbridge.data.BridgeContract;
import io.github.qinwuse.milinkbridge.icon.IconStore;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * P0 observation hooks. Nothing is modified: each interceptor calls
 * {@code chain.proceed()} and logs arguments plus the original result.
 *
 * <p>Targets (all verified against com.milink.service 18.2.5.0):
 * <ul>
 *   <li>OUT direction (Xiaomi -&gt; iPhone), process com.milink.crossdeviceservice:
 *       {@code com.xiaomi.dist.notification.listener.handle.NotificationHandler}
 *       <ul>
 *         <li>{@code handleNotificationTrans(StatusBarNotification)}</li>
 *         <li>{@code isNotificationValid(StatusBarNotification)}</li>
 *         <li>{@code isDeviceSupported(StatusBarNotification, DeviceSubInfo)}</li>
 *       </ul>
 *   </li>
 *   <li>IN direction (iPhone -&gt; Xiaomi, ANCS):
 *       {@code com.xiaomi.dist.xntc.core.handler.NotificationHandler}
 *       <ul>
 *         <li>{@code onReceiveData(DeviceInfo, int, byte[])}</li>
 *         <li>{@code isValidNotification(AncsNotificationSource)}</li>
 *         <li>{@code isAppSubscribed(String, String)}</li>
 *       </ul>
 *   </li>
 * </ul>
 */
final class ObserveHooks {
    static final int OUT_HOOK_COUNT = 3;
    static final int IN_HOOK_COUNT = 9;
    static final String TAG = "MiLinkBridge";
    static volatile String lastInstallDetail = "";

    private static final String OUT_HANDLER =
            "com.xiaomi.dist.notification.listener.handle.NotificationHandler";
    private static final String IN_HANDLER =
            "com.xiaomi.dist.xntc.core.handler.NotificationHandler";
    private static final String SBN = "android.service.notification.StatusBarNotification";
    private static final String DEVICE_SUB_INFO =
            "com.xiaomi.dist.notification.common.data.DeviceSubInfo";
    private static final String DEVICE_INFO = "com.xiaomi.dist.pairservice.common.DeviceInfo";
    private static final String ANCS_SOURCE =
            "com.xiaomi.dist.xntc.core.data.AncsNotificationSource";
    private static final String IN_PRESENTER =
            "com.xiaomi.dist.notification.handler.NotificationPresenter";
    private static final String NOTIFICATION_DATA =
            "com.xiaomi.dist.notification.handler.data.NotificationData";
    private static final String SOURCE_DEVICE_INFO =
            "com.xiaomi.dist.notification.handler.data.SourceDeviceInfo";

    private final XposedModule module;
    private final java.util.List<String> okLabels = new java.util.ArrayList<>();
    private final java.util.List<String> failLabels = new java.util.ArrayList<>();

    private ObserveHooks(XposedModule module) {
        this.module = module;
    }

    static int install(XposedModule module, ClassLoader classLoader, boolean out, boolean in) {
        ObserveHooks hooks = new ObserveHooks(module);
        ClassLoader cl = classLoader != null ? classLoader : ObserveHooks.class.getClassLoader();
        int ok = 0;
        if (out) {
            ok += hooks.hookOutPost(cl) ? 1 : 0;
            ok += hooks.hookOutValid(cl) ? 1 : 0;
            ok += hooks.hookOutDeviceSupported(cl) ? 1 : 0;
        }
        if (in) {
            ok += hooks.hookInReceive(cl) ? 1 : 0;
            ok += hooks.hookInValid(cl) ? 1 : 0;
            ok += hooks.hookInSubscribed(cl) ? 1 : 0;
            ok += hooks.hookInPresent(cl) ? 1 : 0;
            ok += hooks.hookInSms(cl) ? 1 : 0;
            ok += hooks.hookInMiSms(cl) ? 1 : 0;
            ok += hooks.hookInCall(cl) ? 1 : 0;
            ok += hooks.hookInShow(cl) ? 1 : 0;
            ok += hooks.hookInDeviceAlias(cl) ? 1 : 0;
        }
        lastInstallDetail = "ok=" + hooks.okLabels + " fail=" + hooks.failLabels;
        return ok;
    }

    // ---------------------------------------------------------------- outgoing

    /** Logs every notification that reaches MiLink's outgoing trans pipeline. */
    private boolean hookOutPost(ClassLoader cl) {
        return install("OUT-post", OUT_HANDLER, "handleNotificationTrans", cl, chain -> {
            try {
                Object arg = chain.getArg(0);
                if (arg instanceof StatusBarNotification sbn) {
                    if (!BridgeConfig.isSelfPackage(sbn.getPackageName())) {
                        Log.i(TAG, "[OUT-post] pkg=" + sbn.getPackageName()
                                + " id=" + sbn.getId()
                                + " uid=" + sbn.getUid()
                                + " user=" + sbn.getUser()
                                + " key=" + sbn.getKey());
                        if (BridgeConfig.ENABLE_LOCAL_DEDUP) {
                            android.app.Notification n = sbn.getNotification();
                            String title = "";
                            String text = "";
                            if (n != null && n.extras != null) {
                                CharSequence titleValue = n.extras.getCharSequence(
                                        android.app.Notification.EXTRA_TITLE);
                                if (titleValue == null) {
                                    titleValue = n.extras.getCharSequence(
                                            android.app.Notification.EXTRA_TITLE_BIG);
                                }
                                CharSequence textValue = n.extras.getCharSequence(
                                        android.app.Notification.EXTRA_TEXT);
                                if (textValue == null || textValue.length() == 0) {
                                    textValue = n.extras.getCharSequence(
                                            android.app.Notification.EXTRA_BIG_TEXT);
                                }
                                title = titleValue == null ? "" : titleValue.toString();
                                text = textValue == null ? "" : textValue.toString();
                            }
                            Object handler = chain.getThisObject();
                            Context context = handler == null ? null : handlerContext(handler);
                            if (context == null) context = BridgeClient.peekContext();
                            if (context == null) context = currentApplicationContext();
                            if (context != null && BridgeClient.isDedupEnabled(context)) {
                                BridgeClient.recordLocalNotification(
                                        context, sbn.getPackageName(), title, text);
                                Log.i(TAG, "[OUT-post] local-record pkg=" + sbn.getPackageName()
                                        + " titleLen=" + length(title)
                                        + " textLen=" + length(text));
                            } else if (context == null) {
                                Log.w(TAG, "[OUT-post] local-record skipped: context unavailable pkg="
                                        + sbn.getPackageName());
                            }
                        }
                    }
                }
            } catch (Throwable error) {
                Log.w(TAG, "[OUT-post] log failed", error);
            }
            return chain.proceed();
        });
    }

    /** Logs the result of MiLink's incoming-notification validity check. */
    private boolean hookOutValid(ClassLoader cl) {
        return install("OUT-valid", OUT_HANDLER, "isNotificationValid", cl, chain -> {
            Object result = chain.proceed();
            try {
                Object arg = chain.getArg(0);
                if (arg instanceof StatusBarNotification sbn) {
                    if (BridgeConfig.isSelfPackage(sbn.getPackageName())) return result;
                    android.app.Notification n = sbn.getNotification();
                    String title = n != null && n.extras != null
                            ? String.valueOf(n.extras.getCharSequence("android.title")) : null;
                    String text = n != null && n.extras != null
                            ? String.valueOf(n.extras.getCharSequence("android.text")) : null;
                    boolean force = BridgeConfig.FORCE_OUT_VALID;
                    Log.i(TAG, "[OUT-valid] result=" + result
                            + (force && !Boolean.TRUE.equals(result) ? " -> forced=true" : "")
                            + " pkg=" + sbn.getPackageName()
                            + " user=" + sbn.getUser()
                            + " flags=0x" + (n != null ? Integer.toHexString(n.flags) : "?")
                            + " category=" + (n != null ? n.category : null)
                            + " titleLen=" + length(title)
                            + " textLen=" + length(text));
                    if (force) return Boolean.TRUE;
                } else {
                    Log.i(TAG, "[OUT-valid] result=" + result + " arg0=" + safe(arg));
                }
            } catch (Throwable error) {
                Log.w(TAG, "[OUT-valid] log failed", error);
            }
            return result;
        });
    }

    /**
     * Logs the per-device gate: subscription allow-list + lock-screen state.
     * This is where the app whitelist and the "locked screen only" rule live.
     */
    private boolean hookOutDeviceSupported(ClassLoader cl) {
        return install("OUT-device", OUT_HANDLER, "isDeviceSupported", cl, chain -> {
            Object result = chain.proceed();
            try {
                Object arg0 = chain.getArg(0);
                Object arg1 = chain.getArg(1);
                String pkg = arg0 instanceof StatusBarNotification sbn
                        ? sbn.getPackageName() : safe(arg0);
                if (BridgeConfig.isSelfPackage(pkg)) return result;
                int deviceType = deviceType(arg1);
                String deviceName = deviceName(arg1);
                boolean knownIphoneType = false;
                for (int type : BridgeConfig.IPHONE_DEVICE_TYPES) {
                    if (type == deviceType) {
                        knownIphoneType = true;
                        break;
                    }
                }
                boolean force = BridgeConfig.FORCE_OUT_DEVICE
                        && (knownIphoneType || BridgeConfig.looksLikeIphone(deviceName));
                Log.i(TAG, "[OUT-device] result=" + result
                        + (force && !Boolean.TRUE.equals(result) ? " -> forced=true" : "")
                        + " pkg=" + pkg
                        + " deviceType=" + deviceType + " deviceName=" + deviceName
                        + " deviceSubInfo=" + safe(arg1, 1600));
                if (force) return Boolean.TRUE;
            } catch (Throwable error) {
                Log.w(TAG, "[OUT-device] log failed", error);
            }
            return result;
        });
    }

    /** Reads DeviceSubInfo.getDeviceType() reflectively; -1 when unavailable. */
    private static int deviceType(Object deviceSubInfo) {
        if (deviceSubInfo == null) return -1;
        try {
            Method getter = deviceSubInfo.getClass().getMethod("getDeviceType");
            Object value = getter.invoke(deviceSubInfo);
            return value instanceof Integer ? (Integer) value : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** Reads DeviceSubInfo.getDeviceName() reflectively; empty when unavailable. */
    private static String deviceName(Object deviceSubInfo) {
        if (deviceSubInfo == null) return "";
        try {
            Method getter = deviceSubInfo.getClass().getMethod("getDeviceName");
            Object value = getter.invoke(deviceSubInfo);
            return value == null ? "" : String.valueOf(value);
        } catch (Throwable ignored) {
            return "";
        }
    }

    // ---------------------------------------------------------------- incoming

    /** Logs every ANCS payload (source / data) arriving from the iPhone. */
    private boolean hookInReceive(ClassLoader cl) {
        return install("IN-receive", IN_HANDLER, "onReceiveData", cl, chain -> {
            Object result = chain.proceed();
            try {
                Object deviceInfo = chain.getArg(0);
                Object type = chain.getArg(1);
                Object data = chain.getArg(2);
                Log.i(TAG, "[IN-receive] type=" + type
                        + " dataLen=" + (data instanceof byte[] arr ? arr.length : -1)
                        + " deviceInfo=" + safe(deviceInfo));
            } catch (Throwable error) {
                Log.w(TAG, "[IN-receive] log failed", error);
            }
            return result;
        });
    }

    /** Logs MiLink's iPhone notification validity check (category / event flags). */
    private boolean hookInValid(ClassLoader cl) {
        return install("IN-valid", IN_HANDLER, "isValidNotification", cl, chain -> {
            Object result = chain.proceed();
            try {
                boolean force = BridgeConfig.FORCE_IN_VALID;
                Log.i(TAG, "[IN-valid] result=" + result
                        + (force && !Boolean.TRUE.equals(result) ? " -> forced=true" : "")
                        + " source=" + safe(chain.getArg(0)));
                if (force) return Boolean.TRUE;
            } catch (Throwable error) {
                Log.w(TAG, "[IN-valid] log failed", error);
            }
            return result;
        });
    }

    /** Logs the per-app subscription gate for iPhone notifications. */
    private boolean hookInSubscribed(ClassLoader cl) {
        return install("IN-subscribed", IN_HANDLER, "isAppSubscribed", cl, chain -> {
            Object result = chain.proceed();
            try {
                boolean force = BridgeConfig.FORCE_IN_SUBSCRIBED;
                Log.i(TAG, "[IN-subscribed] result=" + result
                        + (force && !Boolean.TRUE.equals(result) ? " -> forced=true" : "")
                        + " deviceId=" + safe(chain.getArg(0))
                        + " appIdentifier=" + safe(chain.getArg(1)));
                Object appArg = chain.getArg(1);
                if (Boolean.TRUE.equals(result) && appArg instanceof String appId
                        && !appId.isEmpty()) {
                    Context context = BridgeClient.peekContext();
                    if (context == null) context = currentApplicationContext();
                    prefetchAppIcon(context, appId);
                }
                if (force) return Boolean.TRUE;
            } catch (Throwable error) {
                Log.w(TAG, "[IN-subscribed] log failed", error);
            }
            return result;
        });
    }

    private static final ThreadLocal<Object> IN_PROGRESS = new ThreadLocal<>();

    /**
     * Applies the per-app toggle and records history right before MiLink
     * hands an incoming iPhone notification to its presenters.
     */
    private boolean hookInPresent(ClassLoader cl) {
        return installFlexible("IN-present", IN_PRESENTER, "handleNotification", cl,
                chain -> handleIncoming("IN-present", chain));
    }

    /**
     * Fallback taps: on older MiLink builds (e.g. 17.2.10 on HyperOS 3 Redmi)
     * the presenter class/method can differ from 18.2.x. Every incoming ANCS
     * notification still ends up in one of these downstream handlers, so hook
     * them as well and suppress nested duplicates through IN_PROGRESS.
     */
    private boolean hookInSms(ClassLoader cl) {
        return installFlexible("IN-sms",
                "com.xiaomi.dist.notification.handler.handler.SmsMessageHandler",
                "handleMessage", cl, chain -> handleIncoming("IN-sms", chain));
    }

    private boolean hookInMiSms(ClassLoader cl) {
        return installFlexible("IN-misms",
                "com.xiaomi.dist.notification.handler.handler.SmsMessageHandler",
                "handleMiMessage", cl, chain -> handleIncoming("IN-misms", chain));
    }

    private boolean hookInCall(ClassLoader cl) {
        return installFlexible("IN-call",
                "com.xiaomi.dist.notification.handler.handler.CallHandler",
                "handleCall", cl, chain -> handleIncoming("IN-call", chain));
    }

    private boolean hookInShow(ClassLoader cl) {
        return installFlexible("IN-show",
                "com.xiaomi.dist.notification.handler.NotificationController",
                "showNotification", cl, chain -> handleIncoming("IN-show", chain));
    }

    private Object handleIncoming(String label, XposedInterface.Chain chain) throws Throwable {
        Object arg = chain.getArg(0);
        if (arg == null) return chain.proceed();
        if (IN_PROGRESS.get() == arg) return chain.proceed();
        Object previous = IN_PROGRESS.get();
        IN_PROGRESS.set(arg);
        try {
            return processIncoming(label, arg, chain);
        } finally {
            if (previous == null) IN_PROGRESS.remove();
            else IN_PROGRESS.set(previous);
        }
    }

    private Object processIncoming(String label, Object arg, XposedInterface.Chain chain)
            throws Throwable {
        String appId = readText(arg, "appIdentifier", "appId", "packageName", "bundleId");
        String title = readText(arg, "title");
        String subtitle = readText(arg, "subtitle");
        String message = readText(arg, "message", "content", "body");
        String date = readText(arg, "date", "time", "timestamp");
        String messageType = readText(arg, "messageType");
        String verifyCode = readText(arg, "verifyCode");
        String positiveLabel = readText(arg, "positiveActionLabel");
        String negativeLabel = readText(arg, "negativeActionLabel");
        String device = "";
        String deviceId = "";
        Object source = readValue(arg, "sourceDeviceInfo", "deviceInfo");
        if (source != null) {
            device = rawDeviceName(source);
            deviceId = readText(source, "deviceId", "id");
        }
        int uid = readInt(arg, "notificationUid", "uid");
        if (appId.isEmpty()) {
            // Keep recording even if a newer/older MiLink renames the accessor:
            // the user should still see the notification in history.
            appId = "unknown";
        }

        // A notification sent from MiLinkBridge's own "send test notification"
        // action makes the round trip phone -> iPhone -> ANCS -> phone. Bypass
        // all filters/dedup so it can be used to preview the iPhone presentation
        // and the custom "from" device label.
        boolean bridgeTest = isBridgeTestNotification(title, subtitle, message);

        Context context = null;
        String contextSource = "presenter";
        Throwable contextError = null;
        try {
            Object presenter = chain.getThisObject();
            if (presenter != null) context = presenterContext(presenter);
        } catch (Throwable error) {
            contextError = error;
        }
        if (context == null) {
            context = BridgeClient.peekContext();
            contextSource = "peek";
        }
        if (context == null) {
            context = currentApplicationContext();
            contextSource = "application";
        }
        if (contextError != null) {
            Log.w(TAG, "[" + label + "] context lookup failed, fallback=" + contextSource
                    + ": " + contextError);
        } else if (context == null) {
            Log.w(TAG, "[" + label + "] context unavailable: filters/dedup/history skipped");
        } else if (!"presenter".equals(contextSource)) {
            Log.i(TAG, "[" + label + "] context fallback=" + contextSource);
        }

        // Any ANCS notification means the iPhone is actively connected.
        BridgeClient.noteDeviceActivity(context, device);

        if (context != null && BridgeConfig.ENABLE_APP_FILTER && !bridgeTest
                && !"unknown".equals(appId) && !BridgeClient.isAppEnabled(context, appId)) {
            Log.i(TAG, "[" + label + "] app=" + appId + " -> blocked(uid=" + uid
                    + ", titleLen=" + length(title) + ", textLen=" + length(message) + ")");
            if (BridgeConfig.ENABLE_HISTORY) {
                BridgeClient.recordHistory(context, appId, title, message, device, uid,
                        BridgeContract.STATUS_BLOCKED);
            }
            return null;
        }
        if (context != null && !"unknown".equals(appId)) prefetchAppIcon(context, appId);

        boolean debugRepush = context != null && BridgeClient.isDebugRepushEnabled(context);
        boolean dedupActive = context != null && BridgeClient.isDedupEnabled(context)
                && !debugRepush && !bridgeTest;

        // MiLink re-pushes the whole iPhone notification centre whenever
        // the service reconnects (not only at process start). Suppress
        // notifications whose original iPhone timestamp is old; only
        // recent, newly arrived notifications are shown. Debug mode skips
        // this filter together with dedup.
        long now = System.currentTimeMillis();
        String fingerprint = NotificationDedup.fingerprint(deviceId, appId, date,
                title, subtitle, message, messageType, verifyCode,
                positiveLabel, negativeLabel);
        String fp = NotificationDedup.shortFingerprint(fingerprint);
        if (BridgeConfig.ENABLE_DEDUP && dedupActive
                && NotificationDedup.isHistorical(date, now)) {
            NotificationDedup.isDuplicateAndMark(context, fingerprint);
            Log.i(TAG, "[" + label + "] app=" + appId + " -> skipped(old-repush)"
                    + "(uid=" + uid + ", date=" + date
                    + ", ageMs=" + NotificationDedup.ageMs(date, now)
                    + ", fp=" + fp
                    + ", titleLen=" + length(title)
                    + ", textLen=" + length(message) + ")");
            return null;
        }

        if (BridgeConfig.ENABLE_LOCAL_DEDUP && dedupActive
                && NotificationDedup.isDuplicateOfLocal(context, appId, title, message)) {
            Log.i(TAG, "[" + label + "] app=" + appId + " -> skipped(local-duplicate)"
                    + "(uid=" + uid + ", fp=" + fp + ", titleLen=" + length(title)
                    + ", textLen=" + length(message) + ")");
            return null;
        }

        if (BridgeConfig.ENABLE_DEDUP && dedupActive) {
            if (NotificationDedup.isDuplicateAndMark(context, fingerprint)) {
                Log.i(TAG, "[" + label + "] app=" + appId + " -> skipped(duplicate uid=" + uid
                        + ", date=" + date + ", fp=" + fp
                        + ", titleLen=" + length(title)
                        + ", textLen=" + length(message) + ")");
                return null;
            }
        }

        Object result = chain.proceed();
        Log.i(TAG, "[" + label + "] app=" + appId + " -> shown(uid=" + uid
                + ", date=" + date + ", ageMs=" + NotificationDedup.ageMs(date, now)
                + ", dedup=" + (dedupActive ? "on" : "off")
                + ", ctx=" + contextSource
                + ", fp=" + fp
                + ", titleLen=" + length(title) + ", textLen=" + length(message)
                + ", device=" + device + ")");
        if (context != null) {
            if (!"unknown".equals(appId)) {
                BridgeClient.syncSms(context, appId, title, subtitle, message, date);
            }
            if (BridgeConfig.ENABLE_HISTORY) {
                BridgeClient.recordHistory(context, appId, title, message, device, uid,
                        BridgeContract.STATUS_SYNCED);
            }
        }
        return result;
    }

    /**
     * Replaces the iPhone device name returned by {@code SourceDeviceInfo.deviceName()}
     * with the user-configured "from" label. MiLink builds notification titles
     * ("… | iPhone 17 Pro Max") and "来自 iPhone 17 Pro Max" subtitles from this getter.
     */
    private boolean hookInDeviceAlias(ClassLoader cl) {
        try {
            Method method = resolve(cl, SOURCE_DEVICE_INFO, "deviceName");
            module.hook(method).intercept(chain -> {
                Object result = chain.proceed();
                if (result instanceof String real && !real.isEmpty()
                        && BridgeConfig.looksLikeIphone(real)) {
                    try {
                        Context context = BridgeClient.peekContext();
                        if (context == null) context = currentApplicationContext();
                        if (context != null) {
                            String alias = BridgeClient.getFromName(context);
                            if (!alias.isEmpty()) {
                                Log.i(TAG, "[IN-alias] deviceName=" + real + " -> " + alias);
                                return alias;
                            }
                        }
                    } catch (Throwable error) {
                        Log.w(TAG, "[IN-alias] apply failed: " + error);
                    }
                }
                return result;
            });
            Log.i(TAG, "[hook-ok] IN-alias -> " + SOURCE_DEVICE_INFO + "#deviceName");
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[hook-fail] IN-alias -> " + SOURCE_DEVICE_INFO + "#deviceName : " + error, error);
            return false;
        }
    }

    /** Starts an icon prefetch as early as the iOS bundle id is known. */
    private static void prefetchAppIcon(Context context, String appId) {
        if (context == null || appId == null || appId.isEmpty()) return;
        try {
            if (BridgeConfig.ENABLE_ICON_SYNC && BridgeClient.isAutoIconEnabled(context)) {
                IconStore.prefetchAutoAsync(context, appId);
            }
        } catch (Throwable error) {
            Log.w(TAG, "[icon] prefetch request failed for " + appId + ": " + error);
        }
    }

    private static boolean isBridgeTestNotification(String title, String subtitle, String message) {
        if (contains(title, "MiLinkBridge 通知测试")) return true;
        if (contains(message, "这是一条模拟的iPhone通知")) return true;
        if (contains(message, "这是一条来自iPhone的测试短信")) return true;
        return contains(message, "经小米互联服务发送到 iPhone，再回流到本机");
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.contains(needle);
    }

    /** Reads the real deviceName field directly so alias replacement does not leak into history. */
    private static volatile Field sourceDeviceNameField;

    private static String rawDeviceName(Object source) {
        try {
            Field field = sourceDeviceNameField;
            if (field == null) {
                Class<?> type = source.getClass();
                while (type != null) {
                    try {
                        field = type.getDeclaredField("deviceName");
                        field.setAccessible(true);
                        sourceDeviceNameField = field;
                        break;
                    } catch (NoSuchFieldException ignored) {
                        type = type.getSuperclass();
                    }
                }
            }
            if (field != null) {
                Object value = field.get(source);
                if (value instanceof String s) return s;
            }
        } catch (Throwable ignored) {
        }
        try {
            return str(call(source, "deviceName"));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static Context currentApplicationContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method current = activityThread.getDeclaredMethod("currentApplication");
            Object app = current.invoke(null);
            return app instanceof Context ? (Context) app : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object call(Object target, String methodName) throws Exception {
        Method method = target.getClass().getMethod(methodName);
        return method.invoke(target);
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /** Reads NotificationPresenter#mContext once and caches the reflected field. */
    private static volatile Field presenterContextField;

    private static Context presenterContext(Object presenter) throws Exception {
        Field field = presenterContextField;
        if (field == null) {
            Class<?> type = presenter.getClass();
            while (type != null) {
                try {
                    field = type.getDeclaredField("mContext");
                    field.setAccessible(true);
                    presenterContextField = field;
                    break;
                } catch (NoSuchFieldException ignored) {
                    type = type.getSuperclass();
                }
            }
        }
        if (field == null) return null;
        Object value = field.get(presenter);
        return value instanceof Context ? (Context) value : null;
    }

    /** Reads the mContext field from the outgoing NotificationHandler instance. */
    private static volatile Field outHandlerContextField;

    private static Context handlerContext(Object handler) {
        try {
            Field field = outHandlerContextField;
            if (field == null) {
                Class<?> type = handler.getClass();
                while (type != null) {
                    try {
                        field = type.getDeclaredField("mContext");
                        field.setAccessible(true);
                        outHandlerContextField = field;
                        break;
                    } catch (NoSuchFieldException ignored) {
                        type = type.getSuperclass();
                    }
                }
            }
            if (field == null) return null;
            Object value = field.get(handler);
            return value instanceof Context ? (Context) value : null;
        } catch (Throwable error) {
            Log.w(TAG, "[OUT-post] context lookup failed: " + error);
            return null;
        }
    }

    // ---------------------------------------------------------------- plumbing

    @FunctionalInterface
    private interface ChainInterceptor {
        Object intercept(XposedInterface.Chain chain) throws Throwable;
    }

    private boolean install(String label, String className, String methodName,
                            ClassLoader cl, ChainInterceptor interceptor) {
        try {
            // Primitive / array signature fragments are resolved dynamically below.
            Method method = switch (label) {
                case "OUT-post" -> resolve(cl, className, methodName, SBN);
                case "OUT-valid" -> resolve(cl, className, methodName, SBN);
                case "OUT-device" -> resolve(cl, className, methodName, SBN, DEVICE_SUB_INFO);
                case "IN-receive" -> resolve(cl, className, methodName, DEVICE_INFO, "int", "byte[]");
                case "IN-valid" -> resolve(cl, className, methodName, ANCS_SOURCE);
                case "IN-subscribed" -> resolve(cl, className, methodName, "java.lang.String", "java.lang.String");
                case "IN-present" -> resolve(cl, className, methodName, NOTIFICATION_DATA);
                default -> throw new IllegalArgumentException("unknown hook " + label);
            };
            module.hook(method).intercept(chain -> interceptor.intercept(chain));
            okLabels.add(label);
            Log.i(TAG, "[hook-ok] " + label + " -> " + className + "#" + methodName
                    + "(" + method.getParameterCount() + " args)");
            return true;
        } catch (Throwable error) {
            failLabels.add(label);
            Log.e(TAG, "[hook-fail] " + label + " -> " + className + "#" + methodName
                    + " : " + error, error);
            return false;
        }
    }

    /** Resolves a single-argument hook by method name, tolerating version-specific types. */
    private boolean installFlexible(String label, String className, String methodName,
                                    ClassLoader cl, ChainInterceptor interceptor) {
        try {
            Method method = resolveAny(cl, className, methodName);
            module.hook(method).intercept(chain -> interceptor.intercept(chain));
            okLabels.add(label);
            Log.i(TAG, "[hook-ok] " + label + " -> " + className + "#" + methodName
                    + "(" + method.getParameterCount() + " args) " + method.getParameterTypes()[0].getName());
            return true;
        } catch (Throwable error) {
            failLabels.add(label);
            Log.e(TAG, "[hook-fail] " + label + " -> " + className + "#" + methodName
                    + " : " + error, error);
            return false;
        }
    }

    private static Method resolveAny(ClassLoader cl, String className, String methodName)
            throws Exception {
        Class<?> owner = Class.forName(className, false, cl);
        Method fallback = null;
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!methodName.equals(method.getName())) continue;
                if (method.getParameterCount() != 1) continue;
                if (method.getParameterTypes()[0].getName().contains("NotificationData")) {
                    method.setAccessible(true);
                    return method;
                }
                if (fallback == null) fallback = method;
            }
        }
        if (fallback != null) {
            fallback.setAccessible(true);
            return fallback;
        }
        throw new NoSuchMethodException(className + "#" + methodName + "(1 arg)");
    }

    private static Object readValue(Object target, String... names) {
        if (target == null) return null;
        Class<?> type = target.getClass();
        for (String name : names) {
            try {
                Method method = type.getMethod(name);
                if (method.getParameterCount() == 0) return method.invoke(target);
            } catch (Throwable ignored) {
            }
            String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            for (String getter : new String[]{"get" + cap, "is" + cap}) {
                try {
                    Method method = type.getMethod(getter);
                    if (method.getParameterCount() == 0) return method.invoke(target);
                } catch (Throwable ignored) {
                }
            }
        }
        for (String name : names) {
            for (Class<?> cls = type; cls != null; cls = cls.getSuperclass()) {
                try {
                    Field field = cls.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(target);
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static String readText(Object target, String... names) {
        Object value = readValue(target, names);
        return value == null ? "" : String.valueOf(value);
    }

    private static int readInt(Object target, String... names) {
        Object value = readValue(target, names);
        if (value instanceof Number) return ((Number) value).intValue();
        if (value != null) {
            try {
                return Integer.parseInt(String.valueOf(value));
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    private static Method resolve(ClassLoader cl, String className, String methodName,
                                  String... parameterTypeNames) throws Exception {
        Class<?> owner = Class.forName(className, false, cl);
        Class<?>[] params = new Class<?>[parameterTypeNames.length];
        for (int i = 0; i < parameterTypeNames.length; i++) {
            String name = parameterTypeNames[i];
            params[i] = switch (name) {
                case "int" -> int.class;
                case "long" -> long.class;
                case "boolean" -> boolean.class;
                case "byte[]" -> byte[].class;
                default -> Class.forName(name, false, cl);
            };
        }
        Method method = owner.getDeclaredMethod(methodName, params);
        method.setAccessible(true);
        return method;
    }

    private static int length(String value) {
        return value == null || "null".equals(value) ? -1 : value.length();
    }

    private static String safe(Object value) {
        return safe(value, 400);
    }

    private static String safe(Object value, int limit) {
        if (value == null) return "null";
        String text;
        try {
            text = String.valueOf(value);
        } catch (Throwable error) {
            text = "<toString failed: " + error + ">";
        }
        return text.length() > limit ? text.substring(0, limit) + "..." : text;
    }
}
