package io.github.qinwuse.milinkbridge.xposed;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;

import io.github.libxposed.api.XposedModule;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * Experimental: "MIX Flip 2 + iPhone 妙享桌面" auto inner-screen mirroring.
 *
 * <p>Runs inside {@code com.xiaomi.mirror} (system uid, has CONTROL_DEVICE_STATE /
 * DEVICE_POWER). While a 妙享桌面 mirror channel is active and the phone is
 * physically folded, we request {@code device_state=3} so the mirrored picture
 * comes from the inner screen. When the session ends, the phone is unfolded,
 * or the user switches the experimental toggle off, everything is restored.
 */
final class FlipMirrorHooks {
    static final int HOOK_COUNT = 2;

    private static final String TAG = "MiLinkBridge";
    private static final String MIRROR_CLASS = "com.xiaomi.mirror.Mirror";
    private static final String ACTION_MIRROR_STATE = "miui.intent.action.MIRROR_STATE_CHANGED";
    private static final int STATE_OPENED = 3;
    private static final int COVER_SCREEN_MAX_EDGE = 2000;
    private static final long TICK_MS = 1200L;
    private static final long CONFIG_CHECK_MS = 3000L;

    private static final Object LOCK = new Object();
    private static final Set<String> HOOKED_MANAGER_METHODS = new HashSet<>();

    private static volatile Context appContext;
    private static Handler mainHandler;
    private static volatile boolean started;
    private static volatile boolean sessionActive;
    private static volatile boolean applied;
    private static volatile boolean usedCmdFallback;
    private static volatile long appliedAtMs;
    private static volatile boolean enableChecked;
    private static volatile long lastEnableCheckMs;
    private static volatile boolean cachedEnabled;
    private static volatile long lastScreenWakeMs;

    private static boolean brightnessSaved;
    private static int savedBrightnessMode = 1;
    private static int savedBrightness = 80;
    private static float savedBrightnessFloat = 0.3f;
    private static PowerManager.WakeLock keepAwakeLock;
    private static PowerManager.WakeLock screenWakeLock;

    private FlipMirrorHooks() {
    }

    static int install(XposedModule module, ClassLoader classLoader) {
        int ok = 0;
        ok += hookMirrorOnCreate(module, classLoader) ? 1 : 0;
        ok += hookMirrorManagerAccessor(module, classLoader) ? 1 : 0;
        Log.i(TAG, "[flip] mirror hooks installed: " + ok + "/" + HOOK_COUNT);
        return ok;
    }

    private static boolean hookMirrorOnCreate(XposedModule module, ClassLoader cl) {
        try {
            Class<?> mirror = Class.forName(MIRROR_CLASS, false, cl);
            Method onCreate = mirror.getDeclaredMethod("onCreate");
            onCreate.setAccessible(true);
            module.hook(onCreate).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    Object self = chain.getThisObject();
                    if (self instanceof Context) start((Context) self);
                } catch (Throwable error) {
                    Log.w(TAG, "[flip] start from onCreate failed", error);
                }
                return result;
            });
            Log.i(TAG, "[flip-ok] Mirror.onCreate");
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[flip-fail] Mirror.onCreate: " + error, error);
            return false;
        }
    }

    private static boolean hookMirrorManagerAccessor(XposedModule module, ClassLoader cl) {
        try {
            Class<?> mirror = Class.forName(MIRROR_CLASS, false, cl);
            Method accessor = mirror.getDeclaredMethod("D");
            accessor.setAccessible(true);
            module.hook(accessor).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    if (result != null) ensureManagerHooks(module, result);
                } catch (Throwable error) {
                    Log.w(TAG, "[flip] hook mirror manager failed: " + error);
                }
                return result;
            });
            Log.i(TAG, "[flip-ok] Mirror.D");
            return true;
        } catch (Throwable error) {
            Log.e(TAG, "[flip-fail] Mirror.D: " + error, error);
            return false;
        }
    }

    private static void ensureManagerHooks(XposedModule module, Object manager) {
        Class<?> cls = manager.getClass();
        Set<Method> methods = new HashSet<>();
        for (Class<?> type = cls; type != null && type != Object.class; type = type.getSuperclass()) {
            try {
                for (Method method : type.getDeclaredMethods()) {
                    String name = method.getName();
                    if ("beginSynergy".equals(name) || "endSynergy".equals(name)
                            || "turnOffBacklight".equals(name)) {
                        methods.add(method);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            for (Method method : cls.getMethods()) {
                String name = method.getName();
                if ("beginSynergy".equals(name) || "endSynergy".equals(name)
                        || "turnOffBacklight".equals(name)) {
                    methods.add(method);
                }
            }
        } catch (Throwable ignored) {
        }
        for (Method method : methods) {
            String key = method.getDeclaringClass().getName() + "#" + method.getName()
                    + "/" + method.getParameterCount();
            synchronized (LOCK) {
                if (HOOKED_MANAGER_METHODS.contains(key)) continue;
                HOOKED_MANAGER_METHODS.add(key);
            }
            try {
                method.setAccessible(true);
                module.hook(method).intercept(chain -> {
                    String name = method.getName();
                    if ("beginSynergy".equals(name)) {
                        Object result = chain.proceed();
                        updateSession(true, "beginSynergy");
                        return result;
                    }
                    if ("endSynergy".equals(name)) {
                        updateSession(false, "endSynergy");
                        return chain.proceed();
                    }
                    // turnOffBacklight: keep the (hidden) inner display lit while mirroring
                    if (applied && cachedEnabled) {
                        Log.i(TAG, "[flip] blocked turnOffBacklight while inner mirror active");
                        return 0;
                    }
                    return chain.proceed();
                });
                Log.i(TAG, "[flip-ok] hooked " + key);
            } catch (Throwable error) {
                Log.w(TAG, "[flip-fail] hook " + key + ": " + error);
            }
        }
    }

    private static void updateSession(boolean active, String reason) {
        boolean changed = sessionActive != active;
        sessionActive = active;
        if (changed) {
            Log.i(TAG, "[flip] session=" + active + " via " + reason);
        }
        Handler handler = mainHandler;
        if (handler != null) handler.post(FlipMirrorHooks::tick);
    }

    private static void start(Context context) {
        if (context == null || started) return;
        synchronized (LOCK) {
            if (started) return;
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
            mainHandler = new Handler(Looper.getMainLooper());
            started = true;
            mainHandler.post(() -> {
                registerStateReceiver(appContext);
                mainHandler.postDelayed(WATCHDOG, 1500L);
            });
            Log.i(TAG, "[flip] controller started");
        }
    }

    private static void registerStateReceiver(Context context) {
        try {
            IntentFilter filter = new IntentFilter(ACTION_MIRROR_STATE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(stateReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(stateReceiver, filter);
            }
            Log.i(TAG, "[flip] MIRROR_STATE_CHANGED receiver registered");
        } catch (Throwable error) {
            Log.e(TAG, "[flip] register receiver failed: " + error, error);
        }
    }

    private static final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            boolean connected = intent.getBooleanExtra("connect_state", false);
            int type = intent.getIntExtra("connect_type", -1);
            Log.i(TAG, "[flip] MIRROR_STATE_CHANGED connect=" + connected + " type=" + type);
            updateSession(connected, "broadcast");
        }
    };

    private static final Runnable WATCHDOG = new Runnable() {
        @Override
        public void run() {
            try {
                tick();
            } catch (Throwable error) {
                Log.w(TAG, "[flip] watchdog tick failed", error);
            }
            Handler handler = mainHandler;
            if (handler != null) handler.postDelayed(this, TICK_MS);
        }
    };

    private static void tick() {
        Context ctx = appContext;
        if (ctx == null) return;
        long now = SystemClock.elapsedRealtime();
        if (!enableChecked || now - lastEnableCheckMs > CONFIG_CHECK_MS) {
            cachedEnabled = BridgeClient.isFlipAutoInnerEnabled(ctx);
            lastEnableCheckMs = now;
            enableChecked = true;
        }
        if (!sessionActive || !cachedEnabled) {
            if (applied) restore(ctx, !sessionActive ? "session-ended" : "disabled");
            return;
        }
        if (!applied) {
            if (isPhysicallyFolded(ctx)) {
                apply(ctx);
            }
        } else {
            keepScreenAwake(ctx);
        }
    }

    private static boolean isPhysicallyFolded(Context ctx) {
        try {
            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            if (dm == null) return false;
            Display display = dm.getDisplay(Display.DEFAULT_DISPLAY);
            if (display == null) return false;
            DisplayMetrics metrics = new DisplayMetrics();
            display.getRealMetrics(metrics);
            int maxEdge = Math.max(metrics.widthPixels, metrics.heightPixels);
            return maxEdge > 0 && maxEdge < COVER_SCREEN_MAX_EDGE;
        } catch (Throwable error) {
            Log.w(TAG, "[flip] fold detection failed: " + error);
            return false;
        }
    }

    private static void apply(Context ctx) {
        if (applied) return;
        boolean requested = requestInnerState(ctx);
        if (!requested) {
            Log.w(TAG, "[flip] request device_state=3 failed, staying on cover screen");
            return;
        }
        applied = true;
        appliedAtMs = SystemClock.elapsedRealtime();
        dimScreen(ctx);
        acquireKeepAwake(ctx);
        Log.i(TAG, "[flip] folded + mirror active -> switched to inner screen");
    }

    private static void restore(Context ctx, String reason) {
        if (!applied && !brightnessSaved) return;
        applied = false;
        cancelInnerState();
        restoreBrightness(ctx);
        releaseKeepAwake();
        Log.i(TAG, "[flip] restored cover screen (" + reason + ")");
    }

    private static boolean requestInnerState(Context ctx) {
        usedCmdFallback = false;
        try {
            Class<?> globalCls = Class.forName("android.hardware.devicestate.DeviceStateManagerGlobal");
            Method getInstance = globalCls.getDeclaredMethod("getInstance");
            getInstance.setAccessible(true);
            Object global = getInstance.invoke(null);
            if (global != null) {
                Class<?> requestCls = Class.forName("android.hardware.devicestate.DeviceStateRequest");
                Method newBuilder = requestCls.getDeclaredMethod("newBuilder", int.class);
                newBuilder.setAccessible(true);
                Object builder = newBuilder.invoke(null, STATE_OPENED);
                try {
                    Method setFlags = builder.getClass().getDeclaredMethod("setFlags", int.class);
                    setFlags.setAccessible(true);
                    setFlags.invoke(builder, 1); // FLAG_CANCEL_WHEN_BASE_CHANGES
                } catch (Throwable ignored) {
                }
                Method build = builder.getClass().getDeclaredMethod("build");
                build.setAccessible(true);
                Object request = build.invoke(builder);

                Class<?> callbackCls = Class.forName(
                        "android.hardware.devicestate.DeviceStateRequest$Callback");
                Object callback = Proxy.newProxyInstance(callbackCls.getClassLoader(),
                        new Class<?>[]{callbackCls}, (proxy, method, args) -> {
                            if ("onRequestCanceled".equals(method.getName())) {
                                handleRequestCanceled();
                                return null;
                            }
                            if ("hashCode".equals(method.getName())) {
                                return System.identityHashCode(proxy);
                            }
                            if ("equals".equals(method.getName())) {
                                return args != null && args.length > 0 && proxy == args[0];
                            }
                            if ("toString".equals(method.getName())) {
                                return "MiLinkBridgeFlipDeviceStateCallback";
                            }
                            return null;
                        });
                Executor executor = mainHandler != null ? mainHandler::post : Runnable::run;
                Method requestState = globalCls.getDeclaredMethod(
                        "requestState", requestCls, Executor.class, callbackCls);
                requestState.setAccessible(true);
                requestState.invoke(global, request, executor, callback);
                Log.i(TAG, "[flip] DeviceStateManagerGlobal.requestState(3) applied");
                return true;
            }
        } catch (Throwable error) {
            Log.d(TAG, "[flip] in-process requestState failed, fallback cmd: " + error);
        }
        usedCmdFallback = true;
        return runDeviceStateCmd("state", String.valueOf(STATE_OPENED));
    }

    private static void cancelInnerState() {
        if (usedCmdFallback) {
            runDeviceStateCmd("reset");
            usedCmdFallback = false;
            return;
        }
        try {
            Class<?> globalCls = Class.forName("android.hardware.devicestate.DeviceStateManagerGlobal");
            Method getInstance = globalCls.getDeclaredMethod("getInstance");
            getInstance.setAccessible(true);
            Object global = getInstance.invoke(null);
            if (global != null) {
                Method cancel = globalCls.getDeclaredMethod("cancelStateRequest");
                cancel.setAccessible(true);
                cancel.invoke(global);
            }
        } catch (Throwable error) {
            Log.w(TAG, "[flip] cancelStateRequest failed: " + error);
        }
    }

    private static void handleRequestCanceled() {
        long elapsed = SystemClock.elapsedRealtime() - appliedAtMs;
        Log.i(TAG, "[flip] DeviceStateRequest canceled by base change (elapsed=" + elapsed + "ms)");
        if (applied && elapsed > 500L) {
            restore(appContext, "physical-unfold");
        }
    }

    private static boolean runDeviceStateCmd(String... args) {
        try {
            String[] cmd = new String[args.length + 2];
            cmd[0] = "cmd";
            cmd[1] = "device_state";
            System.arraycopy(args, 0, cmd, 2, args.length);
            Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            boolean finished = process.waitFor(1500L, java.util.concurrent.TimeUnit.MILLISECONDS);
            int code = finished ? process.exitValue() : -1;
            Log.i(TAG, "[flip] cmd device_state " + String.join(" ", args) + " -> " + code);
            return code == 0;
        } catch (Throwable error) {
            Log.w(TAG, "[flip] cmd device_state failed: " + error);
            return false;
        }
    }

    private static void dimScreen(Context ctx) {
        try {
            if (!brightnessSaved) {
                savedBrightnessMode = Settings.System.getInt(
                        ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 1);
                savedBrightness = Settings.System.getInt(
                        ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 80);
                savedBrightnessFloat = Settings.System.getFloat(
                        ctx.getContentResolver(), "screen_brightness_float", 0.3f);
                brightnessSaved = true;
            }
            Settings.System.putInt(ctx.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
            Settings.System.putFloat(ctx.getContentResolver(), "screen_brightness_float", 0.0f);
            Settings.System.putInt(ctx.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 1);
        } catch (Throwable error) {
            Log.w(TAG, "[flip] dim screen failed: " + error);
        }
    }

    private static void restoreBrightness(Context ctx) {
        if (!brightnessSaved) return;
        brightnessSaved = false;
        try {
            if (ctx != null) {
                Settings.System.putInt(ctx.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS, savedBrightness);
                Settings.System.putFloat(ctx.getContentResolver(),
                        "screen_brightness_float", savedBrightnessFloat);
                Settings.System.putInt(ctx.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS_MODE, savedBrightnessMode);
            }
        } catch (Throwable error) {
            Log.w(TAG, "[flip] restore brightness failed: " + error);
        }
    }

    private static void acquireKeepAwake(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            if (keepAwakeLock == null) {
                keepAwakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                        "MiLinkBridge:flip_keepawake");
                keepAwakeLock.setReferenceCounted(false);
            }
            keepAwakeLock.acquire();
            if (screenWakeLock == null) {
                screenWakeLock = pm.newWakeLock(0x10000000 | 0x0000000A,
                        "MiLinkBridge:flip_wake");
                screenWakeLock.setReferenceCounted(false);
            }
            try {
                // PowerManager.wakeUp is a hidden API in the public SDK.
                Method wakeUp = PowerManager.class.getMethod(
                        "wakeUp", long.class, String.class);
                wakeUp.invoke(pm, SystemClock.uptimeMillis(), "MiLinkBridge:flip");
            } catch (Throwable ignored) {
            }
            screenWakeLock.acquire(12000L);
            lastScreenWakeMs = SystemClock.elapsedRealtime();
        } catch (Throwable error) {
            Log.w(TAG, "[flip] acquire wake lock failed: " + error);
        }
    }

    private static void keepScreenAwake(Context ctx) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastScreenWakeMs < 8000L) return;
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null && screenWakeLock != null) {
                screenWakeLock.acquire(12000L);
                lastScreenWakeMs = now;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void releaseKeepAwake() {
        try {
            if (screenWakeLock != null && screenWakeLock.isHeld()) screenWakeLock.release();
        } catch (Throwable ignored) {
        }
        try {
            if (keepAwakeLock != null && keepAwakeLock.isHeld()) keepAwakeLock.release();
        } catch (Throwable ignored) {
        }
        lastScreenWakeMs = 0;
    }
}