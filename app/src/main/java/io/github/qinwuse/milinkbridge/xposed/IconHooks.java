package io.github.qinwuse.milinkbridge.xposed;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import io.github.qinwuse.milinkbridge.icon.AppIconResolver;
import io.github.qinwuse.milinkbridge.icon.IconStore;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * P2: show the iPhone notification with the matching Android app's icon.
 *
 * <p>MiLink builds every mirrored iPhone notification in
 * {@code com.xiaomi.dist.notification.handler.NotificationController}:
 * {@code createNotificationBuilder(...)} calls {@code getBitmap(ctx, getIconRes(appId, ctx))}
 * and puts that bitmap into both the large icon and the HyperOS extras
 * ({@code hyperOs.msgProfile} / {@code miui.appIcon}). Unknown iOS bundle ids
 * fall through to {@code circulate_icon}, the generic MiLink placeholder.
 *
 * <p>We wrap {@code createNotificationBuilder} to remember the iOS bundle id for
 * the current thread, then intercept the static {@code getBitmap(Context, int)}
 * and return the installed Android app's launcher icon instead.
 */
final class IconHooks {
    static final int HOOK_COUNT = 2;
    private static final String TAG = "MiLinkBridge";
    private static final String CONTROLLER =
            "com.xiaomi.dist.notification.handler.NotificationController";
    private static final String PENDING_INTENT = "android.app.PendingIntent";

    private static final ThreadLocal<String> CURRENT_APP_ID = new ThreadLocal<>();

    private IconHooks() {
    }

    static int install(XposedModule module, ClassLoader classLoader) {
        if (!BridgeConfig.ENABLE_ICON_SYNC) {
            Log.i(TAG, "[icon] disabled by config");
            return 0;
        }
        ClassLoader cl = classLoader != null ? classLoader : IconHooks.class.getClassLoader();
        int ok = 0;
        ok += installBuilderWrap(module, cl) ? 1 : 0;
        ok += installGetBitmap(module, cl) ? 1 : 0;
        return ok;
    }

    private static boolean installBuilderWrap(XposedModule module, ClassLoader cl) {
        try {
            Method method = resolve(cl, CONTROLLER, "createNotificationBuilder",
                    "boolean", "java.lang.String", "java.lang.String",
                    "java.lang.String", "java.lang.String", "java.lang.String", PENDING_INTENT);
            module.hook(method).intercept(chain -> {
                String previous = CURRENT_APP_ID.get();
                Object arg = chain.getArg(1);
                CURRENT_APP_ID.set(arg instanceof String ? (String) arg : null);
                try {
                    return chain.proceed();
                } finally {
                    if (previous == null) CURRENT_APP_ID.remove(); else CURRENT_APP_ID.set(previous);
                }
            });
            Log.i(TAG, "[hook-ok] ICON-builder -> " + CONTROLLER + "#createNotificationBuilder");
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[hook-fail] ICON-builder -> " + CONTROLLER + "#createNotificationBuilder : " + error, error);
            return false;
        }
    }

    private static boolean installGetBitmap(XposedModule module, ClassLoader cl) {
        try {
            Method method = resolve(cl, CONTROLLER, "getBitmap",
                    "android.content.Context", "int");
            module.hook(method).intercept(chain -> {
                try {
                    String appId = CURRENT_APP_ID.get();
                    if (appId != null) {
                        Object ctxArg = chain.getArg(0);
                        if (ctxArg instanceof Context context) {
                            Bitmap custom = IconStore.getCustomIcon(context, appId);
                            if (custom != null) {
                                Log.i(TAG, "[icon] " + appId + " -> custom");
                                return custom;
                            }
                            String pkg = AppIconResolver.resolvePackage(context, appId);
                            String region = BridgeClient.getRegion();
                            Bitmap cached = IconStore.getCachedIcon(context, appId, region);
                            if (cached != null) {
                                Log.i(TAG, "[icon] " + appId + " -> appstore-cache");
                                return cached;
                            }
                            if (pkg != null) {
                                Bitmap icon = AppIconResolver.loadIcon(context, pkg);
                                if (icon != null) {
                                    Log.i(TAG, "[icon] " + appId + " -> " + pkg);
                                    return icon;
                                }
                            }
                            boolean autoIcon = BridgeClient.isAutoIconEnabled(context);
                            if (autoIcon) {
                                // First notification for a new iOS app: wait briefly for the
                                // region-ordered icon prefetch so the notification is born
                                // with the real icon instead of the letter fallback.
                                Bitmap prefetched = IconStore.fetchForNotificationSync(
                                        context, appId, 5000L);
                                if (prefetched != null) {
                                    Log.i(TAG, "[icon] " + appId + " -> appstore-prefetched");
                                    return prefetched;
                                }
                            }
                            Bitmap remote = IconStore.getIcon(context, appId, region, autoIcon);
                            if (remote != null) {
                                Log.i(TAG, "[icon] " + appId + " -> appstore");
                                return remote;
                            }
                            Bitmap badge = AppIconResolver.fallbackBadge(appId);
                            if (badge != null) {
                                Log.i(TAG, "[icon] " + appId + " -> badge("
                                        + AppIconResolver.displayName(appId) + ")");
                                return badge;
                            }
                        }
                    }
                } catch (Throwable error) {
                    Log.w(TAG, "[icon] getBitmap hook failed, falling through: " + error);
                }
                return chain.proceed();
            });
            Log.i(TAG, "[hook-ok] ICON-bitmap -> " + CONTROLLER + "#getBitmap");
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[hook-fail] ICON-bitmap -> " + CONTROLLER + "#getBitmap : " + error, error);
            return false;
        }
    }

    private static Method resolve(ClassLoader cl, String className, String methodName,
                                  String... parameterTypeNames) throws Exception {
        Class<?> owner = Class.forName(className, false, cl);
        Class<?>[] params = new Class<?>[parameterTypeNames.length];
        for (int i = 0; i < parameterTypeNames.length; i++) {
            String name = parameterTypeNames[i];
            params[i] = switch (name) {
                case "int" -> int.class;
                case "boolean" -> boolean.class;
                default -> Class.forName(name, false, cl);
            };
        }
        Method method = owner.getDeclaredMethod(methodName, params);
        method.setAccessible(true);
        return method;
    }
}
