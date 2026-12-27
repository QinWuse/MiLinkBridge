package io.github.qinwuse.milinkbridge.xposed;

import android.app.Application;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.content.ContentValues;
import android.content.Context;
import android.util.Log;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.qinwuse.milinkbridge.data.BridgeContract;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Observes the MiLink process's own BluetoothGatt connections.
 *
 * <p>Android 16 (HyperOS 3) no longer prints active {@code Connection(connId...)}
 * rows in {@code dumpsys bluetooth_manager}'s GATT dump, so the old root-side
 * awk parser always reports zero. The GATT callback lives in the MiLink
 * process itself, so hooking it gives the real connection state on both
 * Android 16 and Android 17 without depending on the dump format.
 */
final class ConnectionHooks {
    private static final String TAG = "MiLinkBridge";
    static final int HOOK_COUNT = 1;

    private static final Map<String, String> CONNECTED = new ConcurrentHashMap<>();
    private static volatile Context appContext;
    private static volatile boolean initialized;
    private static volatile String processName = "";
    private static volatile String lastState = "";
    private static volatile long stateChangedAt;
    private static volatile Field gattOuterField;
    private static volatile ScheduledExecutorService refresher;

    private ConnectionHooks() {
    }

    static int install(XposedModule module, ClassLoader cl) {
        try {
            Context ctx = currentApplication();
            if (ctx != null) attachContext(ctx);
            String proc = Application.getProcessName();
            if (proc != null && !proc.isEmpty()) processName = proc;
        } catch (Throwable ignored) {
        }

        try {
            Method callback = findConnectionCallback(cl);
            module.hook(callback).intercept(chain -> {
                try {
                    handleCallback(chain);
                } catch (Throwable error) {
                    Log.w(TAG, "[gatt] connection callback handling failed: " + error);
                }
                return chain.proceed();
            });
            Log.i(TAG, "[hook-ok] GATT-conn -> " + callback.getDeclaringClass().getName()
                    + "#" + callback.getName() + "(" + callback.getParameterCount() + " args)");
            return 1;
        } catch (Throwable error) {
            Log.e(TAG, "[hook-fail] GATT-conn -> onClientConnectionState : " + error, error);
            return 0;
        }
    }

    /** Supplies the MiLink Application context once the host app is ready. */
    static void attachContext(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        appContext = app;
        try {
            BridgeClient.attachHostContext(app);
        } catch (Throwable ignored) {
        }
        if (initialized) {
            publish(System.currentTimeMillis());
        }
        ensureRefresher();
    }

    /**
     * Android's BluetoothGatt registers an anonymous IBluetoothGattCallback.Stub
     * whose onClientConnectionState(int status, int clientIf, boolean connected,
     * String address) is called for every GATT connect/disconnect. The anonymous
     * class name is normally BluetoothGatt$1, but scan a few slots for safety.
     */
    private static Method findConnectionCallback(ClassLoader cl) throws Exception {
        for (int i = 1; i <= 16; i++) {
            try {
                Class<?> type = Class.forName("android.bluetooth.BluetoothGatt$" + i, false, cl);
                for (Method method : type.getDeclaredMethods()) {
                    if (!"onClientConnectionState".equals(method.getName())) continue;
                    Class<?>[] params = method.getParameterTypes();
                    if (params.length != 4) continue;
                    if (params[0] != int.class || params[1] != int.class
                            || params[2] != boolean.class || params[3] != String.class) continue;
                    method.setAccessible(true);
                    return method;
                }
            } catch (ClassNotFoundException ignored) {
            } catch (Throwable ignored) {
            }
        }
        throw new NoSuchMethodException("BluetoothGatt onClientConnectionState(int,int,boolean,String)");
    }

    private static void handleCallback(XposedInterface.Chain chain) {
        Object callback = chain.getThisObject();
        Object arg0 = chain.getArg(0);
        Object arg1 = chain.getArg(1);
        Object arg2 = chain.getArg(2);
        Object arg3 = chain.getArg(3);
        if (!(arg1 instanceof Number) || !(arg2 instanceof Boolean)) return;
        int clientIf = ((Number) arg1).intValue();
        boolean connected = (Boolean) arg2;
        String address = arg3 == null ? "" : String.valueOf(arg3);
        String name = resolveDeviceName(callback);
        String key = clientIf + "|" + address;

        if (!initialized) initialized = true;
        if (connected) {
            if (isWatchName(name)) {
                CONNECTED.remove(key);
            } else {
                CONNECTED.put(key, name == null ? "" : name);
            }
        } else {
            CONNECTED.remove(key);
        }

        String state = CONNECTED.isEmpty() ? "0" : "1";
        long now = System.currentTimeMillis();
        boolean stateChanged = !state.equals(lastState);
        if (stateChanged || !connected) {
            lastState = state;
            stateChangedAt = now;
        }
        Log.i(TAG, "[gatt] event status=" + arg0 + " clientIf=" + clientIf
                + " connected=" + connected + " address=" + address
                + " name=" + (name == null ? "" : name)
                + " active=" + CONNECTED.size() + " state=" + state);

        Context ctx = appContext;
        if (ctx == null) {
            ctx = currentApplication();
            if (ctx != null) attachContext(ctx);
        }
        if (ctx != null) {
            ensureRefresher();
            publish(now);
        }
    }

    private static boolean isWatchName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("watch");
    }

    /** Reads the BluetoothDevice behind this BluetoothGatt callback stub. */
    private static String resolveDeviceName(Object callbackStub) {
        if (callbackStub == null) return "";
        try {
            Object gatt = null;
            Field outer = gattOuterField;
            if (outer == null || outer.getDeclaringClass() != callbackStub.getClass()) {
                for (Field candidate : callbackStub.getClass().getDeclaredFields()) {
                    if (candidate.getType() == BluetoothGatt.class) {
                        candidate.setAccessible(true);
                        outer = candidate;
                        gattOuterField = candidate;
                        break;
                    }
                }
            }
            if (outer != null) gatt = outer.get(callbackStub);
            if (!(gatt instanceof BluetoothGatt bg)) return "";
            BluetoothDevice device = bg.getDevice();
            if (device == null) return "";
            try {
                String name = device.getName();
                if (name != null && !name.isEmpty()) return name;
            } catch (Throwable ignored) {
            }
            String address = device.getAddress();
            return address == null ? "" : address;
        } catch (Throwable error) {
            Log.w(TAG, "[gatt] resolve device failed: " + error);
            return "";
        }
    }

    private static void ensureRefresher() {
        if (refresher != null) return;
        synchronized (ConnectionHooks.class) {
            if (refresher != null) return;
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "MB-GattState");
                thread.setDaemon(true);
                return thread;
            });
            scheduler.scheduleWithFixedDelay(() -> {
                try {
                    if (initialized && appContext != null) {
                        publish(System.currentTimeMillis());
                    }
                } catch (Throwable ignored) {
                }
            }, 20, 20, TimeUnit.SECONDS);
            refresher = scheduler;
        }
    }

    private static void publish(long now) {
        Context ctx = appContext;
        if (ctx == null || !initialized) return;
        String state = CONNECTED.isEmpty() ? "0" : "1";
        String proc = processName;
        if (proc == null) proc = "";
        try {
            ContentValues values = new ContentValues();
            values.put(BridgeContract.gattStateKey(proc), state);
            values.put(BridgeContract.gattUpdatedKey(proc), String.valueOf(now));
            values.put(BridgeContract.gattChangedKey(proc),
                    String.valueOf(stateChangedAt > 0 ? stateChangedAt : now));
            ctx.getContentResolver().update(BridgeContract.URI_STATUS, values, null, null);
        } catch (Throwable error) {
            Log.w(TAG, "[gatt] publish state failed: " + error);
        }
        writeStateFile(ctx, "milinkbridge_gatt.state", state + " " + (now / 1000L));
    }

    /**
     * The root guard script reads this tiny file (internal + external copy) so
     * Android 16 does not mistake a missing dumpsys GATT block for a disconnect.
     */
    private static void writeStateFile(Context ctx, String fileName, String content) {
        try {
            writeAtomic(new File(ctx.getFilesDir(), fileName), content);
        } catch (Throwable ignored) {
        }
        try {
            File external = ctx.getExternalFilesDir(null);
            if (external != null) writeAtomic(new File(external, fileName), content);
        } catch (Throwable ignored) {
        }
    }

    private static void writeAtomic(File target, String content) {
        try {
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            File temp = new File(target.getParentFile(), target.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            if (!temp.renameTo(target)) {
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                temp.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private static Context currentApplication() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method current = activityThread.getDeclaredMethod("currentApplication");
            Object app = current.invoke(null);
            return app instanceof Context ? (Context) app : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}