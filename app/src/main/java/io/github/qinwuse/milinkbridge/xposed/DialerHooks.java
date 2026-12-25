package io.github.qinwuse.milinkbridge.xposed;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import io.github.libxposed.api.XposedModule;
import io.github.qinwuse.milinkbridge.data.BridgeContract;
import org.json.JSONObject;

/**
 * Adds a route selector next to Xiaomi's dial button and dials directly through
 * the selected route (iPhone HFP or the currently inserted SIM card).
 */
final class DialerHooks {
    private static final String TAG = "MiLinkBridgeDialer";
    private static final String FRAGMENT_CLASS =
            "com.android.contacts.list.TwelveKeyDialerFragment";
    private static final String CONTACTS_PKG = "com.android.contacts";
    private static final String BT_PACKAGE = "com.android.bluetooth";
    private static final String ROUTE_TAG = "mlb_dial_route_button";
    private static final String PREFS = "milinkbridge_dialer";
    private static final String PREF_ROUTE = "selected_route";
    private static final String ROUTE_IPHONE = "iphone";
    private static final String ROUTE_SIM_PREFIX = "sim:";
    private static final ThreadLocal<Boolean> BYPASS = new ThreadLocal<>();

    private DialerHooks() {
    }

    static int install(XposedModule module, ClassLoader cl) {
        int ok = 0;
        try {
            Class<?> fragmentClass = cl.loadClass(FRAGMENT_CLASS);
            Method dial = fragmentClass.getDeclaredMethod("e5", int.class);
            module.hook(dial).intercept(chain -> {
                if (Boolean.TRUE.equals(BYPASS.get())) {
                    return chain.proceed();
                }
                Object fragment = chain.getThisObject();
                try {
                    if (handleDial(fragment)) {
                        return null;
                    }
                } catch (Throwable error) {
                    Log.w(TAG, "dial intercept error: " + error);
                }
                return chain.proceed();
            });
            Log.i(TAG, "hook dialer e5(int) ok");
            ok++;
        } catch (Throwable error) {
            Log.e(TAG, "hook dialer failed", error);
        }
        try {
            Class<?> fragmentClass = cl.loadClass(FRAGMENT_CLASS);
            Method resume = fragmentClass.getDeclaredMethod("onResume");
            module.hook(resume).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    ensureRouteUi(chain.getThisObject());
                } catch (Throwable error) {
                    Log.w(TAG, "ensure route ui failed: " + error);
                }
                return result;
            });
            Log.i(TAG, "hook dialer onResume ok");
            ok++;
        } catch (Throwable error) {
            Log.e(TAG, "hook dialer onResume failed", error);
        }
        return ok;
    }

    /** Returns true when the call was handled by the selected route and the original e5 should be skipped. */
    private static boolean handleDial(Object fragment) throws Exception {
        Context context = fragmentContext(fragment);
        if (context == null) return false;
        if (!BridgeClient.isDialerIphoneSelectorEnabled(context)) return false;
        String number = dialedNumber(fragment);
        if (number == null || number.trim().isEmpty()) return false;
        String trimmed = number.trim();
        if (trimmed.startsWith("*") || trimmed.startsWith("#")) return false;
        if (!(context instanceof Activity)) return false;
        Activity activity = (Activity) context;
        if (activity.isFinishing() || activity.isDestroyed()) return false;

        TelecomManager telecom = (TelecomManager) activity.getSystemService(Context.TELECOM_SERVICE);
        boolean hfpConnected = isHfpConnected(context);
        PhoneAccountHandle iphoneHandle = findHfpAccount(telecom);
        boolean iphoneReady = hfpConnected && iphoneHandle != null;
        List<SimOption> sims = activeSims(context);
        String route = resolveRoute(context, sims, iphoneReady);

        if (ROUTE_IPHONE.equals(route)) {
            if (iphoneReady && iphoneHandle != null) {
                dialViaIphone(activity, fragment, trimmed, iphoneHandle);
            } else {
                Toast.makeText(activity,
                        hfpConnected ? "iPhone通话服务未就绪，请重新连接iPhone"
                                : "iPhone当前未连接，请先连接iPhone",
                        Toast.LENGTH_SHORT).show();
            }
            Log.i(TAG, "dial route=iphone number=" + maskNumber(trimmed) + " ready=" + iphoneReady);
            return true;
        }

        int slot = parseSimSlot(route);
        SimOption target = null;
        for (SimOption sim : sims) {
            if (sim.slot == slot) {
                target = sim;
                break;
            }
        }
        if (target == null && !sims.isEmpty()) target = sims.get(0);
        if (target == null) return false;
        dialViaSim(fragment, target.slot);
        Log.i(TAG, "dial route=sim" + target.slot + " number=" + maskNumber(trimmed));
        return true;
    }

    private static void dialViaSim(Object fragment, int slot) {
        BYPASS.set(Boolean.TRUE);
        try {
            Method e5 = fragment.getClass().getMethod("e5", int.class);
            e5.setAccessible(true);
            e5.invoke(fragment, slot);
        } catch (Throwable error) {
            Log.w(TAG, "dial via sim failed: " + error);
        } finally {
            BYPASS.remove();
        }
    }

    private static void dialViaIphone(Activity activity, Object fragment, String number,
                                      PhoneAccountHandle handle) {
        try {
            TelecomManager telecom =
                    (TelecomManager) activity.getSystemService(Context.TELECOM_SERVICE);
            if (telecom == null) return;
            Bundle extras = new Bundle();
            extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle);
            extras.putBoolean("android.telecom.extra.START_CALL_WITH_RTT", false);
            Uri uri = Uri.fromParts("tel", number, null);
            telecom.placeCall(uri, extras);
            Log.i(TAG, "placeCall via iPhone number=" + maskNumber(number));
            clearDialInput(fragment);
        } catch (Throwable error) {
            Log.w(TAG, "placeCall via iPhone failed: " + error);
            Toast.makeText(activity, "通过iPhone拨号失败", Toast.LENGTH_SHORT).show();
        }
    }

    private static void clearDialInput(Object fragment) {
        try {
            Field controllerField = fragment.getClass().getDeclaredField("f8393y");
            controllerField.setAccessible(true);
            Object controller = controllerField.get(fragment);
            if (controller == null) return;
            Method clear = controller.getClass().getMethod("x", boolean.class, boolean.class);
            clear.setAccessible(true);
            clear.invoke(controller, true, true);
        } catch (Throwable error) {
            Log.w(TAG, "clear dial input failed: " + error);
        }
    }

    private static void ensureRouteUi(Object fragment) {
        Context context = fragmentContext(fragment);
        if (!(context instanceof Activity)) return;
        Activity activity = (Activity) context;
        if (!BridgeClient.isDialerIphoneSelectorEnabled(context)) {
            removeRouteButton(activity);
            return;
        }
        int barContainerId = context.getResources()
                .getIdentifier("action_bar_container", "id", CONTACTS_PKG);
        int actionBarId = context.getResources()
                .getIdentifier("action_bar", "id", CONTACTS_PKG);
        View barCandidate = activity.findViewById(barContainerId);
        if (!(barCandidate instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) barCandidate;
        View actionBar = actionBarId != 0 ? activity.findViewById(actionBarId) : null;

        View existing = activity.getWindow().getDecorView().findViewWithTag(ROUTE_TAG);
        TextView button;
        if (existing instanceof TextView) {
            button = (TextView) existing;
            ViewGroup parent = (ViewGroup) button.getParent();
            if (parent == container) parent.removeView(button);
        } else {
            button = createRouteButton(context, fragment);
            bindRouteObserver(button, fragment);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP);
        lp.leftMargin = dp(context, 16);
        container.addView(button, lp);
        alignRouteButton(context, container, actionBar, button);
        updateRouteButton(context, button, fragment);
    }

    private static void removeRouteButton(Activity activity) {
        try {
            View existing = activity.getWindow().getDecorView().findViewWithTag(ROUTE_TAG);
            if (existing != null && existing.getParent() instanceof ViewGroup) {
                ((ViewGroup) existing.getParent()).removeView(existing);
            }
        } catch (Throwable error) {
            Log.w(TAG, "remove route button failed: " + error);
        }
    }

    private static void alignRouteButton(Context context, View container,
                                         View actionBar, View button) {
        container.post(() -> {
            if (button.getParent() != container) return;
            ViewGroup.LayoutParams raw = button.getLayoutParams();
            if (!(raw instanceof FrameLayout.LayoutParams)) return;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            int top = dp(context, 14);
            if (actionBar != null && actionBar.getHeight() > 0) {
                int[] containerLoc = new int[2];
                int[] barLoc = new int[2];
                container.getLocationOnScreen(containerLoc);
                actionBar.getLocationOnScreen(barLoc);
                top = Math.max(0, barLoc[1] - containerLoc[1]
                        + (actionBar.getHeight() - button.getHeight()) / 2);
            }
            lp.gravity = Gravity.START | Gravity.TOP;
            lp.leftMargin = dp(context, 16);
            lp.topMargin = top;
            button.setLayoutParams(lp);
        });
    }

    private static TextView createRouteButton(Context context, Object fragment) {
        TextView button = new TextView(context);
        button.setTag(ROUTE_TAG);
        button.setSingleLine(true);
        button.setIncludeFontPadding(false);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setPadding(dp(context, 16), dp(context, 11), dp(context, 16), dp(context, 11));
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(v -> {
            try {
                Activity activity = getActivity(fragment);
                if (activity == null && v.getContext() instanceof Activity) {
                    activity = (Activity) v.getContext();
                }
                if (activity != null) showRouteChooser(activity, fragment);
            } catch (Throwable error) {
                Log.w(TAG, "route button click failed: " + error);
            }
        });
        return button;
    }

    private static Activity getActivity(Object fragment) {
        try {
            Method method = fragment.getClass().getMethod("getActivity");
            Object value = method.invoke(fragment);
            if (value instanceof Activity) return (Activity) value;
        } catch (Throwable ignored) {
        }
        Context context = fragmentContext(fragment);
        return context instanceof Activity ? (Activity) context : null;
    }

    private static void showRouteChooser(Activity activity, Object fragment) {
        TelecomManager telecom =
                (TelecomManager) activity.getSystemService(Context.TELECOM_SERVICE);
        boolean hfpConnected = isHfpConnected(activity);
        PhoneAccountHandle iphoneHandle = findHfpAccount(telecom);
        boolean iphoneReady = hfpConnected && iphoneHandle != null;
        List<SimOption> sims = activeSims(activity);
        String current = resolveRoute(activity, sims, iphoneReady);

        List<String> labels = new ArrayList<>();
        List<String> subtitles = new ArrayList<>();
        List<String> values = new ArrayList<>();
        labels.add("iPhone");
        subtitles.add(iphoneReady ? "通过iPhone拨出" : "当前未连接");
        values.add(ROUTE_IPHONE);
        for (SimOption sim : sims) {
            labels.add(sim.label);
            subtitles.add("使用本机SIM卡拨出");
            values.add(ROUTE_SIM_PREFIX + sim.slot);
        }
        int checked = values.indexOf(current);
        if (checked < 0) checked = 0;
        final int checkedIndex = checked;
        activity.runOnUiThread(() -> {
            try {
                showHyperOsRouteDialog(activity, fragment, labels, subtitles, values, checkedIndex);
            } catch (Throwable error) {
                Log.w(TAG, "show route chooser failed: " + error);
            }
        });
    }

    private static void showHyperOsRouteDialog(Activity activity, Object fragment,
                                               List<String> labels, List<String> subtitles,
                                               List<String> values, int checkedIndex) {
        boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int textPrimary = dark ? 0xFFF3F3F3 : 0xFF1A1A1A;
        int textSecondary = dark ? 0xFF9A9A9E : 0xFF77777B;
        int accent = dark ? 0xFF84AFFF : 0xFF3482FF;
        int dividerColor = dark ? 0x1FFFFFFF : 0x14000000;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setColor(dark ? 0xFF2C2C2E : 0xFFFFFFFF);
        cardBg.setCornerRadius(dp(activity, 24));
        card.setBackground(cardBg);
        card.setClipToOutline(true);

        TextView title = new TextView(activity);
        title.setText("选择拨号方式");
        title.setTextColor(textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(dp(activity, 24), dp(activity, 24),
                dp(activity, 24), dp(activity, 8));
        card.addView(title);

        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            LinearLayout option = new LinearLayout(activity);
            option.setOrientation(LinearLayout.HORIZONTAL);
            option.setGravity(Gravity.CENTER_VERTICAL);
            option.setMinimumHeight(dp(activity, 56));
            option.setPadding(dp(activity, 24), dp(activity, 10),
                    dp(activity, 20), dp(activity, 10));
            option.setClickable(true);
            option.setFocusable(true);
            TypedValue bgValue = new TypedValue();
            if (activity.getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackground, bgValue, true)
                    && bgValue.resourceId != 0) {
                option.setBackgroundResource(bgValue.resourceId);
            }

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            texts.setLayoutParams(textsLp);

            TextView name = new TextView(activity);
            name.setText(labels.get(i));
            name.setTextColor(textPrimary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            name.setSingleLine(true);
            texts.addView(name);

            String subtitle = subtitles.get(i);
            if (subtitle != null && !subtitle.isEmpty()) {
                TextView sub = new TextView(activity);
                sub.setText(subtitle);
                sub.setTextColor(textSecondary);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                sub.setSingleLine(true);
                LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                subLp.topMargin = dp(activity, 2);
                texts.addView(sub, subLp);
            }
            option.addView(texts);

            TextView check = new TextView(activity);
            int checkSize = dp(activity, 22);
            check.setLayoutParams(new LinearLayout.LayoutParams(checkSize, checkSize));
            check.setGravity(Gravity.CENTER);
            check.setText("✓");
            check.setTextColor(0xFFFFFFFF);
            check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            check.setTypeface(Typeface.DEFAULT_BOLD);
            check.setIncludeFontPadding(false);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(accent);
            check.setBackground(circle);
            check.setVisibility(i == checkedIndex ? View.VISIBLE : View.INVISIBLE);
            LinearLayout.LayoutParams checkLp =
                    (LinearLayout.LayoutParams) check.getLayoutParams();
            checkLp.leftMargin = dp(activity, 12);
            check.setLayoutParams(checkLp);
            option.addView(check);

            option.setOnClickListener(v -> {
                saveDefaultRoute(activity, values.get(index));
                dialog.dismiss();
                ensureRouteUi(fragment);
            });
            card.addView(option);
        }

        View divider = new View(activity);
        divider.setBackgroundColor(dividerColor);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 0.5f)));
        dividerLp.leftMargin = dp(activity, 24);
        dividerLp.rightMargin = dp(activity, 24);
        divider.setLayoutParams(dividerLp);
        card.addView(divider);

        TextView cancel = new TextView(activity);
        cancel.setText("取消");
        cancel.setTextColor(accent);
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        cancel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        cancel.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        cancel.setMinHeight(dp(activity, 52));
        cancel.setPadding(dp(activity, 24), dp(activity, 8),
                dp(activity, 24), dp(activity, 8));
        cancel.setClickable(true);
        cancel.setFocusable(true);
        TypedValue cancelBg = new TypedValue();
        if (activity.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, cancelBg, true)
                && cancelBg.resourceId != 0) {
            cancel.setBackgroundResource(cancelBg.resourceId);
        }
        cancel.setOnClickListener(v -> dialog.dismiss());
        card.addView(cancel);

        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setGravity(Gravity.CENTER);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.6f);
            int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(dp(activity, 360),
                    screenWidth - dp(activity, 48)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }

    private static void updateRouteButton(Context context, TextView button, Object fragment) {
        try {
            TelecomManager telecom =
                    (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
            boolean hfpConnected = isHfpConnected(context);
            PhoneAccountHandle iphoneHandle = findHfpAccount(telecom);
            boolean iphoneReady = hfpConnected && iphoneHandle != null;
            List<SimOption> sims = activeSims(context);
            String route = resolveRoute(context, sims, iphoneReady);
            boolean isIphone = ROUTE_IPHONE.equals(route);
            String label;
            if (isIphone) {
                label = iphoneReady ? "iPhone" : "iPhone未连接";
            } else {
                int slot = parseSimSlot(route);
                label = sims.size() > 1 ? "卡" + (slot + 1) : "本机";
            }
            button.setText(label + " ▾");

            boolean dark = (context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int fill = dark ? 0x26FFFFFF : 0xFFF0F0F2;
            int stroke = dark ? 0x33FFFFFF : 0x1A000000;
            int textColor;
            if (isIphone) {
                textColor = iphoneReady
                        ? (dark ? 0xFF84AFFF : 0xFF3482FF)
                        : (dark ? 0xFF9A9A9E : 0xFF77777B);
            } else {
                textColor = dark ? 0xFFF3F3F3 : 0xFF1A1A1A;
            }
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadius(dp(context, 100));
            shape.setColor(fill);
            shape.setStroke(Math.max(1, dp(context, 1)), stroke);
            RippleDrawable ripple = new RippleDrawable(
                    ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x1F000000), shape, null);
            button.setBackground(ripple);
            button.setTextColor(textColor);
            button.setContentDescription("当前拨号方式："
                    + (isIphone ? (iphoneReady ? "iPhone" : "iPhone未连接") : label));
        } catch (Throwable error) {
            Log.w(TAG, "update route button failed: " + error);
        }
    }

    private static void bindRouteObserver(TextView button, Object fragment) {
        final ContentObserver[] holder = new ContentObserver[1];
        button.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                if (holder[0] != null) return;
                try {
                    ContentResolver resolver = v.getContext().getContentResolver();
                    ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override
                        public void onChange(boolean selfChange) {
                            updateRouteButton(v.getContext(), button, fragment);
                        }
                    };
                    resolver.registerContentObserver(BridgeContract.URI_STATUS, true, observer);
                    holder[0] = observer;
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                if (holder[0] == null) return;
                try {
                    v.getContext().getContentResolver().unregisterContentObserver(holder[0]);
                } catch (Throwable ignored) {
                }
                holder[0] = null;
            }
        });
    }

    private static String resolveRoute(Context context, List<SimOption> sims, boolean iphoneReady) {
        // The module settings and the Phone app selector share one route value in
        // the bridge config. Fall back to the old Contacts-local preference when
        // the config has not been written yet (upgrade compatibility).
        String configured = BridgeClient.getDefaultDialRoute(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = configured.isEmpty() ? prefs.getString(PREF_ROUTE, null) : configured;
        if (ROUTE_IPHONE.equals(saved)) return ROUTE_IPHONE;
        if (saved != null && saved.startsWith(ROUTE_SIM_PREFIX)) {
            if ("sim:auto".equals(saved)) {
                if (!sims.isEmpty()) return ROUTE_SIM_PREFIX + sims.get(0).slot;
            } else {
                int slot = parseSimSlot(saved);
                for (SimOption sim : sims) {
                    if (sim.slot == slot) return saved;
                }
            }
            if (!sims.isEmpty()) return ROUTE_SIM_PREFIX + sims.get(0).slot;
            return ROUTE_IPHONE;
        }
        // "auto" / unset: prefer iPhone, otherwise use the first inserted SIM.
        if (iphoneReady || sims.isEmpty()) return ROUTE_IPHONE;
        return ROUTE_SIM_PREFIX + sims.get(0).slot;
    }

    private static void saveDefaultRoute(Context context, String route) {
        saveRoute(context, route);
        try {
            JSONObject root = null;
            try (Cursor cursor = context.getContentResolver().query(
                    BridgeContract.URI_CONFIG, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(BridgeContract.COL_JSON);
                    if (index >= 0) {
                        String json = cursor.getString(index);
                        if (json != null && !json.isEmpty()) root = new JSONObject(json);
                    }
                }
            }
            if (root == null) root = new JSONObject();
            root.put(BridgeContract.KEY_DEFAULT_DIAL_ROUTE, route);
            ContentValues values = new ContentValues();
            values.put(BridgeContract.COL_JSON, root.toString());
            context.getContentResolver().update(BridgeContract.URI_CONFIG, values, null, null);
        } catch (Throwable error) {
            Log.w(TAG, "save dial route to config failed: " + error);
        }
        BridgeClient.reloadConfig(context);
    }

    private static void saveRoute(Context context, String route) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(PREF_ROUTE, route).apply();
    }

    private static int parseSimSlot(String route) {
        if (route == null || !route.startsWith(ROUTE_SIM_PREFIX)) return -1;
        try {
            return Integer.parseInt(route.substring(ROUTE_SIM_PREFIX.length()));
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static Context fragmentContext(Object fragment) {
        try {
            Field field = fragment.getClass().getDeclaredField("f8360g");
            field.setAccessible(true);
            Object value = field.get(fragment);
            if (value instanceof Context) return (Context) value;
        } catch (Throwable ignored) {
        }
        try {
            Method method = fragment.getClass().getMethod("getContext");
            Object value = method.invoke(fragment);
            if (value instanceof Context) return (Context) value;
        } catch (Throwable ignored) {
        }
        try {
            Method method = fragment.getClass().getMethod("getActivity");
            Object value = method.invoke(fragment);
            if (value instanceof Context) return (Context) value;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String dialedNumber(Object fragment) {
        try {
            Method method = fragment.getClass().getDeclaredMethod("k");
            method.setAccessible(true);
            Object value = method.invoke(fragment);
            return value instanceof String ? (String) value : null;
        } catch (Throwable error) {
            Log.w(TAG, "read dialed number failed: " + error);
            return null;
        }
    }

    private static boolean isHfpConnected(Context context) {
        try (Cursor cursor = context.getContentResolver()
                .query(BridgeContract.URI_STATUS, null, null, null, null)) {
            if (cursor == null) return false;
            int keyIndex = cursor.getColumnIndex(BridgeContract.COL_KEY);
            int valueIndex = cursor.getColumnIndex(BridgeContract.COL_VALUE);
            if (keyIndex < 0 || valueIndex < 0) return false;
            while (cursor.moveToNext()) {
                if (BridgeContract.STATUS_HFP_CONNECTED.equals(cursor.getString(keyIndex))) {
                    return "1".equals(cursor.getString(valueIndex));
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "hfp status query failed: " + error);
        }
        return false;
    }

    private static PhoneAccountHandle findHfpAccount(TelecomManager telecom) {
        if (telecom == null) return null;
        try {
            List<PhoneAccountHandle> handles = telecom.getCallCapablePhoneAccounts();
            if (handles == null) return null;
            PhoneAccountHandle fallback = null;
            for (Object item : handles) {
                if (!(item instanceof PhoneAccountHandle)) continue;
                PhoneAccountHandle handle = (PhoneAccountHandle) item;
                ComponentName cn = handle.getComponentName();
                if (cn == null || !BT_PACKAGE.equals(cn.getPackageName())) continue;
                String name = String.valueOf(cn.getClassName()).toLowerCase();
                if (name.contains("hfp")) return handle;
                if (fallback == null) fallback = handle;
            }
            return fallback;
        } catch (Throwable error) {
            Log.w(TAG, "getPhoneAccounts failed: " + error);
        }
        return null;
    }

    private static List<SimOption> activeSims(Context context) {
        List<SimOption> result = new ArrayList<>();
        try {
            SubscriptionManager sm = (SubscriptionManager)
                    context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return result;
            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null || list.isEmpty()) return result;
            for (SubscriptionInfo info : list) {
                int slot = 0;
                try {
                    Object value = info.getClass().getMethod("getSlotIndex").invoke(info);
                    if (value instanceof Integer) slot = (Integer) value;
                } catch (Throwable ignored) {
                }
                CharSequence display = null;
                CharSequence carrier = null;
                try {
                    Object value = info.getDisplayName();
                    if (value instanceof CharSequence) display = (CharSequence) value;
                } catch (Throwable ignored) {
                }
                try {
                    carrier = info.getCarrierName();
                } catch (Throwable ignored) {
                }
                String name = display == null ? "" : display.toString().trim();
                if (name.isEmpty() && carrier != null) name = carrier.toString().trim();
                if (name.isEmpty()) name = "SIM" + (slot + 1);
                result.add(new SimOption(slot, name));
            }
            Collections.sort(result, Comparator.comparingInt(o -> o.slot));
            boolean multiple = result.size() > 1;
            if (multiple) {
                for (int i = 0; i < result.size(); i++) {
                    SimOption option = result.get(i);
                    result.set(i, new SimOption(option.slot,
                            "卡" + (option.slot + 1) + " · " + option.label));
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "read sims failed: " + error);
        }
        return result;
    }

    private static String maskNumber(String number) {
        if (number == null || number.length() <= 4) return "***";
        return "***" + number.substring(number.length() - 4);
    }

    private static final class SimOption {
        final int slot;
        final String label;

        SimOption(int slot, String label) {
            this.slot = slot;
            this.label = label;
        }
    }
}