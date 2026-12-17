package io.github.qinwuse.milinkbridge.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.qinwuse.milinkbridge.BuildConfig;
import io.github.qinwuse.milinkbridge.R;
import io.github.qinwuse.milinkbridge.data.BridgeContract;
import io.github.qinwuse.milinkbridge.icon.AppIconResolver;
import io.github.qinwuse.milinkbridge.icon.IconPackImporter;
import io.github.qinwuse.milinkbridge.icon.IconStore;

import org.json.JSONObject;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * HyperOS-styled dashboard: shows sync stats, lets the user toggle sync per
 * iOS app and browse the history of synced / blocked iPhone notifications.
 */
public class MainActivity extends Activity {
    private static final String TAG = "MiLinkBridgeUI";
    private static final String PREFS_NAME = "milinkbridge_ui";
    private static final String KEY_THEME = "theme_mode";
    private static final String THEME_SYSTEM = "system";
    private static final String THEME_LIGHT = "light";
    private static final String THEME_DARK = "dark";
    private static final String[] THEME_VALUES = {THEME_SYSTEM, THEME_LIGHT, THEME_DARK};
    private static final String[] THEME_NAMES = {"跟随系统", "浅色模式", "深色模式"};

    private static final String MI_LINK_PACKAGE = "com.milink.service";
    private static final int REQUEST_IMPORT_PACK = 4001;
    private static final String[] REGION_CODES = {"cn", "hk", "tw", "us", "jp", "kr", "sg", "gb", "de", "fr"};
    private static final String[] REGION_NAMES = {
            "中国大陆 (CN)", "中国香港 (HK)", "中国台湾 (TW)", "美国 (US)", "日本 (JP)",
            "韩国 (KR)", "新加坡 (SG)", "英国 (GB)", "德国 (DE)", "法国 (FR)"
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> disabledApps = new LinkedHashSet<>();
    private final Set<String> reloadRequested = new HashSet<>();
    private final Set<String> autoFetchAttempted = new HashSet<>();
    private final ExecutorService iconIo = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-IconPull");
        thread.setDaemon(true);
        return thread;
    });

    private ScrollView scroll;
    private TextView tvVersion;
    private TextView tvStatToday;
    private TextView tvStatApps;
    private TextView tvStatBlocked;
    private TextView tabApps;
    private TextView tabHistory;
    private LinearLayout sectionApps;
    private LinearLayout sectionHistory;
    private LinearLayout containerApps;
    private LinearLayout containerHistory;
    private TextView btnPullIcons;
    private TextView tvRegionValue;
    private TextView btnTheme;
    private TextView btnUpdate;
    private TextView tvCustomPackStatus;
    private TextView btnImportPack;
    private TextView btnClearPack;
    private HyperSwitch switchDedup;
    private HyperSwitch switchDebug;
    private TextView tvKeepAliveMode;
    private HyperSwitch switchAutoIcon;
    private View heroCard;
    private View statusDot;
    private TextView tvStatusTitle;
    private TextView tvStatusDetail;
    private String statusDetailFull = "";

    private final List<HistoryItem> history = new ArrayList<>();
    private boolean showAppsTab = true;
    private boolean reloadScheduled = false;
    private boolean pullingIcons = false;
    private boolean importingPack = false;
    private boolean autoFetchRunning = false;
    private boolean dedupEnabled = true;
    private boolean debugRepush = false;
    private boolean autoIconEnabled = true;
    private String appStoreRegion = BridgeContract.DEFAULT_REGION;

    private final ContentObserver historyObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            loadData();
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        // Use a configuration-context wrapper so values/colors vs values-night/colors
        // are selected according to the user's choice, independent of the system.
        Context base = newBase;
        String mode = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME, THEME_SYSTEM);
        if (!THEME_SYSTEM.equals(mode)) {
            Configuration config = new Configuration(base.getResources().getConfiguration());
            int night = THEME_DARK.equals(mode)
                    ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                base = base.createConfigurationContext(config);
            }
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupWindow();
        setContentView(R.layout.activity_main);
        bindViews();
        setupInsets();
        tvVersion.setText("MiLink Bridge · v" + BuildConfig.VERSION_NAME);
        tabApps.setOnClickListener(v -> selectTab(true));
        tabHistory.setOnClickListener(v -> selectTab(false));
        findViewById(R.id.btn_refresh).setOnClickListener(v -> {
            loadData();
            Toast.makeText(this, "已刷新", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btn_clear).setOnClickListener(v -> confirmClearHistory());
        btnPullIcons.setOnClickListener(v -> startPullIcons());
        tvRegionValue.setOnClickListener(v -> showRegionDialog());
        btnTheme.setOnClickListener(v -> showThemeDialog());
        btnUpdate.setOnClickListener(v -> checkForUpdate());
        btnImportPack.setOnClickListener(v -> openIconPackPicker());
        btnClearPack.setOnClickListener(v -> confirmClearCustomPack());
        switchDedup.setOnCheckedChangeListener((button, checked) -> {
            dedupEnabled = checked;
            saveConfig();
            Toast.makeText(this,
                    checked ? "已开启通知去重" : "已关闭通知去重",
                    Toast.LENGTH_SHORT).show();
        });
        switchDebug.setOnCheckedChangeListener((button, checked) -> {
            debugRepush = checked;
            saveConfig();
            Toast.makeText(this,
                    checked ? "已开启调试模式：服务重启后将重推全部通知"
                            : "已关闭调试模式：重启后不再重推旧通知",
                    Toast.LENGTH_SHORT).show();
        });
        switchAutoIcon.setOnCheckedChangeListener((button, checked) -> {
            autoIconEnabled = checked;
            saveConfig();
            Toast.makeText(this,
                    checked ? "已开启自动拉取图标（先中国大陆，后美国）"
                            : "已关闭自动拉取图标",
                    Toast.LENGTH_SHORT).show();
            if (checked) autoFetchIconsIfNeeded();
        });
        tvKeepAliveMode.setOnClickListener(v -> showKeepAliveDialog());
        heroCard.setOnClickListener(v -> showStatusDetail());
        updateRegionLabel();
        updateKeepAliveLabel();
        // Re-apply root keep-alive silently only when root mode is selected.
        if (RootKeepAlive.MODE_ROOT.equals(RootKeepAlive.getMode(this))) {
            RootKeepAlive.applyAsync(this, true, null);
        }
        selectTab(true);
        loadData();
        Log.i(TAG, "theme=" + prefs().getString(KEY_THEME, THEME_SYSTEM)
                + " night=" + isNightMode()
                + " prefsLightResource=" + getColor(R.color.bg_page));
    }

    @Override
    protected void onResume() {
        super.onResume();
        getContentResolver().registerContentObserver(BridgeContract.URI_HISTORY, true, historyObserver);
        updateCustomPackLabel();
        loadData();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_PACK || resultCode != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        if (importingPack) return;
        final Uri uri = data.getData();
        importingPack = true;
        btnImportPack.setEnabled(false);
        btnImportPack.setText("正在导入…");
        final Context app = getApplicationContext();
        iconIo.execute(() -> {
            int count = 0;
            String error = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("无法打开所选文件");
                count = IconPackImporter.importZip(app, in);
            } catch (Throwable t) {
                error = t.getMessage();
                if (error == null || error.isEmpty()) error = t.toString();
                Log.w(TAG, "import icon pack failed", t);
            }
            final int imported = count;
            final String err = error;
            handler.post(() -> {
                importingPack = false;
                btnImportPack.setEnabled(true);
                btnImportPack.setText("导入 ZIP 图标包");
                if (isFinishing() || isDestroyed()) return;
                if (err == null) {
                    IconStore.clearMemoryCache();
                    reloadRequested.clear();
                    updateCustomPackLabel();
                    loadData();
                    Toast.makeText(MainActivity.this,
                            "导入完成：" + imported + " 个自定义图标", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(MainActivity.this,
                            "导入失败：" + err, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            getContentResolver().unregisterContentObserver(historyObserver);
        } catch (Throwable ignored) {
        }
    }

    private void setupWindow() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        boolean night = isNightMode();
        int flags = 0;
        if (!night) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    private boolean isNightMode() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private void showThemeDialog() {
        String current = prefs().getString(KEY_THEME, THEME_SYSTEM);
        int checked = Arrays.asList(THEME_VALUES).indexOf(current);
        if (checked < 0) checked = 0;
        new AlertDialog.Builder(this)
                .setTitle("外观模式")
                .setSingleChoiceItems(THEME_NAMES, checked, (dialog, which) -> {
                    String chosen = THEME_VALUES[which];
                    prefs().edit().putString(KEY_THEME, chosen).commit();
                    dialog.dismiss();
                    Toast.makeText(this, "已切换：" + THEME_NAMES[which], Toast.LENGTH_SHORT).show();
                    handler.postDelayed(this::recreate, 300);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void bindViews() {
        scroll = findViewById(R.id.scroll);
        tvVersion = findViewById(R.id.tv_version);
        tvStatToday = findViewById(R.id.tv_stat_today);
        tvStatApps = findViewById(R.id.tv_stat_apps);
        tvStatBlocked = findViewById(R.id.tv_stat_blocked);
        tabApps = findViewById(R.id.tab_apps);
        tabHistory = findViewById(R.id.tab_history);
        sectionApps = findViewById(R.id.section_apps);
        sectionHistory = findViewById(R.id.section_history);
        containerApps = findViewById(R.id.container_apps);
        containerHistory = findViewById(R.id.container_history);
        btnPullIcons = findViewById(R.id.btn_pull_icons);
        tvRegionValue = findViewById(R.id.tv_region_value);
        btnTheme = findViewById(R.id.btn_theme);
        btnUpdate = findViewById(R.id.btn_update);
        tvCustomPackStatus = findViewById(R.id.tv_custom_pack_status);
        btnImportPack = findViewById(R.id.btn_import_pack);
        btnClearPack = findViewById(R.id.btn_clear_pack);
        switchDedup = findViewById(R.id.switch_dedup);
        switchDebug = findViewById(R.id.switch_debug);
        switchAutoIcon = findViewById(R.id.switch_auto_icon);
        tvKeepAliveMode = findViewById(R.id.tv_keepalive_mode);
        heroCard = findViewById(R.id.hero_card);
        statusDot = findViewById(R.id.status_dot);
        tvStatusTitle = findViewById(R.id.tv_status_title);
        tvStatusDetail = findViewById(R.id.tv_status_detail);
    }

    private void setupInsets() {
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(0, bars.top, 0, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        scroll.requestApplyInsets();
    }

    private void selectTab(boolean apps) {
        showAppsTab = apps;
        sectionApps.setVisibility(apps ? View.VISIBLE : View.GONE);
        sectionHistory.setVisibility(apps ? View.GONE : View.VISIBLE);
        tabApps.setBackgroundResource(apps ? R.drawable.bg_segment_selected : 0);
        tabHistory.setBackgroundResource(apps ? 0 : R.drawable.bg_segment_selected);
        tabApps.setTextColor(getColor(apps ? R.color.text_primary : R.color.text_secondary));
        tabHistory.setTextColor(getColor(apps ? R.color.text_secondary : R.color.text_primary));
    }

    private void loadData() {
        loadConfig();
        loadHistory();
        updateStatus();
        updateHero();
        renderApps();
        renderHistory();
        autoFetchIconsIfNeeded();
    }

    private static String rootErrorMessage(String detail) {
        if (detail == null || detail.isEmpty()) return "未获得授权";
        if (detail.contains("NO_SU")) return "未找到 su（请确认已安装 KernelSU/Magisk）";
        if (detail.contains("TIMEOUT")) return "等待授权超时";
        if (detail.contains("MILINK_FAIL")) return "保活守护进程启动失败";
        String compact = detail.replace('\n', ' ').trim();
        if (compact.length() > 120) compact = compact.substring(0, 120) + "…";
        return compact;
    }

    // ------------------------------------------------------------ keep-alive

    private void updateKeepAliveLabel() {
        if (tvKeepAliveMode == null) return;
        String mode = RootKeepAlive.getMode(this);
        if (RootKeepAlive.MODE_ROOT.equals(mode)) {
            tvKeepAliveMode.setText("Root 自动 ▾");
        } else if (RootKeepAlive.MODE_MANUAL.equals(mode)) {
            tvKeepAliveMode.setText("手动设置 ▾");
        } else {
            tvKeepAliveMode.setText("关闭 ▾");
        }
    }

    private void showKeepAliveDialog() {
        String current = RootKeepAlive.getMode(this);
        final String[] modes = {
                RootKeepAlive.MODE_OFF, RootKeepAlive.MODE_ROOT, RootKeepAlive.MODE_MANUAL
        };
        String[] names = {"关闭", "Root 自动保活", "手动设置（无需 Root）"};
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i].equals(current)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("后台保活方式")
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    dialog.dismiss();
                    selectKeepAliveMode(modes[which]);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void selectKeepAliveMode(String mode) {
        final String previous = RootKeepAlive.getMode(this);
        if (RootKeepAlive.MODE_OFF.equals(mode)) {
            RootKeepAlive.setMode(this, RootKeepAlive.MODE_OFF);
            updateKeepAliveLabel();
            if (RootKeepAlive.MODE_ROOT.equals(previous)) {
                RootKeepAlive.applyAsync(this, false, (ok, detail) -> runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, "后台保活已关闭", Toast.LENGTH_SHORT).show();
                }));
            } else {
                Toast.makeText(this, "后台保活已关闭", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (RootKeepAlive.MODE_MANUAL.equals(mode)) {
            if (RootKeepAlive.MODE_ROOT.equals(previous)) {
                RootKeepAlive.applyAsync(this, false, null);
            }
            RootKeepAlive.setMode(this, RootKeepAlive.MODE_MANUAL);
            updateKeepAliveLabel();
            showManualKeepAliveDialog();
            return;
        }
        // Root automatic mode: request su and start the watchdog.
        Toast.makeText(this, "正在请求 Root 权限…", Toast.LENGTH_SHORT).show();
        RootKeepAlive.applyAsync(this, true, (ok, detail) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (ok) {
                RootKeepAlive.setMode(this, RootKeepAlive.MODE_ROOT);
                updateKeepAliveLabel();
                Toast.makeText(this, "后台保活已开启（Root 自动）", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Root 自动保活失败：" + rootErrorMessage(detail)
                                + "，可以改用手动设置", Toast.LENGTH_LONG).show();
            }
        }));
    }

    private void showManualKeepAliveDialog() {
        String message = "无需 Root，按下面步骤在系统设置里手动允许后台运行：\n\n"
                + "1. 打开「小米互联服务」的应用信息 → 省电策略 / 电池 → 设为「无限制」，自启动设为允许\n"
                + "2. 打开「MiLink Bridge」的应用信息，同样设为「无限制」并允许自启动\n"
                + "3. 电池优化里把这两个应用设为「不优化」\n"
                + "4. 在最近任务里给它们加锁，避免被一键清理\n\n"
                + "不同系统版本的菜单名称可能略有差异，也可以点下方按钮直接打开对应的应用信息页。";
        new AlertDialog.Builder(this)
                .setTitle("手动设置后台保活")
                .setMessage(message)
                .setPositiveButton("本应用设置", (d, w) -> openAppDetails(getPackageName()))
                .setNeutralButton("互联服务设置", (d, w) -> openAppDetails("com.milink.service"))
                .setNegativeButton("关闭", null)
                .show();
    }

    private void openAppDetails(String packageName) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + packageName));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable error) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS));
            } catch (Throwable ignored) {
                Toast.makeText(this, "无法打开系统设置：" + error, Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ------------------------------------------------------------------ data

    private void loadConfig() {
        disabledApps.clear();
        appStoreRegion = BridgeContract.DEFAULT_REGION;
        dedupEnabled = true;
        debugRepush = false;
        autoIconEnabled = true;
        try {
            ContentResolver resolver = getContentResolver();
            try (Cursor cursor = resolver.query(BridgeContract.URI_CONFIG, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(BridgeContract.COL_JSON);
                    if (index >= 0) {
                        String json = cursor.getString(index);
                        parseConfig(json);
                    }
                }
            }
            updateRegionLabel();
        } catch (Throwable error) {
            Log.w(TAG, "loadConfig failed", error);
        }
        if (switchDedup != null) switchDedup.setChecked(dedupEnabled);
        if (switchDebug != null) switchDebug.setChecked(debugRepush);
        if (switchAutoIcon != null) switchAutoIcon.setChecked(autoIconEnabled);
    }

    private void parseConfig(String json) {
        if (TextUtils.isEmpty(json)) return;
        try {
            JSONObject root = new JSONObject(json);
            appStoreRegion = IconStore.normalizeRegion(
                    root.optString(BridgeContract.KEY_REGION, BridgeContract.DEFAULT_REGION));
            dedupEnabled = root.optBoolean(BridgeContract.KEY_DEDUP, true);
            debugRepush = root.optBoolean(BridgeContract.KEY_DEBUG_REPUSH, false);
            autoIconEnabled = root.optBoolean(BridgeContract.KEY_AUTO_ICON, true);
            JSONObject apps = root.optJSONObject(BridgeContract.KEY_APPS);
            if (apps == null) return;
            Iterator<String> keys = apps.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!apps.optBoolean(key, true)) {
                    disabledApps.add(key);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveConfig() {
        try {
            JSONObject apps = new JSONObject();
            for (String appId : disabledApps) {
                apps.put(appId, false);
            }
            JSONObject root = new JSONObject();
            root.put(BridgeContract.KEY_APPS, apps);
            root.put(BridgeContract.KEY_REGION, appStoreRegion);
            root.put(BridgeContract.KEY_DEDUP, dedupEnabled);
            root.put(BridgeContract.KEY_DEBUG_REPUSH, debugRepush);
            root.put(BridgeContract.KEY_AUTO_ICON, autoIconEnabled);
            ContentValues values = new ContentValues();
            values.put(BridgeContract.COL_JSON, root.toString());
            getContentResolver().update(BridgeContract.URI_CONFIG, values, null, null);
        } catch (Throwable error) {
            Toast.makeText(this, "保存开关失败：" + error, Toast.LENGTH_SHORT).show();
        }
    }

    private void loadHistory() {
        history.clear();
        String[] columns = new String[]{
                BridgeContract.COL_TIME, BridgeContract.COL_APP_ID, BridgeContract.COL_TITLE,
                BridgeContract.COL_MESSAGE, BridgeContract.COL_DEVICE,
                BridgeContract.COL_UID, BridgeContract.COL_STATUS
        };
        try (Cursor cursor = getContentResolver().query(
                BridgeContract.URI_HISTORY, columns, null, null, null)) {
            if (cursor != null) {
                int idxTime = cursor.getColumnIndex(BridgeContract.COL_TIME);
                int idxApp = cursor.getColumnIndex(BridgeContract.COL_APP_ID);
                int idxTitle = cursor.getColumnIndex(BridgeContract.COL_TITLE);
                int idxMessage = cursor.getColumnIndex(BridgeContract.COL_MESSAGE);
                int idxDevice = cursor.getColumnIndex(BridgeContract.COL_DEVICE);
                int idxUid = cursor.getColumnIndex(BridgeContract.COL_UID);
                int idxStatus = cursor.getColumnIndex(BridgeContract.COL_STATUS);
                while (cursor.moveToNext()) {
                    HistoryItem item = new HistoryItem();
                    item.time = cursor.getLong(idxTime);
                    item.appId = cursor.getString(idxApp);
                    item.title = cursor.getString(idxTitle) == null ? "" : cursor.getString(idxTitle);
                    item.message = cursor.getString(idxMessage) == null ? "" : cursor.getString(idxMessage);
                    item.device = cursor.getString(idxDevice) == null ? "" : cursor.getString(idxDevice);
                    item.uid = cursor.getInt(idxUid);
                    item.status = cursor.getInt(idxStatus);
                    if (!TextUtils.isEmpty(item.appId)) history.add(item);
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "loadHistory failed", error);
        }
    }

    // ------------------------------------------------------------------ status

    /** Reads the key/value status rows published by the hook process. */
    private android.util.ArrayMap<String, String> readStatus() {
        android.util.ArrayMap<String, String> map = new android.util.ArrayMap<>();
        try (Cursor cursor = getContentResolver().query(
                BridgeContract.URI_STATUS, null, null, null, null)) {
            if (cursor != null) {
                int k = cursor.getColumnIndex(BridgeContract.COL_KEY);
                int v = cursor.getColumnIndex(BridgeContract.COL_VALUE);
                if (k >= 0 && v >= 0) {
                    while (cursor.moveToNext()) {
                        String key = cursor.getString(k);
                        if (key != null) map.put(key, cursor.getString(v));
                    }
                }
            }
        } catch (Throwable error) {
            Log.w(TAG, "readStatus failed", error);
        }
        return map;
    }

    private static long parseLong(String value) {
        if (value == null || value.isEmpty()) return -1;
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** Detects module activation, service installation and iPhone connection. */
    private void updateStatus() {
        String title;
        String detail;
        int dotRes;

        boolean installed = isMiLinkInstalled();
        android.util.ArrayMap<String, String> status = readStatus();
        long heartbeat = parseLong(status.get(BridgeContract.STATUS_HEARTBEAT));
        String hooks = status.get(BridgeContract.STATUS_HOOKS);
        long lastNotif = parseLong(status.get(BridgeContract.STATUS_LAST_NOTIFICATION));
        String lastDevice = status.get(BridgeContract.STATUS_LAST_DEVICE);
        long now = System.currentTimeMillis();

        if (!installed) {
            title = "未检测到小米互联服务";
            detail = "本机未安装「小米互联服务」，无法同步通知。该模块仅适用于小米 / 红米 HyperOS 设备。";
            dotRes = R.drawable.bg_dot_error;
        } else if (heartbeat < 0 || now - heartbeat > BridgeContract.HEARTBEAT_FRESH_MS) {
            title = "模块未激活";
            detail = "请在 LSPosed 中启用 MiLink Bridge、勾选「小米互联服务」作用域，然后重启互联服务或手机。";
            dotRes = R.drawable.bg_dot_error;
        } else if (lastNotif > 0 && now - lastNotif <= BridgeContract.DEVICE_CONNECTED_MS
                && !TextUtils.isEmpty(lastDevice)) {
            title = "已连接 · " + lastDevice;
            detail = "模块运行中，iPhone 通知正在同步（" + friendlyAge(now - lastNotif) + "前更新）";
            dotRes = R.drawable.bg_dot_ok;
        } else {
            title = "模块已激活 · 等待 iPhone 通知";
            detail = "模块运行中，但未检测到近期通知。请确认两台手机靠近、蓝牙已开启，且在 iPhone 上触发一条通知。";
            dotRes = R.drawable.bg_dot_warn;
        }

        String uiVersion = miLinkVersion();
        if (hooks != null && !hooks.isEmpty() && heartbeat >= 0
                && now - heartbeat <= BridgeContract.HEARTBEAT_FRESH_MS) {
            detail = detail + "\nHook 装载 " + hooks
                    + (uiVersion != null ? " · 互联服务 " + uiVersion : "");
        }

        tvStatusTitle.setText(title);
        tvStatusDetail.setText(detail);
        statusDot.setBackgroundResource(dotRes);
        statusDetailFull = title + "\n\n" + detail;
    }

    /** Shows the full status explanation when the hero card is tapped. */
    private void showStatusDetail() {
        new AlertDialog.Builder(this)
                .setTitle("运行状态")
                .setMessage(statusDetailFull.isEmpty() ? "正在检测状态…" : statusDetailFull)
                .setPositiveButton("知道了", null)
                .setNeutralButton("重新检测", (dialog, which) -> {
                    loadData();
                    Toast.makeText(this, "已重新检测状态", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private String friendlyAge(long millis) {
        long minutes = millis / 60_000L;
        if (minutes < 1) return "刚刚";
        if (minutes < 60) return minutes + " 分钟";
        long hours = minutes / 60;
        return hours + " 小时";
    }

    private boolean isMiLinkInstalled() {
        return miLinkVersion() != null;
    }

    /** Reads the MiLink version from the UI process (has <queries> visibility). */
    private String miLinkVersion() {
        try {
            return getPackageManager().getPackageInfo(MI_LINK_PACKAGE, 0).versionName;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void updateHero() {
        long todayStart = startOfToday();
        int todaySynced = 0;
        int blocked = 0;
        Set<String> apps = new HashSet<>();
        for (HistoryItem item : history) {
            apps.add(item.appId);
            if (item.time >= todayStart && item.status == BridgeContract.STATUS_SYNCED) {
                todaySynced++;
            }
            if (item.status == BridgeContract.STATUS_BLOCKED) blocked++;
        }
        tvStatToday.setText(String.valueOf(todaySynced));
        tvStatApps.setText(String.valueOf(apps.size()));
        tvStatBlocked.setText(String.valueOf(blocked));
    }

    private static long startOfToday() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private static final class HistoryItem {
        long time;
        String appId;
        String title;
        String message;
        String device;
        int uid;
        int status;
    }

    private static final class AppStat {
        String appId;
        long lastTime;
        int synced;
        int blocked;
    }

    // ------------------------------------------------------------ icon library

    private void updateRegionLabel() {
        tvRegionValue.setText(regionName(appStoreRegion) + " ▾");
    }

    private static String regionName(String code) {
        String normalized = IconStore.normalizeRegion(code);
        for (int i = 0; i < REGION_CODES.length; i++) {
            if (REGION_CODES[i].equals(normalized)) return REGION_NAMES[i];
        }
        return normalized.toUpperCase(Locale.ROOT);
    }

    private void showRegionDialog() {
        int checked = 0;
        for (int i = 0; i < REGION_CODES.length; i++) {
            if (REGION_CODES[i].equals(appStoreRegion)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择 App Store 地区")
                .setSingleChoiceItems(REGION_NAMES, checked, (dialog, which) -> {
                    appStoreRegion = REGION_CODES[which];
                    saveConfig();
                    updateRegionLabel();
                    dialog.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void startPullIcons() {
        if (pullingIcons) return;
        Set<String> appIds = new LinkedHashSet<>();
        for (HistoryItem item : history) {
            if (!TextUtils.isEmpty(item.appId)) appIds.add(item.appId);
        }
        if (appIds.isEmpty()) {
            Toast.makeText(this, "还没有可拉取的应用，请先接收 iPhone 通知", Toast.LENGTH_SHORT).show();
            return;
        }
        pullingIcons = true;
        final String region = appStoreRegion;
        final Context app = getApplicationContext();
        final List<String> ids = new ArrayList<>(appIds);
        final int total = ids.size();
        btnPullIcons.setEnabled(false);
        btnPullIcons.setText("正在拉取… 0/" + total);
        final int[] progress = {0};
        iconIo.execute(() -> {
            int success = 0;
            int skipped = 0;
            int failed = 0;
            for (String appId : ids) {
                try {
                    if (IconStore.hasIcon(app, appId)) {
                        skipped++;
                    } else {
                        IconStore.fetchIconNow(app, appId, region);
                        success++;
                    }
                } catch (Throwable error) {
                    failed++;
                    Log.w(TAG, "pull icon failed: " + appId + " (" + region + ")", error);
                }
                final int done = progress[0] + 1;
                progress[0] = done;
                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    btnPullIcons.setText("正在拉取… " + done + "/" + total);
                });
            }
            final int okFinal = success;
            final int skipFinal = skipped;
            final int failFinal = failed;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                pullingIcons = false;
                btnPullIcons.setEnabled(true);
                btnPullIcons.setText("手动拉取图标");
                Log.i(TAG, "pull icons done region=" + region + " added=" + okFinal
                        + " skipped=" + skipFinal + " failed=" + failFinal);
                Toast.makeText(MainActivity.this,
                        "图标拉取完成：" + regionName(region) + " 新增 " + okFinal
                                + "，已有跳过 " + skipFinal + "，失败 " + failFinal,
                        Toast.LENGTH_LONG).show();
                reloadRequested.clear();
                loadData();
            });
        });
    }

    /** Background auto-fetch for apps in history without any icon (CN then US). */
    private void autoFetchIconsIfNeeded() {
        if (!autoIconEnabled || pullingIcons || autoFetchRunning) return;
        final Context app = getApplicationContext();
        final Set<String> missing = new LinkedHashSet<>();
        for (HistoryItem item : history) {
            if (TextUtils.isEmpty(item.appId)) continue;
            if (autoFetchAttempted.contains(item.appId)) continue;
            if (!IconStore.hasIcon(app, item.appId)) missing.add(item.appId);
        }
        if (missing.isEmpty()) return;
        autoFetchRunning = true;
        autoFetchAttempted.addAll(missing);
        final List<String> ids = new ArrayList<>(missing);
        iconIo.execute(() -> {
            int fetched = 0;
            try {
                for (String appId : ids) {
                    if (IconStore.fetchAutoSync(app, appId)) fetched++;
                }
            } finally {
                autoFetchRunning = false;
            }
            Log.i(TAG, "auto icon fetch done: fetched=" + fetched + " of " + ids.size());
            if (fetched > 0) {
                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    reloadRequested.clear();
                    loadData();
                });
            }
        });
    }

    // ---------------------------------------------------------- custom icon pack

    private void updateCustomPackLabel() {
        if (tvCustomPackStatus == null || btnClearPack == null) return;
        int count = IconPackImporter.customIconCount(this);
        if (count > 0) {
            tvCustomPackStatus.setText("已导入 " + count + " 个自定义图标（优先于已安装应用图标与在线图标）");
            btnClearPack.setVisibility(View.VISIBLE);
        } else {
            tvCustomPackStatus.setText("尚未导入自定义图标包");
            btnClearPack.setVisibility(View.GONE);
        }
    }

    private void openIconPackPicker() {
        if (importingPack) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/zip", "application/x-zip-compressed", "application/octet-stream"
        });
        try {
            startActivityForResult(intent, REQUEST_IMPORT_PACK);
        } catch (Throwable error) {
            Toast.makeText(this, "无法打开文件选择器：" + error, Toast.LENGTH_LONG).show();
        }
    }

    private void confirmClearCustomPack() {
        final int count = IconPackImporter.customIconCount(this);
        if (count == 0) {
            updateCustomPackLabel();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("清除自定义图标包")
                .setMessage("将删除已导入的 " + count
                        + " 个自定义图标，恢复使用已安装应用图标、缓存与在线图标。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除", (dialog, which) -> {
                    IconPackImporter.clear(getApplicationContext());
                    IconStore.clearMemoryCache();
                    reloadRequested.clear();
                    updateCustomPackLabel();
                    loadData();
                    Toast.makeText(this, "已清除自定义图标", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    // ------------------------------------------------------------ update check

    private void checkForUpdate() {
        if (!btnUpdate.isEnabled()) return;
        btnUpdate.setEnabled(false);
        btnUpdate.setText("检查中…");
        UpdateChecker.checkAsync(BuildConfig.VERSION_NAME, (info, error) ->
                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    btnUpdate.setEnabled(true);
                    btnUpdate.setText("更新");
                    if (error != null || info == null) {
                        Log.w(TAG, "update check failed: " + error);
                        Toast.makeText(this,
                                "检查更新失败：" + (error == null ? "未知错误" : error),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    Log.i(TAG, "update check ok: latest=" + info.tagName
                            + " current=" + BuildConfig.VERSION_NAME + " newer=" + info.newer);
                    if (!info.newer) {
                        Toast.makeText(this, "已是最新版本 v" + BuildConfig.VERSION_NAME,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String notes = info.body == null ? "" : info.body.trim();
                    if (notes.length() > 1400) notes = notes.substring(0, 1400) + "…";
                    String message = "当前版本：v" + BuildConfig.VERSION_NAME
                            + "\n最新版本：" + info.tagName + "\n\n" + notes;
                    final String downloadUrl = info.apkUrl != null && !info.apkUrl.isEmpty()
                            ? info.apkUrl : info.htmlUrl;
                    new AlertDialog.Builder(this)
                            .setTitle("发现新版本 " + info.tagName)
                            .setMessage(message)
                            .setPositiveButton("前往下载", (d, w) -> openExternalUrl(downloadUrl))
                            .setNeutralButton("Release 页面", (d, w) -> openExternalUrl(info.htmlUrl))
                            .setNegativeButton("稍后", null)
                            .show();
                }));
    }

    private void openExternalUrl(String url) {
        if (TextUtils.isEmpty(url)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable error) {
            Toast.makeText(this, "无法打开链接：" + error, Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ apps

    private void renderApps() {
        containerApps.removeAllViews();
        // History is ordered newest first, so insertion order is "most recent app first".
        Map<String, AppStat> stats = new LinkedHashMap<>();
        for (HistoryItem item : history) {
            AppStat stat = stats.get(item.appId);
            if (stat == null) {
                stat = new AppStat();
                stat.appId = item.appId;
                stat.lastTime = item.time;
                stats.put(item.appId, stat);
            }
            if (item.status == BridgeContract.STATUS_SYNCED) stat.synced++;
            else stat.blocked++;
        }
        if (stats.isEmpty()) {
            addEmptyView(containerApps,
                    "还没有来自 iPhone 的通知\n在 iPhone 上触发任意应用通知后，这里会出现对应的应用开关");
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        boolean first = true;
        for (AppStat stat : stats.values()) {
            if (!first) addDivider(inflater, containerApps);
            first = false;
            View row = inflater.inflate(R.layout.item_app_row, containerApps, false);
            ImageView icon = row.findViewById(R.id.row_icon);
            TextView name = row.findViewById(R.id.row_name);
            TextView sub = row.findViewById(R.id.row_sub);
            HyperSwitch toggle = row.findViewById(R.id.row_switch);

            boolean enabled = !disabledApps.contains(stat.appId);
            name.setText(resolveAppLabel(stat.appId));
            icon.setImageBitmap(resolveAppIcon(stat.appId));
            sub.setText(enabled
                    ? "已同步 " + stat.synced + " 条"
                    + (stat.blocked > 0 ? " · 已拦截 " + stat.blocked + " 条" : "")
                    : "已暂停同步 · 已拦截 " + stat.blocked + " 条");

            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(enabled);
            toggle.setOnCheckedChangeListener((button, checked) -> {
                if (checked) disabledApps.remove(stat.appId);
                else disabledApps.add(stat.appId);
                saveConfig();
                String label = resolveAppLabel(stat.appId);
                sub.setText(checked
                        ? "已同步 " + stat.synced + " 条"
                        + (stat.blocked > 0 ? " · 已拦截 " + stat.blocked + " 条" : "")
                        : "已暂停同步 · 已拦截 " + stat.blocked + " 条");
                Toast.makeText(this,
                        checked ? "已开启「" + label + "」的通知同步"
                                : "已关闭「" + label + "」的通知同步",
                        Toast.LENGTH_SHORT).show();
            });
            containerApps.addView(row);
        }
    }

    // --------------------------------------------------------------- history

    private void renderHistory() {
        containerHistory.removeAllViews();
        if (history.isEmpty()) {
            addEmptyView(containerHistory,
                    "暂时没有通知记录\n收到 iPhone 通知后会自动记录在这里，最多保留最近 300 条");
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        int limit = Math.min(history.size(), 100);
        for (int i = 0; i < limit; i++) {
            if (i > 0) addDivider(inflater, containerHistory);
            HistoryItem item = history.get(i);
            View row = inflater.inflate(R.layout.item_history_row, containerHistory, false);
            ImageView icon = row.findViewById(R.id.hist_icon);
            TextView appName = row.findViewById(R.id.hist_app_name);
            TextView badge = row.findViewById(R.id.hist_badge);
            TextView time = row.findViewById(R.id.hist_time);
            TextView title = row.findViewById(R.id.hist_title);
            TextView message = row.findViewById(R.id.hist_message);

            appName.setText(resolveAppLabel(item.appId));
            icon.setImageBitmap(resolveAppIcon(item.appId));
            time.setText(formatTime(item.time));
            badge.setVisibility(item.status == BridgeContract.STATUS_BLOCKED
                    ? View.VISIBLE : View.GONE);
            if (!TextUtils.isEmpty(item.title)) {
                title.setVisibility(View.VISIBLE);
                title.setText(item.title);
            } else {
                title.setVisibility(View.GONE);
            }
            if (!TextUtils.isEmpty(item.message)) {
                message.setVisibility(View.VISIBLE);
                message.setText(item.message);
            } else {
                message.setVisibility(View.GONE);
            }
            containerHistory.addView(row);
        }
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setTitle("清空通知历史？")
                .setMessage("将删除全部已记录的 iPhone 通知，应用开关不受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (dialog, which) -> {
                    try {
                        getContentResolver().delete(BridgeContract.URI_HISTORY, null, null);
                        history.clear();
                        loadData();
                    } catch (Throwable ignored) {
                    }
                })
                .show();
    }

    private static String formatTime(long time) {
        Calendar now = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(time);
        String pattern;
        if (now.get(Calendar.YEAR) != target.get(Calendar.YEAR)) {
            pattern = "yyyy年M月d日 HH:mm";
        } else if (now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
            pattern = "HH:mm";
        } else if (now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1) {
            pattern = "'昨天' HH:mm";
        } else {
            pattern = "M月d日 HH:mm";
        }
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(time));
    }

    // ------------------------------------------------------------ ui helpers

    private void addEmptyView(LinearLayout container, String text) {
        TextView empty = new TextView(this);
        empty.setText(text);
        empty.setTextColor(getColor(R.color.text_secondary));
        empty.setTextSize(13.5f);
        empty.setGravity(android.view.Gravity.CENTER);
        empty.setLineSpacing(0, 1.35f);
        int pad = dp(30);
        empty.setPadding(pad, pad, pad, pad);
        container.addView(empty);
    }

    private void addDivider(LayoutInflater inflater, LinearLayout container) {
        container.addView(inflater.inflate(R.layout.item_divider, container, false));
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    // ------------------------------------------------------------- icons/names

    private String resolveAppLabel(String appId) {
        String pkg = AppIconResolver.resolvePackage(this, appId);
        if (pkg != null) {
            try {
                CharSequence label = getPackageManager()
                        .getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0));
                if (!TextUtils.isEmpty(label)) return label.toString();
            } catch (Throwable ignored) {
            }
        }
        return AppIconResolver.displayName(appId);
    }

    private android.graphics.Bitmap resolveAppIcon(String appId) {
        android.graphics.Bitmap custom = IconStore.getCustomIcon(this, appId);
        if (custom != null) return custom;
        String pkg = AppIconResolver.resolvePackage(this, appId);
        if (pkg != null) {
            android.graphics.Bitmap local = AppIconResolver.loadIcon(this, pkg);
            if (local != null) return local;
        }
        android.graphics.Bitmap remote = IconStore.getIcon(this, appId, appStoreRegion, autoIconEnabled);
        if (remote != null) return remote;
        // First encounter: badge immediately, reload once the App Store icon is cached.
        if (autoIconEnabled && reloadRequested.add(appId) && !reloadScheduled) {
            reloadScheduled = true;
            handler.postDelayed(() -> {
                reloadScheduled = false;
                loadData();
            }, 2500);
        }
        return AppIconResolver.fallbackBadge(appId);
    }
}
