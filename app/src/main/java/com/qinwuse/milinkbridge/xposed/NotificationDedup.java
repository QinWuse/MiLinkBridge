package com.qinwuse.milinkbridge.xposed;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.qinwuse.milinkbridge.icon.AppIconResolver;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Persistent fingerprint store for iPhone notifications that were already
 * presented on the Xiaomi side.
 *
 * <p>MiLink re-pushes existing iPhone notifications after a Bluetooth
 * reconnect or service restart. The store lives in MiLink's private
 * SharedPreferences (inside the persistent process), so duplicates are still
 * recognized across restarts. Only a bounded number of recent fingerprints is
 * kept.
 */
final class NotificationDedup {
    private static final String TAG = "MiLinkBridge";
    private static final String PREFS_NAME = "milinkbridge_dedup";
    private static final int MAX_ENTRIES = 500;
    private static final Object LOCK = new Object();

    private NotificationDedup() {
    }

    /**
     * Builds a stable SHA-256 fingerprint from the notification identity and
     * visible content. PendingIntent is intentionally excluded because it may
     * be re-created when the same notification is delivered again.
     */
    static String fingerprint(String deviceId, String appId, int uid, String date,
                              String title, String subtitle, String message,
                              String messageType, String verifyCode,
                              String positiveLabel, String negativeLabel) {
        String raw = String.join("\u0001",
                nz(deviceId), nz(appId), String.valueOf(uid), nz(date),
                nz(title), nz(subtitle), nz(message), nz(messageType),
                nz(verifyCode), nz(positiveLabel), nz(negativeLabel));
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >>> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Throwable error) {
            Log.w(TAG, "[dedup] sha-256 unavailable, fallback hashCode: " + error);
            return "h" + raw.hashCode();
        }
    }

    /**
     * Returns true when the fingerprint has already been marked. Otherwise
     * marks it and returns false. The whole check-and-mark is synchronized so
     * concurrent deliveries cannot slip through together.
     */
    static boolean isDuplicateAndMark(Context context, String fingerprint) {
        if (context == null || fingerprint == null || fingerprint.isEmpty()) return false;
        synchronized (LOCK) {
            Context app = context.getApplicationContext();
            if (app == null) app = context;
            SharedPreferences prefs;
            try {
                prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            } catch (Throwable error) {
                Log.w(TAG, "[dedup] prefs unavailable: " + error);
                return false;
            }
            try {
                if (prefs.contains(fingerprint)) return true;
                SharedPreferences.Editor editor = prefs.edit();
                editor.putLong(fingerprint, System.currentTimeMillis());
                Map<String, ?> all = prefs.getAll();
                if (all.size() >= MAX_ENTRIES) {
                    List<Map.Entry<String, ?>> entries = new ArrayList<>(all.entrySet());
                    entries.sort(Comparator.comparingLong(e -> {
                        Object value = e.getValue();
                        return value instanceof Long ? (Long) value : 0L;
                    }));
                    int removeCount = all.size() - MAX_ENTRIES + 50;
                    for (int i = 0; i < removeCount && i < entries.size(); i++) {
                        editor.remove(entries.get(i).getKey());
                    }
                }
                editor.apply();
                return false;
            } catch (Throwable error) {
                Log.w(TAG, "[dedup] state update failed: " + error);
                return false;
            }
        }
    }

    /**
     * Checks whether an incoming iPhone notification duplicates a notification
     * already posted natively by the same app on the Xiaomi phone.
     */
    static boolean isDuplicateOfLocal(Context context, String iosAppId,
                                      String title, String message) {
        if (context == null || iosAppId == null || iosAppId.isEmpty()) return false;
        String androidPkg = null;
        try {
            androidPkg = AppIconResolver.resolvePackage(context, iosAppId);
        } catch (Throwable ignored) {
        }
        List<BridgeClient.LocalNote> notes = BridgeClient.queryLocalNotes(context);
        for (BridgeClient.LocalNote note : notes) {
            if (!packageMatches(note.pkg, iosAppId, androidPkg)) continue;
            if (looksSimilar(title, message, note.title, note.text)) {
                Log.i(TAG, "[dedup] local match pkg=" + note.pkg
                        + " titleLen=" + nz(note.title).length()
                        + " textLen=" + nz(note.text).length());
                return true;
            }
        }
        return false;
    }

    private static boolean packageMatches(String localPkg, String iosAppId, String androidPkg) {
        if (localPkg == null || localPkg.isEmpty()) return false;
        if (androidPkg != null && localPkg.equalsIgnoreCase(androidPkg)) return true;
        return localPkg.equalsIgnoreCase(iosAppId);
    }

    /**
     * Compares two notifications with normalization plus character-bigram Dice
     * similarity. Handles small formatting differences such as the "新消息："
     * prefix that Android push notifications often add.
     */
    static boolean looksSimilar(String inTitle, String inMessage,
                                 String localTitle, String localText) {
        String aTitle = normalize(inTitle);
        String bTitle = normalize(localTitle);
        String aText = normalize(inMessage);
        String bText = normalize(localText);
        if (aTitle.isEmpty() && bTitle.isEmpty() && aText.isEmpty() && bText.isEmpty()) {
            return false;
        }
        boolean bothTitlesEmpty = aTitle.isEmpty() && bTitle.isEmpty();
        boolean titleMatch = bothTitlesEmpty
                || similarity(aTitle, bTitle) >= 0.80
                || comparableContains(aTitle, bTitle);
        if (aText.isEmpty() && bText.isEmpty()) {
            return titleMatch && !bothTitlesEmpty;
        }
        if (aText.isEmpty() || bText.isEmpty()) {
            return titleMatch && (aTitle.length() + bTitle.length() >= 4);
        }
        boolean textMatch = similarity(aText, bText) >= 0.86
                || comparableContains(aText, bText);
        return titleMatch && textMatch;
    }

    static String normalize(String value) {
        if (value == null) return "";
        String lower = value.toLowerCase(Locale.ROOT);
        StringBuilder cleaned = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) cleaned.append(c);
        }
        String normalized = cleaned.toString();
        for (String prefix : new String[]{"新消息", "新通知", "新提醒", "newmessage", "newnotification"}) {
            if (normalized.startsWith(prefix) && normalized.length() > prefix.length()) {
                normalized = normalized.substring(prefix.length());
                break;
            }
        }
        return normalized;
    }

    private static boolean comparableContains(String a, String b) {
        if (a.length() < 2 || b.length() < 2) return false;
        String longer = a.length() >= b.length() ? a : b;
        String shorter = a.length() >= b.length() ? b : a;
        if (!longer.contains(shorter)) return false;
        return (double) shorter.length() / (double) longer.length() >= 0.55;
    }

    private static double similarity(String a, String b) {
        if (a.equals(b)) return a.isEmpty() ? 0.0 : 1.0;
        if (a.length() < 2 || b.length() < 2) return 0.0;
        Map<String, Integer> left = bigrams(a);
        Map<String, Integer> right = bigrams(b);
        int common = 0;
        for (Map.Entry<String, Integer> entry : left.entrySet()) {
            Integer other = right.get(entry.getKey());
            if (other != null) common += Math.min(entry.getValue(), other);
        }
        int total = (a.length() - 1) + (b.length() - 1);
        return total <= 0 ? 0.0 : (2.0 * common) / total;
    }

    private static Map<String, Integer> bigrams(String value) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i + 1 < value.length(); i++) {
            String gram = value.substring(i, i + 2);
            Integer count = map.get(gram);
            map.put(gram, count == null ? 1 : count + 1);
        }
        return map;
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}
