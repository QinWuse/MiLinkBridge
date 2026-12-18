package io.github.qinwuse.milinkbridge.icon;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.Log;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves the Xiaomi-side Android app matching an iOS bundle identifier (as
 * delivered by ANCS) and renders its launcher icon as a Bitmap. When the app
 * is not installed on the Xiaomi phone, a colored lettermark badge is drawn
 * from the app's display name instead of falling back to MiLink's generic
 * placeholder.
 */
public final class AppIconResolver {
    private static final String TAG = "MiLinkBridge";
    private static final int ICON_SIZE = 192;

    /** iOS bundle id (lower case) -> Android package for apps whose ids differ across platforms. */
    private static final Map<String, String> ALIASES = new HashMap<>();

    /** iOS bundle id (lower case) -> display name used for the fallback badge. */
    private static final Map<String, String> DISPLAY_NAMES = new HashMap<>();

    /** Display name -> badge color (ARGB). Unknown names use a hash-derived color. */
    private static final Map<String, Integer> BRAND_COLORS = new HashMap<>();

    static {
        // WeChat / QQ / ByteDance
        ALIASES.put("com.tencent.xin", "com.tencent.mm");
        ALIASES.put("com.tencent.mqq", "com.tencent.mobileqq");
        ALIASES.put("com.ss.iphone.ugc.aweme", "com.ss.android.ugc.aweme");
        // 抖省 is a separate ByteDance app with its own icon.
        // Taobao ecosystem
        ALIASES.put("com.taobao.taobao4iphone", "com.taobao.taobao");
        ALIASES.put("com.taobao.taobao", "com.taobao.taobao");
        ALIASES.put("com.taobao.fleamarket", "com.taobao.idlefish");
        ALIASES.put("com.taobao.idlefish4iphone", "com.taobao.idlefish");
        // Apple built-ins -> Xiaomi built-ins
        ALIASES.put("com.apple.mobilemail", "com.android.email");
        ALIASES.put("com.apple.mobilesms", "com.android.mms");
        ALIASES.put("com.apple.mobilephone", "com.android.contacts");
        // Other common apps with different ids
        ALIASES.put("com.tencent.workbuddy.app", "com.tencent.workbuddy.app");
        ALIASES.put("youdaopro", "com.youdao.dict");
        ALIASES.put("com.youdao.dict", "com.youdao.dict");
        ALIASES.put("com.alipay.iphoneclient", "com.eg.android.AlipayGphone");
        ALIASES.put("com.alipay.iphoneclient2016", "com.eg.android.AlipayGphone");
        ALIASES.put("com.meituan.imeituan", "com.sankuai.meituan");
        ALIASES.put("com.sankuai.meituan", "com.sankuai.meituan");
        ALIASES.put("com.dianping.dpscope", "com.dianping.v1");
        ALIASES.put("com.dianping.v1", "com.dianping.v1");
        ALIASES.put("com.autonavi.amapiphone", "com.autonavi.minimap");
        ALIASES.put("com.autonavi.minimap", "com.autonavi.minimap");
        ALIASES.put("com.ctrip.trip", "ctrip.android.view");
        ALIASES.put("com.360buy.jdmobile", "com.jingdong.app.mall");
        ALIASES.put("com.jingdong.app.mall", "com.jingdong.app.mall");
        ALIASES.put("com.xingin.xhs", "com.xingin.xhs");
        ALIASES.put("com.xunmeng.pinduoduo", "com.xunmeng.pinduoduo");
        ALIASES.put("com.sina.weibo", "com.sina.weibo");
        ALIASES.put("com.zhihu.iphone", "com.zhihu.android");
        ALIASES.put("com.netease.cloudmusic", "com.netease.cloudmusic");
        ALIASES.put("com.tencent.wework", "com.tencent.wework");
        // Xiaohongshu / Coolapk / Bilibili / GitHub mobile
        ALIASES.put("com.xingin.discover", "com.xingin.xhs");
        ALIASES.put("com.coolapk.app", "com.coolapk.market");
        ALIASES.put("tv.danmaku.bilianime", "tv.danmaku.bili");
        ALIASES.put("com.github.stormbreaker.prod", "com.github.android");

        // Fallback display names
        putName("com.tencent.xin", "微信");
        putName("com.tencent.mqq", "QQ");
        putName("com.tencent.mm", "微信");
        putName("com.tencent.mobileqq", "QQ");
        putName("com.ss.iphone.ugc.aweme", "抖音");
        putName("com.ss.iphone.ugc.lifeservices", "抖省省");
        putName("com.taobao.taobao4iphone", "淘宝");
        putName("com.taobao.taobao", "淘宝");
        putName("com.taobao.fleamarket", "闲鱼");
        putName("com.taobao.idlefish4iphone", "闲鱼");
        putName("com.taobao.idlefish", "闲鱼");
        putName("com.cainiao.cnwireless", "菜鸟");
        putName("youdaopro", "有道");
        putName("net.colorfulclouds.app.pro", "彩云天气");
        putName("com.mcdonalds.gma.cn", "麦当劳");
        putName("com.yum.kfc.brand", "肯德基");
        putName("cn.walmart.app", "沃尔玛");
        putName("com.apple.mobilemail", "邮件");
        putName("com.apple.mobilesms", "信息");
        putName("com.apple.mobilephone", "电话");
        putName("com.tencent.workbuddy.app", "WorkBuddy");
        putName("com.xingin.xhs", "小红书");
        putName("com.sina.weibo", "微博");
        putName("com.zhihu.iphone", "知乎");
        putName("com.zhihu.android", "知乎");
        putName("com.eg.android.alipaygphone", "支付宝");
        putName("com.alipay.iphoneclient", "支付宝");
        putName("com.xunmeng.pinduoduo", "拼多多");
        putName("com.sankuai.meituan", "美团");
        putName("com.meituan.imeituan", "美团");
        putName("com.dianping.v1", "大众点评");
        putName("com.dianping.dpscope", "大众点评");
        putName("com.jingdong.app.mall", "京东");
        putName("com.360buy.jdmobile", "京东");
        putName("com.autonavi.minimap", "高德");
        putName("com.autonavi.amapiphone", "高德");
        putName("ctrip.android.view", "携程");
        putName("com.ctrip.trip", "携程");
        putName("com.netease.cloudmusic", "云音乐");
        putName("com.tencent.wework", "企业微信");
        // Additional App Store bundle ids seen in ANCS notifications
        putName("com.coolapk.app", "酷安");
        putName("com.huaxiaozhu.rider", "花小猪打车");
        putName("com.xingin.discover", "小红书");
        putName("com.github.stormbreaker.prod", "GitHub");
        putName("tv.danmaku.bilianime", "哔哩哔哩");
        putName("tv.danmaku.bili", "哔哩哔哩");
        putName("com.apple.testflight", "TestFlight");
        putName("com.apple.health", "健康");
        putName("com.apple.mobileslideshow", "照片");
        putName("com.apple.mobilecal", "日历");
        putName("com.apple.mobilenotes", "备忘录");
        putName("com.apple.reminders", "提醒事项");
        putName("com.apple.maps", "地图");

        // Brand-ish colors
        putColor("微信", 0xFF07C160);
        putColor("QQ", 0xFF12B7F5);
        putColor("抖音", 0xFF161823);
        putColor("抖音生活", 0xFFFE2C55);
        putColor("淘宝", 0xFFFF5000);
        putColor("闲鱼", 0xFFFFDA44);
        putColor("菜鸟", 0xFF2B6CFF);
        putColor("邮件", 0xFF1E88E5);
        putColor("信息", 0xFF34C759);
        putColor("电话", 0xFF34C759);
        putColor("小红书", 0xFFFF2442);
        putColor("微博", 0xFFE6162D);
        putColor("知乎", 0xFF0066FF);
        putColor("支付宝", 0xFF1677FF);
        putColor("拼多多", 0xFFE02E24);
        putColor("美团", 0xFFFFD100);
        putColor("大众点评", 0xFFFF6633);
        putColor("京东", 0xFFE1251B);
        putColor("高德", 0xFF0091FF);
        putColor("携程", 0xFF2577E3);
        putColor("彩云天气", 0xFF00A0E9);
        putColor("麦当劳", 0xFFDA291C);
        putColor("肯德基", 0xFFE4002B);
        putColor("沃尔玛", 0xFF0071CE);
        putColor("有道", 0xFFD0021B);
        putColor("云音乐", 0xFFE60026);
        putColor("企业微信", 0xFF2E7CF6);
        putColor("酷安", 0xFF3BB54A);
        putColor("花小猪打车", 0xFFFFC300);
        putColor("哔哩哔哩", 0xFF00A1D6);
    }

    private static void putName(String id, String name) {
        DISPLAY_NAMES.put(id.toLowerCase(Locale.ROOT), name);
    }

    private static void putColor(String name, int color) {
        BRAND_COLORS.put(name, color);
    }

    /** Lower-cased installed package name -> real package name. */
    private static volatile Map<String, String> installedPackages;
    private static final Map<String, Bitmap> ICON_CACHE = new HashMap<>();

    private AppIconResolver() {
    }

    /** Returns the installed Android package for an iOS bundle id, or null when none matches. */
    public static String resolvePackage(Context context, String iosBundleId) {
        if (iosBundleId == null || iosBundleId.isEmpty()) return null;
        String lower = iosBundleId.toLowerCase(Locale.ROOT);

        String alias = ALIASES.get(lower);
        if (alias != null && isInstalled(context, alias)) return alias;

        Map<String, String> installed = installed(context);
        String direct = installed.get(lower);
        if (direct != null) return direct;

        // com.ss.iphone.ugc.Aweme -> com.ss.android.ugc.aweme
        String androidVariant = lower.replace("iphone", "android").replace("ios", "android");
        String match = installed.get(androidVariant);
        if (match != null) return match;

        // com.taobao.taobao4iphone -> com.taobao.taobao
        String stripped = lower;
        for (String suffix : new String[]{"4iphone", "4ios", ".iphone", ".ios"}) {
            if (stripped.endsWith(suffix)) {
                stripped = stripped.substring(0, stripped.length() - suffix.length());
                String hit = installed.get(stripped);
                if (hit != null) return hit;
            }
        }
        String removed = lower.replace(".iphone.", ".").replace(".iphone", "").replace(".ios.", ".");
        return installed.get(removed);
    }

    private static boolean isInstalled(Context context, String pkg) {
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Map<String, String> installed(Context context) {
        Map<String, String> cached = installedPackages;
        if (cached != null) return cached;
        Map<String, String> map = new HashMap<>();
        try {
            PackageManager pm = context.getPackageManager();
            for (ApplicationInfo info : pm.getInstalledApplications(0)) {
                if (info != null && info.packageName != null) {
                    map.put(info.packageName.toLowerCase(Locale.ROOT), info.packageName);
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "[icon] list packages failed: " + error);
        }
        installedPackages = map;
        return map;
    }

    /** Loads the launcher icon of an installed Android package as a square bitmap. */
    public static Bitmap loadIcon(Context context, String pkg) {
        if (pkg == null) return null;
        synchronized (ICON_CACHE) {
            Bitmap cached = ICON_CACHE.get(pkg);
            if (cached != null) return cached;
        }
        try {
            Drawable drawable = context.getPackageManager().getApplicationIcon(pkg);
            if (drawable == null) return null;
            Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
            drawable.draw(canvas);
            synchronized (ICON_CACHE) {
                ICON_CACHE.put(pkg, bitmap);
            }
            return bitmap;
        } catch (Throwable error) {
            Log.w(TAG, "[icon] load icon failed for " + pkg + ": " + error);
            return null;
        }
    }

    /** True when a built-in display name exists for this iOS bundle id. */
    public static boolean hasBuiltinName(String iosBundleId) {
        if (iosBundleId == null) return false;
        return DISPLAY_NAMES.containsKey(iosBundleId.toLowerCase(Locale.ROOT));
    }

    /** Display name for an iOS bundle id, derived from the bundle id when unknown. */
    public static String displayName(String iosBundleId) {
        if (iosBundleId == null) return "?";
        String lower = iosBundleId.toLowerCase(Locale.ROOT);
        String name = DISPLAY_NAMES.get(lower);
        if (name != null) return name;
        String[] parts = lower.split("\\.");
        String last = parts.length > 0 ? parts[parts.length - 1] : lower;
        return last.isEmpty() ? "?" : last.substring(0, 1).toUpperCase(Locale.ROOT) + last.substring(1);
    }

    /** Builds a colored lettermark badge for apps that are not installed on the Xiaomi phone. */
    public static Bitmap fallbackBadge(String iosBundleId) {
        String key = "badge:" + (iosBundleId == null ? "?" : iosBundleId.toLowerCase(Locale.ROOT));
        synchronized (ICON_CACHE) {
            Bitmap cached = ICON_CACHE.get(key);
            if (cached != null) return cached;
        }
        String name = displayName(iosBundleId);
        Integer color = BRAND_COLORS.get(name);
        int bg = color != null ? color : defaultColor(name);
        String label = badgeLabel(name);
        boolean lightText = isLight(bg);

        Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(bg);
        float radius = ICON_SIZE * 0.24f;
        canvas.drawRoundRect(new RectF(0, 0, ICON_SIZE, ICON_SIZE), radius, radius, bgPaint);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(lightText ? 0xFF1A1A1A : Color.WHITE);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(label.length() <= 1 ? ICON_SIZE * 0.52f
                : label.length() == 2 ? ICON_SIZE * 0.40f : ICON_SIZE * 0.30f);
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = ICON_SIZE / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(label, ICON_SIZE / 2f, baseline, textPaint);

        synchronized (ICON_CACHE) {
            ICON_CACHE.put(key, bitmap);
        }
        return bitmap;
    }

    private static String badgeLabel(String name) {
        if (name == null || name.isEmpty()) return "?";
        int length = name.length();
        if (length <= 2) return name;
        // Keep two CJK characters, otherwise first two ASCII letters.
        char first = name.charAt(0);
        if (first > 0x2E80) return name.substring(0, 2);
        return name.substring(0, Math.min(2, length)).toUpperCase(Locale.ROOT);
    }

    private static int defaultColor(String name) {
        int hash = name == null ? 0 : name.hashCode();
        float hue = Math.floorMod(hash, 360);
        return Color.HSVToColor(new float[]{hue, 0.62f, 0.78f});
    }

    private static boolean isLight(int color) {
        double luma = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return luma > 170;
    }
}
