package com.qinwuse.milinkbridge.xposed;

/**
 * Feature switches for MiLink Bridge 0.5.0.
 *
 * <p>iPhone -&gt; Xiaomi gates are fully unlocked; icon sync is enabled. The
 * Xiaomi -&gt; iPhone side only relaxes the local device gate because MiLink's
 * cloud still validates the subscription list (see README limitations).
 */
final class BridgeConfig {
    private BridgeConfig() {
    }

    /** iPhone -> Xiaomi: let ANCS notifications of every category through. */
    static final boolean FORCE_IN_VALID = true;

    /** iPhone -> Xiaomi: ignore the per-device iOS app subscription list. */
    static final boolean FORCE_IN_SUBSCRIBED = true;

    /** Xiaomi -> iPhone: ignore subscription list + lock-screen gate, iPhone target only. */
    static final boolean FORCE_OUT_DEVICE = true;

    /** Xiaomi -> iPhone: keep original validity filter (clone/group-summary/empty) for now. */
    static final boolean FORCE_OUT_VALID = false;

    /** iPhone -> Xiaomi: show the matching Android app icon instead of circulate_icon. */
    static final boolean ENABLE_ICON_SYNC = true;

    /** iPhone -> Xiaomi: honour per-app switches stored by the companion app UI. */
    static final boolean ENABLE_APP_FILTER = true;

    /** iPhone -> Xiaomi: record every incoming notification in the app history. */
    static final boolean ENABLE_HISTORY = true;

    /** Device type of iPhone targets in MiLink's DeviceSubInfo (observed on 18.2.5.0). */
    static final int DEVICE_TYPE_IPHONE = 11;

    /**
     * MiLink's own notifications must never be re-forwarded: their package is
     * com.milink.service, so forcing the device gate on them would loop the
     * displayed iPhone notification back into the cloud pipeline.
     */
    static boolean isSelfPackage(String pkg) {
        return "com.milink.service".equals(pkg) || "com.qinwuse.milinkbridge".equals(pkg);
    }
}
