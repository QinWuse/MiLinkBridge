package io.github.qinwuse.milinkbridge.xposed;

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

    /**
     * iPhone -> Xiaomi: skip notifications whose content fingerprint was
     * already shown (MiLink re-pushes existing notifications on reconnect).
     */
    static final boolean ENABLE_DEDUP = true;

    /**
     * iPhone -> Xiaomi: skip a mirrored notification when the same app on the
     * Xiaomi phone already posted an identical notification natively.
     */
    static final boolean ENABLE_LOCAL_DEDUP = true;

    /**
     * Device type of iPhone targets in MiLink's DeviceSubInfo. Different
     * HyperOS builds may report slightly different values, so this is only one
     * of several signals used to identify an iPhone target.
     */
    static final int DEVICE_TYPE_IPHONE = 11;

    /** Extra device types seen for iPhone targets on other ROM builds. */
    static final int[] IPHONE_DEVICE_TYPES = {11, 12, 13};

    /** True when a device name looks like an iPhone (case-insensitive, space/punctuation tolerant). */
    static boolean looksLikeIphone(String deviceName) {
        if (deviceName == null) return false;
        String lower = deviceName.toLowerCase(java.util.Locale.ROOT);
        String compact = lower.replaceAll("[\\s\\u00A0\\-_]+", "");
        return compact.contains("iphone")
                || compact.contains("applephone")
                || compact.contains("iosphone")
                || lower.contains("苹果手机")
                || lower.contains("苹果电话")
                || compact.equals("duo");
    }

    /**
     * MiLink's own notifications must never be re-forwarded: their package is
     * com.milink.service, so forcing the device gate on them would loop the
     * displayed iPhone notification back into the cloud pipeline.
     */
    static boolean isSelfPackage(String pkg) {
        return "com.milink.service".equals(pkg) || "io.github.qinwuse.milinkbridge".equals(pkg);
    }
}
