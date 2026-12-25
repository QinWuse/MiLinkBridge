package io.github.qinwuse.milinkbridge.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Restores background components after reboot and after the app package is
 * replaced by an update. Without {@code MY_PACKAGE_REPLACED}, Android kills
 * the foreground status service, guard script and root keep-alive when the
 * user installs a new APK and never starts them again until the app is opened.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        boolean replaced = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!boot && !replaced) return;

        if (RootKeepAlive.MODE_ROOT.equals(RootKeepAlive.getMode(context))) {
            RootKeepAlive.applyAsync(context, true, null);
        }
        if (StatusNotificationService.isEnabled(context)) {
            StatusNotificationService.start(context);
        }
        if (LinkGuard.isEnabled(context)
                || (LinkGuard.watchFeatureEnabled(context) && LinkGuard.watchEnabled(context))) {
            LinkGuard.syncAsync(context);
        }
        if (LinkGuard.callRecordEnabled(context)) {
            LinkGuard.syncCallRecorderAsync(context);
        }
    }
}