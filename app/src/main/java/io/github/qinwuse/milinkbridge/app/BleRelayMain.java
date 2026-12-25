package io.github.qinwuse.milinkbridge.app;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

/**
 * Shell-uid helper (launched through root as uid 2000) that opens a temporary
 * BLE GATT connection to the paired iPhone. It wakes the Bluetooth LE ACL when
 * HyperOS drops MiLink during a call, allowing {@code com.milink.service}'s
 * own GATT client to reconnect without rebooting Bluetooth or force-stopping
 * the MiLink service. The helper releases the connection after 20 seconds.
 */
public final class BleRelayMain {
    private static final String TAG = "BLE_RELAY";
    private static final String PID_FILE = "/data/local/tmp/milinkbridge_ble.pid";
    private static final int TRANSPORT_LE = 2;
    private static final UUID HFP_AG_UUID = UUID.fromString("0000111f-0000-1000-8000-00805f9b34fb");

    private BleRelayMain() {
    }

    public static void main(String[] args) {
        Looper.prepareMainLooper();
        try {
            writePid();
            long durationMs = 20_000L;
            if (args != null && args.length > 1) {
                try {
                    durationMs = Math.max(5_000L, Math.min(60_000L, Long.parseLong(args[1].trim())));
                } catch (Throwable ignored) {
                }
            }
            Context context = initContext();
            Object adapter = initAdapter(context);
            BluetoothDevice target = resolveTarget(adapter, args != null && args.length > 0 ? args[0] : null);
            if (target == null) {
                log("NO_TARGET paired iPhone not found");
                cleanup();
                return;
            }
            log("TARGET " + target.getAddress() + " name=" + safeName(target) + " duration=" + durationMs);
            Handler handler = new Handler(Looper.getMainLooper());
            final BluetoothGatt[] holder = new BluetoothGatt[1];
            BluetoothGattCallback callback = new BluetoothGattCallback() {
                @Override
                public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
                    log("GATT_STATE status=" + status + " state=" + newState);
                }
            };
            try {
                BluetoothGatt gatt = target.connectGatt(context, false, callback, TRANSPORT_LE);
                holder[0] = gatt;
                log("CONNECT_GATT " + (gatt != null ? "ok" : "null"));
            } catch (Throwable error) {
                log("CONNECT_GATT_FAIL " + error);
            }
            handler.postDelayed(() -> {
                try {
                    BluetoothGatt gatt = holder[0];
                    if (gatt != null) {
                        gatt.disconnect();
                        gatt.close();
                    }
                    log("RELEASE");
                } catch (Throwable error) {
                    log("RELEASE_FAIL " + error);
                } finally {
                    cleanup();
                    System.exit(0);
                }
            }, durationMs);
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

    private static BluetoothDevice resolveTarget(Object adapter, String mac) throws Exception {
        @SuppressWarnings("unchecked")
        Set<BluetoothDevice> bonded = (Set<BluetoothDevice>)
                adapter.getClass().getMethod("getBondedDevices").invoke(adapter);
        BluetoothDevice fallback = null;
        for (BluetoothDevice device : bonded) {
            if (device.getBondState() != BluetoothDevice.BOND_BONDED) continue;
            if (mac != null && !mac.trim().isEmpty()
                    && mac.trim().equalsIgnoreCase(device.getAddress())) {
                return device;
            }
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

    private static void writePid() {
        try (FileOutputStream fos = new FileOutputStream(PID_FILE, false)) {
            fos.write((android.os.Process.myPid() + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable error) {
            log("PID_WRITE_FAIL " + error);
        }
    }

    private static void cleanup() {
        try {
            new File(PID_FILE).delete();
        } catch (Throwable ignored) {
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

    private static void log(String message) {
        System.out.println(TAG + " " + message);
        System.out.flush();
    }
}