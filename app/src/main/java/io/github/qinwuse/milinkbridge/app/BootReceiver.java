package io.github.qinwuse.milinkbridge.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-applies root keep-alive after reboot when the option is enabled. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (RootKeepAlive.isEnabled(context)) {
            RootKeepAlive.applyAsync(context, true, null);
        }
    }
}
