package io.github.qinwuse.milinkbridge.xposed;

import android.app.Application;
import android.util.Log;

import io.github.qinwuse.milinkbridge.BuildConfig;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * MiLink Bridge - an LSPosed module that lifts MiLink's per-app notification
 * gates between an iPhone and a Xiaomi HyperOS phone.
 *
 * <p>Static scope is {@code com.milink.service}. Hooks are split by process:
 * <ul>
 *   <li>{@code com.milink.service.persistent}: incoming ANCS pipeline (iPhone -&gt; Xiaomi)
 *       and notification icon resolution</li>
 *   <li>{@code com.milink.crossdeviceservice}: outgoing pipeline (Xiaomi -&gt; iPhone)</li>
 * </ul>
 * See {@link BridgeConfig} for feature switches. Every hook logs under the
 * {@code MiLinkBridge} log tag and falls back to the original method on error.
 */
public final class BridgeModule extends XposedModule {
    private static final String TAG = "MiLinkBridge";
    private static final String TARGET_PACKAGE = "com.milink.service";
    private static final String MIRROR_PACKAGE = "com.xiaomi.mirror";
    private static final String MCS_PACKAGE = "com.xiaomi.mi_connect_service";
    private static final String BLUETOOTH_PACKAGE = "com.android.bluetooth";
    private static final String CONTACTS_PACKAGE = "com.android.contacts";
    private static final String MMS_PACKAGE = "com.android.mms";

    /**
     * Process matching is intentionally loose: HyperOS builds from different
     * devices/versions use slightly different process names for the two MiLink
     * pipelines, so we match on stable substrings instead of exact names.
     */
    private static boolean isIncomingProcess(String process) {
        return process != null && (process.endsWith(":persistent") || process.contains("persistent"));
    }

    private static boolean isOutgoingProcess(String process) {
        return process != null && (process.contains("crossdevice") || process.contains("connectivity"));
    }

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        try {
            if (!param.isFirstPackage()) return;
            if (MCS_PACKAGE.equals(param.getPackageName())) {
                // Pad support: advertise the tablet as a phone so the iPhone
                // Interconnectivity app exposes the notification-sync entries.
                int installed = TabletSpoofHooks.install(this, param.getDefaultClassLoader());
                Log.i(TAG, "mcs module loaded: process=" + Application.getProcessName()
                        + ", hooks=" + (installed < 0
                        ? "deferred"
                        : installed + "/" + TabletSpoofHooks.HOOK_COUNT)
                        + ", version=" + BuildConfig.VERSION_NAME);
                return;
            }
            if (MIRROR_PACKAGE.equals(param.getPackageName())) {
                int installed = FlipMirrorHooks.install(this, param.getDefaultClassLoader());
                Log.i(TAG, "mirror module loaded: process=" + Application.getProcessName()
                        + ", hooks=" + installed + "/" + FlipMirrorHooks.HOOK_COUNT
                        + ", version=" + BuildConfig.VERSION_NAME);
                return;
            }
            if (BLUETOOTH_PACKAGE.equals(param.getPackageName())) {
                int installed = HfpClientHooks.install(this, param.getDefaultClassLoader());
                Log.i(TAG, "bluetooth module loaded: hooks=" + installed + "/"
                        + HfpClientHooks.HOOK_COUNT + ", version=" + BuildConfig.VERSION_NAME);
                return;
            }
            if (CONTACTS_PACKAGE.equals(param.getPackageName())) {
                int installed = DialerHooks.install(this, param.getDefaultClassLoader());
                Log.i(TAG, "contacts module loaded: hooks=" + installed + "/1, version="
                        + BuildConfig.VERSION_NAME);
                return;
            }
            if (MMS_PACKAGE.equals(param.getPackageName())) {
                int installed = MessagingHooks.install(this, param.getDefaultClassLoader());
                Log.i(TAG, "mms module loaded: hooks=" + installed + "/1, version="
                        + BuildConfig.VERSION_NAME);
                return;
            }
            if (!TARGET_PACKAGE.equals(param.getPackageName())) return;

            String process = Application.getProcessName();
            boolean out = isOutgoingProcess(process);
            boolean in = isIncomingProcess(process);
            // GATT callbacks can live in any MiLink process, so observe them
            // everywhere in the package. Only the process that actually owns
            // a GATT client publishes a per-process state key.
            int gattInstalled = ConnectionHooks.install(this, param.getDefaultClassLoader());
            Log.i(TAG, "gatt hook: " + gattInstalled + "/" + ConnectionHooks.HOOK_COUNT
                    + " process=" + process);
            if (!out && !in) {
                Log.i(TAG, "module loaded (idle): process=" + process);
                return;
            }

            Log.i(TAG, "module loaded: package=" + param.getPackageName()
                    + ", process=" + process
                    + ", version=" + BuildConfig.VERSION_NAME);
            moduleLog(Log.INFO, "module loaded in " + process);

            int installed = ObserveHooks.install(this, param.getDefaultClassLoader(), out, in);
            int expected = (out ? ObserveHooks.OUT_HOOK_COUNT : 0)
                    + (in ? ObserveHooks.IN_HOOK_COUNT : 0);
            installed += gattInstalled;
            expected += ConnectionHooks.HOOK_COUNT;
            if (in) {
                int icons = IconHooks.install(this, param.getDefaultClassLoader());
                installed += icons;
                expected += BridgeConfig.ENABLE_ICON_SYNC ? IconHooks.HOOK_COUNT : 0;
                Log.i(TAG, "[icon] icon-sync hooks installed: " + icons + "/" + IconHooks.HOOK_COUNT);
            }
            Log.i(TAG, "hooks installed: " + installed + "/" + expected
                    + " (process=" + process + ")");
            if (in) {
                TestNotifyInjector.scheduleInstall(param.getDefaultClassLoader());
            }
            moduleLog(Log.INFO, "hooks installed: " + installed + "/" + expected
                    + " in " + process);

            String miLinkVersion = "unknown";
            android.content.Context ctx = currentApplication();
            try {
                if (ctx != null) {
                    miLinkVersion = ctx.getPackageManager()
                            .getPackageInfo(TARGET_PACKAGE, 0).versionName;
                }
            } catch (Throwable ignored) {
            }
            BridgeClient.configure(installed + "/" + expected, miLinkVersion,
                    ObserveHooks.lastInstallDetail);
            if (ctx != null) {
                ConnectionHooks.attachContext(ctx);
                BridgeClient.ensureHeartbeat(ctx);
            } else {
                // Application may not be initialized yet at module-load time.
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    try {
                        android.content.Context late = currentApplication();
                        if (late != null) {
                            ConnectionHooks.attachContext(late);
                            BridgeClient.ensureHeartbeat(late);
                        }
                    } catch (Throwable ignored) {
                    }
                }, 1500);
            }
        } catch (Throwable error) {
            Log.e(TAG, "onPackageLoaded failed", error);
            moduleLog(Log.ERROR, "onPackageLoaded failed: " + error, error);
        }
    }

    /** Reflectively obtains the host Application context (no public API for it). */
    private static android.content.Context currentApplication() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method method = activityThread.getMethod("currentApplication");
            Object app = method.invoke(null);
            return app instanceof android.content.Context ? (android.content.Context) app : null;
        } catch (Throwable error) {
            Log.w(TAG, "currentApplication failed: " + error);
            return null;
        }
    }

    private void moduleLog(int priority, String message) {
        try {
            log(priority, TAG, message);
        } catch (Throwable ignored) {
            // LSPosed log is best effort; logcat logging above is authoritative for P0.
        }
    }

    private void moduleLog(int priority, String message, Throwable error) {
        try {
            log(priority, TAG, message, error);
        } catch (Throwable ignored) {
        }
    }
}
