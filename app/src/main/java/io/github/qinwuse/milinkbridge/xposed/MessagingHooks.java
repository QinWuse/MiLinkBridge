package io.github.qinwuse.milinkbridge.xposed;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.libxposed.api.XposedModule;

/**
 * Injects a "来自iPhone的消息" entry into Xiaomi Messaging's conversation list.
 * It sits beside the native "通知类消息" entry and opens the module's full iPhone SMS list.
 */
final class MessagingHooks {
    private static final String TAG = "MiLinkBridgeMms";
    private static final String FRAGMENT_CLASS = "b5.k0";
    private static final String ADAPTER_CLASS = "k5.c";
    private static final String ROW_TAG = "mlb_iphone_sms_entry";
    private static final String PROVIDER_URI =
            "content://io.github.qinwuse.milinkbridge.bridge/iphone_sms";
    private static final String ACTIVITY_CLASS =
            "io.github.qinwuse.milinkbridge.app.IphoneSmsActivity";
    private static final java.util.WeakHashMap<Object, Boolean> INJECTED =
            new java.util.WeakHashMap<>();

    private MessagingHooks() {
    }

    static int install(XposedModule module, ClassLoader cl) {
        try {
            Class<?> fragmentClass = cl.loadClass(FRAGMENT_CLASS);
            Method setup = fragmentClass.getDeclaredMethod("d1");
            module.hook(setup).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    injectEntry(chain.getThisObject(), cl);
                } catch (Throwable error) {
                    Log.w(TAG, "inject entry failed: " + error);
                }
                return result;
            });
            Log.i(TAG, "hook conversation list d1() ok");
            return 1;
        } catch (Throwable error) {
            Log.e(TAG, "hook messaging failed", error);
            return 0;
        }
    }

    private static void injectEntry(Object fragment, ClassLoader cl) throws Exception {
        Class<?> adapterClass = cl.loadClass(ADAPTER_CLASS);
        Object adapter = findFieldValue(fragment, adapterClass);
        if (adapter == null) {
            Log.i(TAG, "adapter not ready");
            return;
        }
        synchronized (INJECTED) {
            if (Boolean.TRUE.equals(INJECTED.get(adapter))) return;
        }
        Context context = fragmentContext(fragment);
        if (context == null) {
            Log.i(TAG, "fragment context null");
            return;
        }
        View row = buildRow(context);
        Method addHeader = findHeaderMethod(adapterClass);
        if (addHeader == null) {
            throw new NoSuchMethodException("conversation header method not found");
        }
        addHeader.setAccessible(true);
        addHeader.invoke(adapter, 0, row);
        synchronized (INJECTED) {
            INJECTED.put(adapter, Boolean.TRUE);
        }
        Log.i(TAG, "iphone sms entry injected");
    }

    private static Method findHeaderMethod(Class<?> adapterClass) {
        for (String name : new String[]{"V", "v"}) {
            try {
                Method m = adapterClass.getDeclaredMethod(name, int.class, View.class);
                if (m.getReturnType() == void.class) return m;
            } catch (Throwable ignored) {
            }
        }
        for (Method m : adapterClass.getDeclaredMethods()) {
            if (m.getReturnType() != void.class) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 2 && p[0] == int.class && p[1] == View.class) return m;
        }
        return null;
    }

    private static View buildRow(Context context) {
        boolean dark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int textPrimary = dark ? 0xFFF3F3F3 : 0xFF1A1A1A;
        int textSecondary = dark ? 0xFF9A9A9E : 0xFF77777B;

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setTag(ROW_TAG);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 28), dp(context, 14), dp(context, 28), dp(context, 14));
        row.setMinimumHeight(dp(context, 91));
        row.setBackground(ripple(context));
        row.setClickable(true);
        row.setFocusable(true);
        row.setTag(ROW_TAG);
        row.setContentDescription("来自iPhone");
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        AppleLogoView icon = new AppleLogoView(context, dark);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(dp(context, 40), dp(context, 40)));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.leftMargin = dp(context, 12);
        texts.setLayoutParams(textLp);

        TextView title = new TextView(context);
        title.setText("来自iPhone");
        title.setTextColor(textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(1);
        texts.addView(title);

        TextView subtitle = new TextView(context);
        refreshSubtitle(context, subtitle);
        observeSubtitle(context, subtitle);
        subtitle.setTextColor(textSecondary);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setMaxLines(1);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(context, 3);
        subtitle.setLayoutParams(subLp);
        texts.addView(subtitle);
        row.addView(texts);

        Drawable arrowDrawable = nativeArrow(context);
        if (arrowDrawable != null) {
            ImageView arrow = new ImageView(context);
            arrow.setImageDrawable(arrowDrawable);
            arrow.setScaleType(ImageView.ScaleType.FIT_CENTER);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(
                    dp(context, 10), dp(context, 16));
            arrowLp.leftMargin = dp(context, 10);
            arrow.setLayoutParams(arrowLp);
            row.addView(arrow);
        } else {
            TextView arrow = new TextView(context);
            arrow.setText("›");
            arrow.setTextColor(textSecondary);
            arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            arrowLp.leftMargin = dp(context, 8);
            arrow.setLayoutParams(arrowLp);
            row.addView(arrow);
        }

        row.setOnClickListener(v -> {
            try {
                Intent intent = new Intent();
                intent.setClassName("io.github.qinwuse.milinkbridge", ACTIVITY_CLASS);
                if (!(v.getContext() instanceof Activity)) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                v.getContext().startActivity(intent);
            } catch (Throwable error) {
                Log.w(TAG, "open iphone sms list failed: " + error);
            }
        });
        container.addView(row);
        return container;
    }

    private static Drawable nativeArrow(Context context) {
        try {
            int id = context.getResources()
                    .getIdentifier("miuix_appcompat_arrow_right", "drawable", "com.android.mms");
            if (id == 0) return null;
            return context.getResources().getDrawable(id, context.getTheme());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final String APPLE_LOGO_PATH =
            "M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014"
            + "-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039"
            + " 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026"
            + " 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415"
            + "-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559"
            + "-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09z"
            + "M15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818"
            + "-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701";

    /** Circular system-style avatar with the Apple logo drawn from a vector path. */
    private static final class AppleLogoView extends View {
        private final boolean dark;
        private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint logoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path logoPath = new Path();
        private final RectF logoBounds = new RectF();

        AppleLogoView(Context context, boolean dark) {
            super(context);
            this.dark = dark;
            circlePaint.setColor(dark ? 0xFF2C2C2E : 0xFFF0F0F2);
            logoPaint.setColor(dark ? Color.WHITE : 0xFF1C1C1E);
            logoPaint.setStyle(Paint.Style.FILL);
            parseSvgPath(APPLE_LOGO_PATH, logoPath);
            logoPath.computeBounds(logoBounds, true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            canvas.drawCircle(cx, cy, Math.min(getWidth(), getHeight()) / 2f, circlePaint);
            float target = Math.min(getWidth(), getHeight()) * 0.56f;
            float scale = Math.min(target / logoBounds.width(), target / logoBounds.height());
            canvas.save();
            canvas.translate(cx - logoBounds.centerX() * scale, cy - logoBounds.centerY() * scale);
            canvas.scale(scale, scale);
            canvas.drawPath(logoPath, logoPaint);
            canvas.restore();
        }

        private static void parseSvgPath(String data, Path out) {
            Matcher matcher = Pattern.compile(
                    "[MmLlCcZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?")
                    .matcher(data);
            List<String> tokens = new ArrayList<>();
            while (matcher.find()) tokens.add(matcher.group());
            char cmd = 0;
            float x = 0f;
            float y = 0f;
            float startX = 0f;
            float startY = 0f;
            int i = 0;
            while (i < tokens.size()) {
                String token = tokens.get(i);
                if (token.length() == 1 && Character.isLetter(token.charAt(0))) {
                    cmd = token.charAt(0);
                    i++;
                    if (cmd == 'Z' || cmd == 'z') {
                        out.close();
                        x = startX;
                        y = startY;
                        cmd = 0;
                    }
                    continue;
                }
                if (cmd == 0) {
                    i++;
                    continue;
                }
                if (cmd == 'M' || cmd == 'm') {
                    float nx = Float.parseFloat(tokens.get(i++));
                    float ny = Float.parseFloat(tokens.get(i++));
                    if (cmd == 'm') {
                        nx += x;
                        ny += y;
                    }
                    out.moveTo(nx, ny);
                    x = nx;
                    y = ny;
                    startX = nx;
                    startY = ny;
                    cmd = cmd == 'm' ? 'l' : 'L';
                } else if (cmd == 'L' || cmd == 'l') {
                    float nx = Float.parseFloat(tokens.get(i++));
                    float ny = Float.parseFloat(tokens.get(i++));
                    if (cmd == 'l') {
                        nx += x;
                        ny += y;
                    }
                    out.lineTo(nx, ny);
                    x = nx;
                    y = ny;
                } else if (cmd == 'C' || cmd == 'c') {
                    float x1 = Float.parseFloat(tokens.get(i++));
                    float y1 = Float.parseFloat(tokens.get(i++));
                    float x2 = Float.parseFloat(tokens.get(i++));
                    float y2 = Float.parseFloat(tokens.get(i++));
                    float nx = Float.parseFloat(tokens.get(i++));
                    float ny = Float.parseFloat(tokens.get(i++));
                    if (cmd == 'c') {
                        x1 += x;
                        y1 += y;
                        x2 += x;
                        y2 += y;
                        nx += x;
                        ny += y;
                    }
                    out.cubicTo(x1, y1, x2, y2, nx, ny);
                    x = nx;
                    y = ny;
                } else {
                    i++;
                }
            }
        }
    }

    private static String buildSubtitle(Context context) {
        int count = 0;
        String latest = "";
        try {
            ContentResolver resolver = context.getContentResolver();
            try (Cursor c = resolver.query(Uri.parse(PROVIDER_URI), null, null, null, null)) {
                if (c != null) {
                    count = c.getCount();
                    if (c.moveToFirst()) {
                        int bodyIdx = c.getColumnIndex("body");
                        int nameIdx = c.getColumnIndex("name");
                        int addrIdx = c.getColumnIndex("address");
                        String body = bodyIdx >= 0 ? c.getString(bodyIdx) : "";
                        String name = nameIdx >= 0 ? c.getString(nameIdx) : "";
                        String addr = addrIdx >= 0 ? c.getString(addrIdx) : "";
                        String who = name != null && !name.trim().isEmpty() ? name : addr;
                        latest = (who == null ? "" : who + "：") + (body == null ? "" : body);
                        latest = latest.replace('\n', ' ');
                    }
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "query iphone sms failed: " + error);
        }
        return count > 0
                ? "共" + count + "条 · " + latest
                : "收到iPhone短信后会显示在这里";
    }

    private static void refreshSubtitle(Context context, TextView subtitle) {
        try {
            subtitle.setText(buildSubtitle(context));
        } catch (Throwable ignored) {
        }
    }

    private static void observeSubtitle(Context context, TextView subtitle) {
        ContentResolver resolver = context.getContentResolver();
        final ContentObserver[] holder = new ContentObserver[1];
        subtitle.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                if (holder[0] != null) return;
                try {
                    ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override
                        public void onChange(boolean selfChange) {
                            refreshSubtitle(context, subtitle);
                        }
                    };
                    resolver.registerContentObserver(Uri.parse(PROVIDER_URI), true, observer);
                    holder[0] = observer;
                    refreshSubtitle(context, subtitle);
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                if (holder[0] == null) return;
                try {
                    resolver.unregisterContentObserver(holder[0]);
                } catch (Throwable ignored) {
                }
                holder[0] = null;
            }
        });
    }

    private static android.graphics.drawable.Drawable ripple(Context context) {
        try {
            TypedValue value = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
            if (value.resourceId != 0) {
                return context.getDrawable(value.resourceId);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static Context fragmentContext(Object fragment) {
        try {
            Method getView = fragment.getClass().getMethod("getView");
            Object view = getView.invoke(fragment);
            if (view instanceof View) return ((View) view).getContext();
        } catch (Throwable ignored) {
        }
        try {
            Method method = fragment.getClass().getMethod("getContext");
            Object value = method.invoke(fragment);
            if (value instanceof Context) return (Context) value;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object findFieldValue(Object target, Class<?> fieldType) throws Exception {
        for (Class<?> clazz = target.getClass(); clazz != null; clazz = clazz.getSuperclass()) {
            for (Field field : clazz.getDeclaredFields()) {
                if (!fieldType.isAssignableFrom(field.getType())) continue;
                field.setAccessible(true);
                Object value = field.get(target);
                if (value != null) return value;
            }
        }
        return null;
    }
}