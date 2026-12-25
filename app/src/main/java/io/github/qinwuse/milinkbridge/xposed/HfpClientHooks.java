package io.github.qinwuse.milinkbridge.xposed;

import android.content.ContentValues;
import android.content.Context;
import android.os.Message;
import android.provider.Settings;
import android.util.Log;

import io.github.libxposed.api.XposedModule;
import io.github.qinwuse.milinkbridge.data.BridgeContract;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Hooks inside {@code com.android.bluetooth} that enable the Hands-Free (HFP
 * Client) role for the paired iPhone and let call audio be routed to this
 * Xiaomi phone. Once routed, the root-side recorder captures the call.
 *
 * <p>On HyperOS the HFP Client profile is compiled into Bluetooth but disabled
 * by the {@code bluetooth.profile.hfp.hf.enabled} sysprop. Enabling the
 * profile through {@code Config} and the built-in state-machine flag is the
 * same mechanism used by dedicated Xiaomi-iPhone call relay modules, kept
 * here inside MiLinkBridge with a small, self-contained adapter.
 */
final class HfpClientHooks {
    private static final String TAG = "MiLinkBridge";
    private static final String BT_PACKAGE = "com.android.bluetooth";
    private static final String HFP_CLIENT_SERVICE = "com.android.bluetooth.hfpclient.HeadsetClientService";
    private static final String HFP_STATE_MACHINE = "com.android.bluetooth.hfpclient.HeadsetClientStateMachine";
    private static final String HFP_CONNECTED = "com.android.bluetooth.hfpclient.HeadsetClientStateMachine$Connected";
    private static final String HFP_CALL = "com.android.bluetooth.hfpclient.HfpClientCall";
    private static final String STACK_EVENT = "com.android.bluetooth.hfpclient.StackEvent";
    private static final String CONFIG = "com.android.bluetooth.btservice.Config";
    private static final String CALL_RECORD_KEY = "milinkbridge_call_record_enabled";
    private static final int PROFILE_HEADSET_CLIENT = 16;

    static final int HOOK_COUNT = 6;

    private static volatile Context appContext;
    private static volatile long lastEnabledCheck;
    private static volatile boolean lastEnabled;
    private static volatile long lastHfpStatePublish;
    private static volatile String lastHfpState;

    private HfpClientHooks() {
    }

    private static Context currentApplication() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object value = activityThread.getMethod("currentApplication").invoke(null);
            return value instanceof Context c ? c : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean isEnabled() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastEnabledCheck < 1000L) return lastEnabled;
        lastEnabledCheck = now;
        try {
            Context context = appContext != null ? appContext : currentApplication();
            if (context != null) appContext = context;
            if (context == null) return lastEnabled;
            lastEnabled = Settings.Global.getInt(context.getContentResolver(), CALL_RECORD_KEY, 0) == 1;
        } catch (Throwable error) {
            Log.w(TAG, "[hfp] read gate failed: " + error);
        }
        return lastEnabled;
    }

    static int install(XposedModule module, ClassLoader cl) {
        int ok = 0;
        try {
            appContext = currentApplication();
        } catch (Throwable ignored) {
        }
        ok += hookProfileEnabled(module, cl);
        ok += hookConfig(module, cl);
        ok += hookSupportedProfiles(module, cl);
        ok += hookStateMachine(module, cl);
        ok += hookHfpStateTransitions(module, cl);
        Log.i(TAG, "[hfp] Bluetooth hooks installed: " + ok + "/" + HOOK_COUNT);
        return ok;
    }

    /** Make HeadsetClientService report itself enabled so the BT adapter starts it. */
    private static int hookProfileEnabled(XposedModule module, ClassLoader cl) {
        try {
            Class<?> service = cl.loadClass(HFP_CLIENT_SERVICE);
            Method isEnabled = service.getDeclaredMethod("isEnabled");
            isEnabled.setAccessible(true);
            module.hook(isEnabled).intercept(chain -> {
                chain.proceed();
                return Boolean.TRUE;
            });
            Log.i(TAG, "[hfp] hook isEnabled ok");
            return 1;
        } catch (Throwable error) {
            Log.e(TAG, "[hfp] hook isEnabled failed", error);
            return 0;
        }
    }

    /** Set the HFP Client flag after Config.init() runs. */
    private static int hookConfig(XposedModule module, ClassLoader cl) {
        try {
            Class<?> config = cl.loadClass(CONFIG);
            Method init = config.getDeclaredMethod("init", Context.class);
            Method setProfileEnabled = config.getDeclaredMethod("setProfileEnabled", int.class, boolean.class);
            init.setAccessible(true);
            setProfileEnabled.setAccessible(true);
            module.hook(init).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    Object arg = chain.getArg(0);
                    if (arg instanceof Context ctx) {
                        Context app = ctx.getApplicationContext();
                        appContext = app != null ? app : ctx;
                    }
                    setProfileEnabled.invoke(null, PROFILE_HEADSET_CLIENT, true);
                    Log.i(TAG, "[hfp] Config.setProfileEnabled(HEADSET_CLIENT) applied");
                } catch (Throwable error) {
                    Log.w(TAG, "[hfp] setProfileEnabled failed: " + error);
                }
                return result;
            });
            Log.i(TAG, "[hfp] hook Config.init ok");
            return 1;
        } catch (Throwable error) {
            Log.e(TAG, "[hfp] hook Config.init failed", error);
            return 0;
        }
    }

    /** Defensive: ensure AdapterService sees profile 16 even if Config initialized early. */
    private static int hookSupportedProfiles(XposedModule module, ClassLoader cl) {
        try {
            Class<?> config = cl.loadClass(CONFIG);
            Method getSupported = config.getDeclaredMethod("getSupportedProfiles");
            getSupported.setAccessible(true);
            module.hook(getSupported).intercept(chain -> {
                Object result = chain.proceed();
                if (!(result instanceof int[] original)) return result;
                for (int id : original) {
                    if (id == PROFILE_HEADSET_CLIENT) return original;
                }
                int[] merged = java.util.Arrays.copyOf(original, original.length + 1);
                merged[original.length] = PROFILE_HEADSET_CLIENT;
                Log.i(TAG, "[hfp] getSupportedProfiles appended HEADSET_CLIENT");
                return merged;
            });
            Log.i(TAG, "[hfp] hook getSupportedProfiles ok");
            return 1;
        } catch (Throwable error) {
            Log.e(TAG, "[hfp] hook getSupportedProfiles failed", error);
            return 0;
        }
    }

    private static void publishHfpState(boolean connected, long minIntervalMs) {
        String value = connected ? "1" : "0";
        long now = android.os.SystemClock.elapsedRealtime();
        if (value.equals(lastHfpState) && now - lastHfpStatePublish < minIntervalMs) return;
        lastHfpStatePublish = now;
        lastHfpState = value;
        try {
            Context context = appContext != null ? appContext : currentApplication();
            if (context == null) return;
            appContext = context;
            ContentValues values = new ContentValues();
            values.put(BridgeContract.STATUS_HFP_CONNECTED, value);
            context.getContentResolver().update(BridgeContract.URI_STATUS, values, null, null);
        } catch (Throwable error) {
            Log.w(TAG, "[hfp] publish state failed: " + error);
        }
    }

    private static int hookHfpStateTransitions(XposedModule module, ClassLoader cl) {
        int ok = 0;
        try {
            Class<?> connected = cl.loadClass(HFP_CONNECTED);
            Method enter = connected.getDeclaredMethod("enter");
            enter.setAccessible(true);
            module.hook(enter).intercept(chain -> {
                Object result = chain.proceed();
                publishHfpState(true, 3000L);
                return result;
            });
            Log.i(TAG, "[hfp] hook Connected.enter ok");
            ok++;
        } catch (Throwable error) {
            Log.e(TAG, "[hfp] hook Connected.enter failed", error);
        }
        try {
            Class<?> connected = cl.loadClass(HFP_CONNECTED);
            Class<?> machine = cl.loadClass(HFP_STATE_MACHINE);
            Class<?> disconnected = cl.loadClass(HFP_STATE_MACHINE + "$Disconnected");
            Field discOuter = field(disconnected, "this$0");
            Field audioState = field(machine, "mAudioState");
            Method enter = disconnected.getDeclaredMethod("enter");
            enter.setAccessible(true);
            module.hook(enter).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    // HFP 音频协商失败后 mAudioState 可能停在 CONNECTING(1)，
                    // 断开重连时不会自动复位，下一次通话就再也无法请求 SCO。
                    Object outer = discOuter.get(chain.getThisObject());
                    if (outer != null) {
                        int old = audioState.getInt(outer);
                        if (old != 0) {
                            audioState.setInt(outer, 0);
                            Log.i(TAG, "[hfp] reset stale audio state=" + old);
                        }
                    }
                } catch (Throwable error) {
                    Log.w(TAG, "[hfp] reset audio state failed: " + error);
                }
                publishHfpState(false, 3000L);
                return result;
            });
            Log.i(TAG, "[hfp] hook Disconnected.enter ok");
            ok++;
        } catch (Throwable error) {
            Log.w(TAG, "[hfp] hook Disconnected.enter skipped: " + error);
        }
        return ok;
    }

    private static int hookStateMachine(XposedModule module, ClassLoader cl) {
        try {
            Class<?> connectedClass = cl.loadClass(HFP_CONNECTED);
            Class<?> machineClass = cl.loadClass(HFP_STATE_MACHINE);
            Class<?> callClass = cl.loadClass(HFP_CALL);
            Class<?> stackEventClass = cl.loadClass(STACK_EVENT);

            Field outerField = field(connectedClass, "this$0");
            Field deviceField = field(machineClass, "mDevice");
            Field acceptField = field(machineClass, "mAcceptCall");
            Field acceptThreeField = field(machineClass, "mAcceptThreeWayCall");
            Field routeAllowedField = field(machineClass, "mAudioRouteAllowed");
            Field callActiveField = field(machineClass, "mCallActive");
            Field audioStateField = field(machineClass, "mAudioState");
            Field queuedActionsField = field(machineClass, "mQueuedActions");
            Method getCurrentCalls = machineClass.getDeclaredMethod("getCurrentCalls");
            Method getCurrentHfCalls = machineClass.getDeclaredMethod("getCurrentHFCalls");
            Method sendMessage = inherited(machineClass, "sendMessage", int.class);
            Method hasMessages = inherited(machineClass, "hasMessages", int.class);
            int queryCurrentCalls = integerConstant(machineClass, "QUERY_CURRENT_CALLS");

            Method callGetUuid = callClass.getDeclaredMethod("getUUID");
            Method callIsOutgoing = callClass.getDeclaredMethod("isOutgoing");
            Method callGetState = callClass.getDeclaredMethod("getState");
            Method callIsMulti = callClass.getDeclaredMethod("isMultiParty");
            Field eventType = field(stackEventClass, "type");
            Field eventValueInt = field(stackEventClass, "valueInt");
            Field eventDevice = field(stackEventClass, "device");
            int stackEventWhat = integerConstant(stackEventClass, "STACK_EVENT");
            int eventAudioState = integerConstant(stackEventClass, "EVENT_TYPE_AUDIO_STATE_CHANGED");
            int eventCallSetup = 10;
            int eventCall = 9;
            try {
                eventCallSetup = integerConstant(stackEventClass, "EVENT_TYPE_CALLSETUP");
                eventCall = integerConstant(stackEventClass, "EVENT_TYPE_CALL");
            } catch (Throwable ignored) {
            }
            if (stackEventWhat != 100 || eventAudioState != 2 || queryCurrentCalls != 50) {
                throw new IllegalStateException("unexpected HFP constants");
            }

            Method processMessage = connectedClass.getDeclaredMethod("processMessage", Message.class);
            processMessage.setAccessible(true);
            final int setupType = eventCallSetup;
            final int callType = eventCall;
            final WeakHashMap<Object, Long> lastQuery = new WeakHashMap<>();
            final WeakHashMap<Object, UUID> accelerated = new WeakHashMap<>();

            module.hook(processMessage).intercept(chain -> {
                Object connected = chain.getThisObject();
                Message msg = (Message) chain.getArg(0);
                Object outer = outerField.get(connected);
                Object restoreAccept = null;
                boolean proceeded = false;
                Object result = null;
                try {
                    if (msg != null && msg.what == stackEventWhat && stackEventClass.isInstance(msg.obj)
                            && eventType.getInt(msg.obj) == eventAudioState) {
                        int audio = eventValueInt.getInt(msg.obj);
                        if (audio == 2 || audio == 3 || audio == 4) {
                            if (!acceptField.getBoolean(outer) && !acceptThreeField.getBoolean(outer)
                                    && routeAllowedField.getBoolean(outer)
                                    && isEnabled() && isBondedTarget(deviceField.get(outer), eventDevice.get(msg.obj))) {
                                Object callsObj = getCurrentCalls.invoke(outer);
                                if (callsObj instanceof List<?> calls && calls.size() == 1) {
                                    Object call = calls.get(0);
                                    boolean outgoing = (Boolean) callIsOutgoing.invoke(call);
                                    int state = (Integer) callGetState.invoke(call);
                                    boolean multi = (Boolean) callIsMulti.invoke(call);
                                    if (outgoing && state == 0 && !multi) {
                                        acceptField.setBoolean(outer, true);
                                        restoreAccept = outer;
                                        Log.i(TAG, "[hfp] route_permitted audio=" + audio);
                                    }
                                }
                            }
                        }
                    }

                    result = chain.proceed();
                    proceeded = true;
                    if (Boolean.TRUE.equals(result)) publishHfpState(true, 30000L);

                    if (restoreAccept != null) {
                        try {
                            acceptField.setBoolean(restoreAccept, false);
                        } catch (Throwable ignored) {
                        }
                        restoreAccept = null;
                    }

                    if (Boolean.TRUE.equals(result) && msg != null && msg.what == stackEventWhat
                            && stackEventClass.isInstance(msg.obj) && isEnabled()) {
                        Object event = msg.obj;
                        Object device = deviceField.get(outer);
                        if (isBondedTarget(device, eventDevice.get(event))) {
                            maybeRefreshCalls(outer, event, eventType, eventValueInt,
                                    setupType, callType, callActiveField, acceptField, acceptThreeField,
                                    audioStateField, routeAllowedField, queuedActionsField,
                                    getCurrentCalls, getCurrentHfCalls, sendMessage, hasMessages,
                                    queryCurrentCalls, callGetUuid, callIsOutgoing, callGetState, callIsMulti,
                                    lastQuery, accelerated);
                        }
                    }
                    return result;
                } catch (Throwable error) {
                    if (restoreAccept != null) {
                        try {
                            acceptField.setBoolean(restoreAccept, false);
                        } catch (Throwable ignored) {
                        }
                    }
                    Log.w(TAG, "[hfp] state machine hook error: " + error);
                    if (proceeded) return result;
                    return chain.proceed();
                }
            });
            Log.i(TAG, "[hfp] hook HeadsetClientStateMachine.Connected.processMessage ok");
            return 1;
        } catch (Throwable error) {
            Log.e(TAG, "[hfp] hook state machine failed", error);
            return 0;
        }
    }

    private static void maybeRefreshCalls(Object outer, Object event, Field type, Field value,
                                          int setupType, int callType, Field callActive, Field accept,
                                          Field acceptThree, Field audioState, Field routeAllowed,
                                          Field queuedActions, Method getCurrentCalls,
                                          Method getCurrentHfCalls, Method sendMessage,
                                          Method hasMessages, int queryCurrentCalls,
                                          Method callGetUuid, Method callIsOutgoing, Method callGetState,
                                          Method callIsMulti, WeakHashMap<Object, Long> lastQuery,
                                          WeakHashMap<Object, UUID> accelerated) {
        try {
            int eventType = type.getInt(event);
            int eventValue = value.getInt(event);
            boolean setupEvent = (eventType == setupType && eventValue == 2)
                    || (eventType == callType && eventValue == 1);
            if (!setupEvent) return;
            if (!callActive.getBoolean(outer) || accept.getBoolean(outer) || acceptThree.getBoolean(outer)
                    || audioState.getInt(outer) != 0 || !routeAllowed.getBoolean(outer)) {
                return;
            }
            List<?> calls = (List<?>) getCurrentCalls.invoke(outer);
            List<?> queued = queuedActions.get(outer) instanceof Collection<?> c
                    ? new java.util.ArrayList<>(c) : List.of();
            List<?> updates = (List<?>) getCurrentHfCalls.invoke(outer);
            boolean hasPendingQuery = (Boolean) hasMessages.invoke(outer, queryCurrentCalls);
            if (calls != null && calls.isEmpty() && queued.isEmpty() && updates.isEmpty() && !hasPendingQuery) {
                long now = android.os.SystemClock.elapsedRealtime();
                Long last = lastQuery.get(outer);
                if (last == null || now - last >= 4000L) {
                    lastQuery.put(outer, now);
                    sendMessage.invoke(outer, queryCurrentCalls);
                    Log.i(TAG, "[hfp] setup_query_once");
                }
            }
            // Early refresh for outgoing dialing/alerting calls whose list is not visible yet.
            if (calls != null && calls.size() == 1) {
                Object call = calls.get(0);
                boolean outgoing = (Boolean) callIsOutgoing.invoke(call);
                int state = (Integer) callGetState.invoke(call);
                boolean multi = (Boolean) callIsMulti.invoke(call);
                UUID uuid = (UUID) callGetUuid.invoke(call);
                if (outgoing && !multi && (state == 2 || state == 3) && queued.isEmpty()
                        && updates.isEmpty() && uuid != null) {
                    if (!uuid.equals(accelerated.get(outer))) {
                        accelerated.put(outer, uuid);
                        sendMessage.invoke(outer, queryCurrentCalls);
                        Log.i(TAG, "[hfp] early_query_once");
                    }
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "[hfp] query refresh failed: " + error);
        }
    }

    private static boolean isBondedTarget(Object device, Object eventDevice) {
        if (device instanceof android.bluetooth.BluetoothDevice bt) {
            return bt.getBondState() == android.bluetooth.BluetoothDevice.BOND_BONDED
                    && (eventDevice == null || bt.equals(eventDevice));
        }
        return false;
    }

    private static Field field(Class<?> cls, String name) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Method inherited(Class<?> cls, String name, Class<?>... params) throws Exception {
        Class<?> current = cls;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(name, params);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static int integerConstant(Class<?> cls, String name) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(null);
    }
}