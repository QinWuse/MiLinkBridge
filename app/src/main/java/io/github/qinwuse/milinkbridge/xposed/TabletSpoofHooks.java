package io.github.qinwuse.milinkbridge.xposed;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.libxposed.api.XposedModule;

/**
 * Pad-specific hooks for {@code com.xiaomi.mi_connect_service} (Mi Connect /
 * 小米互联通讯).
 *
 * <p>The iPhone-side 小米互联服务 app decides whether to offer "通知同步"
 * (notification sync) according to the Xiaomi device type reported by Mi
 * Connect. Tablets are advertised as pad / type 8 (legacy) or 2 (DeviceTypeV2),
 * so the iPhone app hides the phone-only notification entry points.
 *
 * <p>This hook rewrites the legacy device-type constant used by both the BLE
 * advertisement and the connected DeviceInfoProto handshake from tablet to
 * phone (1). The change only affects the Mi Connect process, so it does not
 * change the tablet's real build characteristics elsewhere in the system.
 *
 * <p>Controlled by the module settings switch {@code tabletSpoof}; the switch
 * is read from the module's exported config provider after Application is
 * ready. Changing it requires restarting the device (or the Mi Connect
 * process) so the process is recreated and hooks are installed accordingly.
 */
final class TabletSpoofHooks {
    static final String TAG = "MiLinkBridge";
    static final int HOOK_COUNT = 5;

    private static final String DEVICE_UTIL = "k6.g";
    private static final String DEVICE_TYPE_PROVIDE =
            "com.xiaomi.continuity.proxy.DeviceTypeProvide";
    private static final String DEVICE_INFO =
            "com.xiaomi.continuity.identity.device.DeviceInfo";
    private static final String DEVICE_MODULE =
            "com.xiaomi.continuity.identity.device.DeviceModule";

    private static final AtomicBoolean installed = new AtomicBoolean(false);
    private static final AtomicInteger retryCount = new AtomicInteger(0);

    private TabletSpoofHooks() {
    }

    /**
     * Installs the pad hooks when {@code tabletSpoof} is enabled.
     *
     * @return installed hook count, or -1 when installation is deferred until
     *         the host Application/context is available
     */
    static int install(XposedModule module, ClassLoader classLoader) {
        ClassLoader cl = classLoader != null ? classLoader : TabletSpoofHooks.class.getClassLoader();
        Context context = resolveContext();
        if (context != null) {
            return installWithContext(module, cl, context);
        }

        // onPackageLoaded can run before Application.attach(); retry on the
        // main queue shortly after so we can read the user's switch.
        Log.i(TAG, "[mcs-type] waiting for context to read tablet switch");
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable retry = new Runnable() {
            @Override
            public void run() {
                Context ctx = resolveContext();
                if (ctx != null) {
                    installWithContext(module, cl, ctx);
                } else if (retryCount.incrementAndGet() < 20) {
                    handler.postDelayed(this, 100);
                } else {
                    Log.e(TAG, "[mcs-type] context unavailable, tablet spoof skipped");
                }
            }
        };
        handler.post(retry);
        return -1;
    }

    private static Context resolveContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
            Object thread = activityThread.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Object system = activityThread.getMethod("getSystemContext").invoke(thread);
                if (system instanceof Context) return (Context) system;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static int installWithContext(XposedModule module, ClassLoader cl, Context context) {
        if (!installed.compareAndSet(false, true)) {
            return 0;
        }
        if (!BridgeClient.isTabletSpoofEnabled(context)) {
            Log.i(TAG, "[mcs-type] tablet spoof disabled in module settings, skip hooks");
            return 0;
        }
        Log.i(TAG, "[mcs-type] tablet spoof enabled, installing hooks");
        int ok = 0;
        if (forceAdvertisedTypeToPhone(cl)) ok++;

        if (hookReturnPhone(module, cl, DEVICE_TYPE_PROVIDE, "getDeviceType")) ok++;
        // V2 identity (NetBus/account/native): tablet = 2, phone = 1.
        if (hookReturnPhone(module, cl, DEVICE_INFO, "getDeviceType",
                android.content.Context.class)) ok++;
        if (hookReturnPhone(module, cl, DEVICE_INFO, "getDeviceType")) ok++;
        // Cached mDeviceType in DeviceModule is used by DMClient cloud identity.
        if (hookReturnPhone(module, cl, DEVICE_MODULE, "getDeviceType")) ok++;
        Log.i(TAG, "mcs module loaded: hooks=" + ok + "/" + HOOK_COUNT);
        return ok;
    }

    private static boolean hookReturnPhone(XposedModule module, ClassLoader cl,
                                           String className, String methodName,
                                           Class<?>... params) {
        String label = className + "#" + methodName + "(" + params.length + " args)";
        try {
            Class<?> owner = Class.forName(className, false, cl);
            Method method = owner.getDeclaredMethod(methodName, params);
            method.setAccessible(true);
            module.hook(method).intercept(chain -> {
                Object original = chain.proceed();
                if (!Integer.valueOf(1).equals(original)) {
                    Log.i(TAG, "[mcs-type] " + label + " original=" + original + " -> 1");
                }
                return 1;
            });
            Log.i(TAG, "[hook-ok] MCS-type -> " + label);
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[hook-fail] MCS-type -> " + label + " : " + error, error);
            return false;
        }
    }

    /**
     * Sets the static final int {@code k6.g.b} (0=unknown, 1=phone,
     * 2=TV, 8=tablet in the legacy Mi Connect mapping) to 1.
     *
     * <p>In the installed Mi Connect APK the dex field is really named
     * {@code b}; decompilers display it as {@code f8684b}. The class is
     * initialized first so its static initializer cannot overwrite our value.
     *
     * <p>This field is read by BLE advertising, Bonjour advertising and the
     * DeviceInfoProto sent after a connection, so patching it covers all the
     * places the iPhone app uses to classify the Xiaomi device.
     */
    private static boolean forceAdvertisedTypeToPhone(ClassLoader cl) {
        try {
            Class<?> holder = Class.forName(DEVICE_UTIL, true, cl);
            Field field = null;
            String fieldName = null;
            for (String candidate : new String[]{"b", "f8684b"}) {
                try {
                    field = holder.getDeclaredField(candidate);
                    fieldName = candidate;
                    break;
                } catch (NoSuchFieldException ignored) {
                }
            }
            if (field == null) {
                throw new NoSuchFieldException("no device-type field in " + DEVICE_UTIL);
            }
            field.setAccessible(true);
            int before = field.getInt(null);
            boolean changed = false;
            try {
                field.setInt(null, 1);
                changed = field.getInt(null) == 1;
            } catch (Throwable ignored) {
                changed = false;
            }
            if (!changed) {
                changed = unsafeSetStaticInt(field, 1);
            }
            int after = field.getInt(null);
            Log.i(TAG, "[mcs-type] " + DEVICE_UTIL + "." + fieldName + " " + before + " -> " + after
                    + (changed ? " (ok)" : " (FAILED)"));
            return after == 1;
        } catch (Throwable error) {
            Log.e(TAG, "[mcs-type] forceAdvertisedTypeToPhone failed: " + error, error);
            return false;
        }
    }

    private static boolean unsafeSetStaticInt(Field field, int value) {
        try {
            Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
            Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            Object unsafe = theUnsafe.get(null);
            Method staticFieldBase = unsafeClass.getMethod("staticFieldBase", Field.class);
            Method staticFieldOffset = unsafeClass.getMethod("staticFieldOffset", Field.class);
            Method putInt = unsafeClass.getMethod("putInt", Object.class, long.class, int.class);
            Object base = staticFieldBase.invoke(unsafe, field);
            long offset = (Long) staticFieldOffset.invoke(unsafe, field);
            putInt.invoke(unsafe, base, offset, value);
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[mcs-type] Unsafe fallback failed: " + error, error);
            return false;
        }
    }
}