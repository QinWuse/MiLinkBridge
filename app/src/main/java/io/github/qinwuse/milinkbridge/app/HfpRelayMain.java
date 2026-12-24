package io.github.qinwuse.milinkbridge.app;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Shell-uid helper (launched through root as uid 2000) that keeps an HFP
 * Client (Hands-Free unit) connection to the paired iPhone and writes a
 * trigger file while call audio is routed to this Xiaomi phone.
 *
 * <p>The Bluetooth process runs as uid 1002, so the HFP Client profile is
 * enabled by the LSPosed hooks in {@code HfpClientHooks}. This helper only
 * drives the public Bluetooth profile proxy as the shell user, the same way
 * Android's own headset-client test tools do.
 */
public final class HfpRelayMain {
    private static final String TAG = "HFP_RELAY";
    private static final int PROFILE_HEADSET_CLIENT = 16;
    private static final String TRIGGER_FILE = "/data/local/tmp/milinkbridge_callrec.trigger";
    private static final String STOP_FILE = "/data/local/tmp/milinkbridge_hfp.stop";
    private static final String PID_FILE = "/data/local/tmp/milinkbridge_hfp.pid";
    private static final UUID HFP_AG_UUID = UUID.fromString("0000111f-0000-1000-8000-00805f9b34fb");

    private static volatile Object proxy;
    private static volatile BluetoothDevice target;

    private HfpRelayMain() {
    }

    public static void main(String[] args) {
        Looper.prepareMainLooper();
        try {
            writePid();
            new File(STOP_FILE).delete();
            new File(TRIGGER_FILE).delete();

            Context context = initContext();
            Object adapter = initAdapter(context);
            target = findTarget(adapter);
            if (target == null) {
                log("NO_TARGET bonded iPhone with HFP AG UUID not found");
                cleanup();
                return;
            }
            log("TARGET " + target.getAddress() + " name=" + safeName(target));
            bindProfile(context, adapter);

            Thread worker = new Thread(HfpRelayMain::loop, "mlb-hfp-relay");
            worker.setDaemon(true);
            worker.start();
            Looper.loop();
        } catch (Throwable error) {
            log("FATAL " + error);
            cleanup();
            System.exit(1);
        }
    }

    private static Context initContext() throws Exception {
        Class<?> activityThread = Class.forName("android.app.ActivityThread");
        Object thread = activityThread.getMethod("systemMain").invoke(null);
        Context system = (Context) activityThread.getMethod("getSystemContext").invoke(thread);
        return system.createPackageContext("com.android.shell", 0);
    }

    private static Object initAdapter(Context context) throws Exception {
        Class<?> fw = Class.forName("android.bluetooth.BluetoothFrameworkInitializer");
        Class<?> smCls = Class.forName("android.os.BluetoothServiceManager");
        if (fw.getMethod("getBluetoothServiceManager").invoke(null) == null) {
            fw.getMethod("setBluetoothServiceManager", smCls)
                    .invoke(null, smCls.getConstructor().newInstance());
        }
        Object bm = context.getSystemService("bluetooth");
        return bm.getClass().getMethod("getAdapter").invoke(bm);
    }

    private static BluetoothDevice findTarget(Object adapter) throws Exception {
        @SuppressWarnings("unchecked")
        Set<BluetoothDevice> bonded = (Set<BluetoothDevice>)
                adapter.getClass().getMethod("getBondedDevices").invoke(adapter);
        BluetoothDevice fallback = null;
        for (BluetoothDevice device : bonded) {
            if (device.getBondState() != BluetoothDevice.BOND_BONDED) continue;
            String name = device.getName() == null ? "" : device.getName();
            if (name.toLowerCase().contains("watch")) continue;
            android.os.ParcelUuid[] uuids = device.getUuids();
            boolean hasHfpAg = false;
            if (uuids != null) {
                for (android.os.ParcelUuid parcelUuid : uuids) {
                    if (parcelUuid != null && HFP_AG_UUID.equals(parcelUuid.getUuid())) {
                        hasHfpAg = true;
                        break;
                    }
                }
            }
            if (hasHfpAg) return device;
            if (fallback == null && name.toLowerCase().contains("iphone")) fallback = device;
        }
        return fallback;
    }

    private static void bindProfile(Context context, Object adapter) throws Exception {
        Class<?> listenerCls = Class.forName("android.bluetooth.BluetoothProfile$ServiceListener");
        Object listener = Proxy.newProxyInstance(listenerCls.getClassLoader(), new Class<?>[]{listenerCls},
                (p, method, args) -> {
                    String name = method.getName();
                    if ("onServiceConnected".equals(name) && args != null && args.length >= 2
                            && Integer.valueOf(PROFILE_HEADSET_CLIENT).equals(args[0])) {
                        proxy = args[1];
                        log("PROXY_CONNECTED " + proxy.getClass().getName());
                    } else if ("onServiceDisconnected".equals(name)) {
                        proxy = null;
                        log("PROXY_DISCONNECTED");
                    }
                    return null;
                });
        boolean ok = (Boolean) adapter.getClass()
                .getMethod("getProfileProxy", Context.class, listenerCls, int.class)
                .invoke(adapter, context, listener, PROFILE_HEADSET_CLIENT);
        log("GET_PROXY " + ok);
    }

    private static void loop() {
        long deadline = System.currentTimeMillis() + 15000;
        while (proxy == null && System.currentTimeMillis() < deadline) {
            sleep(200);
        }
        if (proxy == null) {
            log("NO_PROXY profile service not available");
            exitAfterDisconnect();
            return;
        }
        long lastConnectAt = 0;
        long lastPolicyFixAt = 0;
        long lastAudioRequestAt = 0;
        int lastState = Integer.MIN_VALUE;
        int lastAudio = Integer.MIN_VALUE;
        int lastCalls = -1;
        boolean lastTrigger = false;
        Method getState;
        Method getPolicy;
        Method connect;
        Method setPolicy = null;
        Method disconnect;
        Method getAudioState;
        Method getCurrentCalls;
        Method connectAudio;
        try {
            getState = proxy.getClass().getMethod("getConnectionState", BluetoothDevice.class);
            getPolicy = tryMethod(proxy.getClass(), "getConnectionPolicy", BluetoothDevice.class);
            connect = proxy.getClass().getMethod("connect", BluetoothDevice.class);
            disconnect = tryMethod(proxy.getClass(), "disconnect", BluetoothDevice.class);
            getAudioState = proxy.getClass().getMethod("getAudioState", BluetoothDevice.class);
            getCurrentCalls = proxy.getClass().getMethod("getCurrentCalls", BluetoothDevice.class);
            connectAudio = tryMethod(proxy.getClass(), "connectAudio", BluetoothDevice.class);
            setPolicy = tryMethod(proxy.getClass(), "setConnectionPolicy", BluetoothDevice.class, int.class);
        } catch (Throwable error) {
            log("METHOD_ERROR " + error);
            exitAfterDisconnect();
            return;
        }

        while (!new File(STOP_FILE).exists()) {
            Object p = proxy;
            if (p == null) {
                log("PROXY_LOST_EXIT");
                break;
            }
            try {
                int state = (Integer) getState.invoke(p, target);
                int policy = -1;
                if (getPolicy != null) {
                    try {
                        policy = (Integer) getPolicy.invoke(p, target);
                    } catch (Throwable ignored) {
                    }
                }
                if (state != 2) {
                    if (lastTrigger) {
                        setTrigger(false);
                        lastTrigger = false;
                    }
                    long now = System.currentTimeMillis();
                    if (policy != -1 && policy != 100 && setPolicy != null
                            && now - lastPolicyFixAt > 15000) {
                        try {
                            setPolicy.invoke(p, target, 100);
                            lastPolicyFixAt = now;
                            log("POLICY_SET 100 was=" + policy);
                        } catch (Throwable error) {
                            log("POLICY_SET_FAIL " + error);
                        }
                    }
                    if (now - lastConnectAt > 8000) {
                        lastConnectAt = now;
                        try {
                            Object result = connect.invoke(p, target);
                            log("CONNECT state=" + state + " policy=" + policy + " r=" + result);
                        } catch (Throwable error) {
                            log("CONNECT_FAIL " + error);
                        }
                    }
                    if (state != lastState) {
                        log("STATE " + state + " policy=" + policy);
                        lastState = state;
                    }
                } else {
                    if (state != lastState) {
                        log("STATE 2 policy=" + policy);
                        lastState = state;
                    }
                    int audio = -1;
                    try {
                        audio = (Integer) getAudioState.invoke(p, target);
                    } catch (Throwable error) {
                        log("AUDIO_STATE_FAIL " + error);
                    }
                    List<?> calls = null;
                    try {
                        calls = (List<?>) getCurrentCalls.invoke(p, target);
                    } catch (Throwable error) {
                        log("CALLS_FAIL " + error);
                    }
                    int callCount = calls == null ? -1 : calls.size();
                    // Like a Bluetooth band, request the HFP audio path once a call is active
                    // so the call and system recorder run on the Xiaomi phone.
                    if (audio == 0 && callCount == 1 && connectAudio != null
                            && System.currentTimeMillis() - lastAudioRequestAt > 5000) {
                        try {
                            Object call = calls != null ? calls.get(0) : null;
                            if (call != null) {
                                Method callStateMethod = call.getClass().getMethod("getState");
                                Object callState = callStateMethod.invoke(call);
                                if (Integer.valueOf(0).equals(callState)) {
                                    lastAudioRequestAt = System.currentTimeMillis();
                                    Object result = connectAudio.invoke(p, target);
                                    log("AUTO_AUDIO r=" + result);
                                }
                            }
                        } catch (Throwable error) {
                            log("AUTO_AUDIO_FAIL " + error);
                        }
                    }
                    boolean active = audio == 2 && callCount > 0;
                    if (active != lastTrigger) {
                        setTrigger(active);
                        log("TRIGGER " + (active ? "ON" : "OFF")
                                + " audio=" + audio + " calls=" + callCount);
                        lastTrigger = active;
                    } else if (audio != lastAudio || callCount != lastCalls) {
                        log("STATE audio=" + audio + " calls=" + callCount
                                + " trigger=" + (active ? "on" : "off"));
                    }
                    lastAudio = audio;
                    lastCalls = callCount;
                }
            } catch (Throwable error) {
                log("LOOP_ERROR " + error);
                sleep(1000);
            }
            sleep(400);
        }
        setTrigger(false);
        Object q = proxy;
        if (disconnect != null && q != null) {
            try {
                disconnect.invoke(q, target);
                log("DISCONNECT_SENT");
            } catch (Throwable error) {
                log("DISCONNECT_FAIL " + error);
            }
        }
        exitAfterDisconnect();
    }

    private static void exitAfterDisconnect() {
        cleanup();
        System.exit(0);
    }

    private static void cleanup() {
        setTrigger(false);
        new File(PID_FILE).delete();
    }

    private static void setTrigger(boolean on) {
        try {
            File file = new File(TRIGGER_FILE);
            if (on) {
                try (FileOutputStream fos = new FileOutputStream(file, false)) {
                    fos.write("1".getBytes(StandardCharsets.UTF_8));
                }
            } else if (file.exists()) {
                file.delete();
            }
        } catch (Throwable error) {
            log("TRIGGER_IO " + error);
        }
    }

    private static void writePid() {
        try (FileOutputStream fos = new FileOutputStream(PID_FILE, false)) {
            fos.write((android.os.Process.myPid() + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable error) {
            log("PID_WRITE_FAIL " + error);
        }
    }

    private static Method tryMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getMethod(name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String safeName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name == null ? "" : name;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static void log(String message) {
        System.out.println(TAG + " " + message);
        System.out.flush();
    }
}