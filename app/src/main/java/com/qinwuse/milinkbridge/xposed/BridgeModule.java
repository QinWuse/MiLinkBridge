package com.qinwuse.milinkbridge.xposed;

import android.app.Application;
import android.util.Log;

import com.qinwuse.milinkbridge.BuildConfig;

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
    private static final String PROCESS_OUT = "com.milink.crossdeviceservice";
    private static final String PROCESS_IN = "com.milink.service.persistent";

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        try {
            if (!param.isFirstPackage()) return;
            if (!TARGET_PACKAGE.equals(param.getPackageName())) return;

            String process = Application.getProcessName();
            boolean out = PROCESS_OUT.equals(process);
            boolean in = PROCESS_IN.equals(process);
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
            if (in) {
                int icons = IconHooks.install(this, param.getDefaultClassLoader());
                installed += icons;
                expected += BridgeConfig.ENABLE_ICON_SYNC ? IconHooks.HOOK_COUNT : 0;
                Log.i(TAG, "[icon] icon-sync hooks installed: " + icons + "/" + IconHooks.HOOK_COUNT);
            }
            Log.i(TAG, "hooks installed: " + installed + "/" + expected
                    + " (process=" + process + ")");
            moduleLog(Log.INFO, "hooks installed: " + installed + "/" + expected
                    + " in " + process);
        } catch (Throwable error) {
            Log.e(TAG, "onPackageLoaded failed", error);
            moduleLog(Log.ERROR, "onPackageLoaded failed: " + error, error);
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
