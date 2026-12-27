package io.github.qinwuse.milinkbridge.app

import android.Manifest
import android.app.Activity
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import io.github.qinwuse.milinkbridge.BuildConfig
import io.github.qinwuse.milinkbridge.R
import io.github.qinwuse.milinkbridge.data.BridgeContract
import io.github.qinwuse.milinkbridge.icon.AppIconResolver
import io.github.qinwuse.milinkbridge.icon.AppNameStore
import io.github.qinwuse.milinkbridge.icon.IconPackImporter
import io.github.qinwuse.milinkbridge.icon.IconStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Calendar
import java.util.Date
import java.util.HashSet
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * HyperOS-styled dashboard backed by Miuix + miuix-glass (Compose).
 *
 * <p>The settings page (icon downloads, custom icon pack, dedup/debug/keep-alive
 * switches and per-app toggles) and the notification history page are rendered
 * with Miuix components; glass surfaces use the OS4 glass material port from
 * {@code miuix-glass}. All configuration, history and hook status still flow
 * through {@link BridgeContract}'s local ContentProvider.
 */
class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val iconIo = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MB-IconPull").apply { isDaemon = true }
    }
    private val watchIo = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MB-WatchStatus").apply { isDaemon = true }
    }
    private val visualIo = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MB-Visual").apply { isDaemon = true }
    }
    private val watchPollRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            watchIo.execute {
                val state = LinkGuard.queryConnectionStateStable(applicationContext)
                val rootAvailable = state != null || LinkGuard.hasRoot()
                val name = if (rootAvailable) {
                    LinkGuard.queryWatchModel() ?: LinkGuard.queryWatchName()
                } else {
                    null
                }
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    hasRoot = rootAvailable
                    if (state != null && state.size > 1) {
                        iphoneConnected = state[0]
                        watchConnected = state[1]
                        connectionStateKnown = true
                    } else if (!rootAvailable) {
                        iphoneConnected = false
                        watchConnected = false
                        connectionStateKnown = false
                    }
                    watchDisplayName = name ?: "Apple Watch"
                    updateStatus()
                }
            }
            mainHandler.postDelayed(this, 15_000L)
        }
    }

    // ------------------------------------------------------------ ui state

    /** 0 = 设置, 1 = 应用开关, 2 = 通知历史. Defaults to the middle tab. */
    private var selectedTab by mutableStateOf(0)
    private var history by mutableStateOf<List<HistoryItem>>(emptyList())
    private var iconTick by mutableIntStateOf(0)
    private var disabledApps by mutableStateOf<Set<String>>(setOf(XIAOMI_HYPER_CONNECT_APP_ID))
    private var dedupEnabled by mutableStateOf(true)
    private var debugRepush by mutableStateOf(false)
    /** 调试模式开关默认隐藏，连续点击标题栏 5 次后显示。 */
    private var debugSwitchVisible by mutableStateOf(false)
    private var debugTitleTapCount = 0
    private var debugTitleLastTapAt = 0L
    private var autoIconEnabled by mutableStateOf(true)
    private var fromName by mutableStateOf("")
    private var fromNameDraft by mutableStateOf("")
    private var flipAutoInner by mutableStateOf(false)
    private var tabletSpoof by mutableStateOf(false)
    private var guardEnabled by mutableStateOf(false)
    private var guardRestart by mutableStateOf(true)
    private var guardBtToggle by mutableStateOf(false)
    private var guardPauseCall by mutableStateOf(true)
    private var iphoneCallRecord by mutableStateOf(false)
    private var dialerIphoneSelector by mutableStateOf(true)
    private var smsSync by mutableStateOf(true)
    private var defaultDialRoute by mutableStateOf(BridgeContract.DIAL_ROUTE_AUTO)
    private var dialSimOptions by mutableStateOf<List<Pair<Int, String>>>(emptyList())
    private var guardNotifyModeIphone by mutableIntStateOf(0)
    private var guardNotifyModeWatch by mutableIntStateOf(0)
    private var guardWatch by mutableStateOf(false)
    private var guardIntervalIphone by mutableIntStateOf(1)
    private var guardIntervalWatch by mutableIntStateOf(1)
    private var appStoreRegions by mutableStateOf(IconStore.defaultRegions())
    private val appStoreRegion: String
        get() = appStoreRegions.firstOrNull() ?: BridgeContract.DEFAULT_REGION
    private var statusNotifTitle by mutableStateOf("")
    private var statusNotifNameIphone by mutableStateOf("")
    private var statusNotifNameWatch by mutableStateOf("")
    private var statusEditDraft by mutableStateOf("")
    private var statusTitle by mutableStateOf("正在检测状态…")
    private var statusDetail by mutableStateOf("检查模块是否激活、互联服务是否安装")
    private var heroLine1 by mutableStateOf("正在检测状态…")
    private var heroLine2 by mutableStateOf("")
    private var heroLine3 by mutableStateOf("")
    private var heroLine4 by mutableStateOf("")
    private var heroLine5 by mutableStateOf("")
    private var connectedIphoneName by mutableStateOf("")
    /** 当前是否有可用的 root 权限；没有 root 时相关功能置灰并阻止操作。 */
    private var hasRoot by mutableStateOf(false)
    /** Apple Watch 功能总开关；关闭后隐藏手表状态并停用所有手表相关选项。 */
    private var watchFeatureEnabled by mutableStateOf(true)
    private var watchConnected by mutableStateOf(false)
    private var watchDisplayName by mutableStateOf("Apple Watch")
    /** 实际 GATT 连接状态是否可用；不可用时回退到模块心跳 + 最近设备。 */
    private var connectionStateKnown by mutableStateOf(false)
    private var iphoneConnected by mutableStateOf(false)
    private var statusLevel by mutableStateOf(StatusLevel.ERROR)
    private var iphoneLevel by mutableStateOf(StatusLevel.ERROR)
    private var statusDetailFull by mutableStateOf("")
    private var themeMode by mutableStateOf(THEME_SYSTEM)
    private var dockShowLabels by mutableStateOf(true)
    private var lockPortrait by mutableStateOf(true)
    private var statusNotifEnabled by mutableStateOf(false)
    private var bgMode by mutableStateOf(BG_DEFAULT)
    private var bgImageVersion by mutableIntStateOf(0)
    private var keepAliveMode by mutableStateOf(RootKeepAlive.MODE_OFF)
    private var pullingIcons by mutableStateOf(false)
    private var pullProgress by mutableStateOf(0)
    private var pullTotal by mutableStateOf(0)
    private var importingPack by mutableStateOf(false)
    private var customPackCount by mutableIntStateOf(0)
    private var updateChecking by mutableStateOf(false)
    private var updateDownloading by mutableStateOf(false)
    private var updateProgress by mutableFloatStateOf(0f)
    private var updateSource by mutableIntStateOf(0)
    private var diagnosticExporting by mutableStateOf(false)
    private var dialog by mutableStateOf<DialogState?>(null)
    private var settingsSubPage by mutableStateOf<SettingsSubPage?>(null)
    private var settingsSubPageReturn by mutableStateOf<SettingsSubPage?>(null)
    private var historyRangeMinutes by mutableIntStateOf(0)
    private var historyAppQuery by mutableStateOf("")
    private var historyCustomDraft by mutableStateOf("60")
    private var historyCustomUnitHours by mutableStateOf(true)
    private var historyRetentionDays by mutableIntStateOf(BridgeContract.DEFAULT_HISTORY_RETENTION_DAYS)
    private var historyRetentionForever by mutableStateOf(false)
    private var retentionDraft by mutableStateOf("30")
    private var retentionForeverDraft by mutableStateOf(false)

    private val autoFetchAttempted = HashSet<String>()
    private val nameFetchAttempted = HashSet<String>()
    private var nameFetchRunning = false
    private val reloadRequested = HashSet<String>()
    private var reloadScheduled = false
    private var autoFetchRunning = false
    /** Resolved app labels/icons reused across tab switches so composing a list never repeats disk I/O per row. */
    private val appLabelCache = ConcurrentHashMap<String, String>()
    private val appIconCache = ConcurrentHashMap<String, Bitmap>()
    @Volatile private var visualGeneration = 0

    private val historyObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            loadData()
        }
    }

    private val importPackLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importCustomPack(uri)
        }

    private val bgImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) saveBackgroundImage(uri)
        }

    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keepAliveMode = RootKeepAlive.getMode(this)
        themeMode = prefs().getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        dockShowLabels = prefs().getBoolean(KEY_DOCK_LABELS, true)
        lockPortrait = prefs().getBoolean(KEY_LOCK_PORTRAIT, true)
        statusNotifEnabled = StatusNotificationService.isEnabled(this)
        bgMode = prefs().getString(KEY_BG_MODE, BG_DEFAULT) ?: BG_DEFAULT
        updateSource = prefs().getInt(KEY_UPDATE_SOURCE, 0)
        if (bgMode == BG_IMAGE && !backgroundImageFile().exists()) bgMode = BG_DEFAULT
        historyRetentionDays = prefs().getInt(
            BridgeContract.PREF_HISTORY_RETENTION_DAYS,
            BridgeContract.DEFAULT_HISTORY_RETENTION_DAYS
        ).coerceIn(1, 30)
        historyRetentionForever = prefs().getBoolean(
            BridgeContract.PREF_HISTORY_RETENTION_FOREVER, false
        )
        guardEnabled = LinkGuard.isEnabled(this)
        guardRestart = LinkGuard.restartService(this)
        guardBtToggle = LinkGuard.toggleBluetooth(this)
        guardPauseCall = LinkGuard.pauseInCall(this)
        iphoneCallRecord = LinkGuard.callRecordEnabled(this)
        guardNotifyModeIphone = LinkGuard.notifyModeIphone(this)
        guardNotifyModeWatch = LinkGuard.notifyModeWatch(this)
        guardWatch = LinkGuard.watchEnabled(this)
        watchFeatureEnabled = LinkGuard.watchFeatureEnabled(this)
        guardIntervalIphone = LinkGuard.intervalMinutesIphone(this)
        guardIntervalWatch = LinkGuard.intervalMinutesWatch(this)
        statusNotifTitle = StatusNotificationService.getTitle(this)
        statusNotifNameIphone = StatusNotificationService.getNameIphone(this)
        statusNotifNameWatch = StatusNotificationService.getNameWatch(this)
        applyOrientation()
        setContent {
            val controller = remember(themeMode) { ThemeController(themeModeFor(themeMode)) }
            MiuixTheme(controller = controller) {
                SystemBarsEffect(isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f)
                DashboardScreen()
            }
        }
        updateCustomPackCount()
        // Re-apply root keep-alive silently only when root mode is selected.
        if (RootKeepAlive.MODE_ROOT == RootKeepAlive.getMode(this)) {
            RootKeepAlive.applyAsync(this, true, null)
        }
        // 守护脚本随配置重建，保证开关变化后立即生效。
        if (guardEnabled || guardWatch) LinkGuard.syncAsync(this)
        // 通话守护始终尝试启动：自动录音关闭时仍用于协助 HFP 音频路由
        LinkGuard.syncCallRecorderAsync(this)
        if (statusNotifEnabled) StatusNotificationService.start(this)
        loadData()
        // 每次启动应用时在后台静默检查更新；有新版本时再弹出提示
        mainHandler.postDelayed({
            if (!isFinishing && !isDestroyed) checkForUpdate(manual = false)
        }, 1200L)
        Log.i(TAG, "compose ui loaded theme=$themeMode prefsLightResource="
                + resources.getColor(R.color.bg_page, null))
    }

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(BridgeContract.URI_HISTORY, true, historyObserver)
        updateCustomPackCount()
        loadConfig()
        loadData()
        mainHandler.removeCallbacks(watchPollRunnable)
        mainHandler.post(watchPollRunnable)
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacks(watchPollRunnable)
        try {
            contentResolver.unregisterContentObserver(historyObserver)
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        iconIo.shutdownNow()
        watchIo.shutdownNow()
        visualIo.shutdownNow()
    }

    // ------------------------------------------------------------ helpers

    private fun prefs(): SharedPreferences =
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun applyOrientation() {
        requestedOrientation = if (lockPortrait) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun setStatusNotification(enabled: Boolean) {
        statusNotifEnabled = enabled
        StatusNotificationService.setEnabled(this, enabled)
        if (!enabled) {
            StatusNotificationService.stop(this)
            toast("已关闭连接状态常驻通知")
            return
        }
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIFICATIONS)
        } else {
            toast("已开启连接状态常驻通知")
        }
        StatusNotificationService.start(this)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIFICATIONS && statusNotifEnabled) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                toast("已开启连接状态常驻通知")
                StatusNotificationService.start(this)
            } else {
                statusNotifEnabled = false
                StatusNotificationService.setEnabled(this, false)
                StatusNotificationService.stop(this)
                toast("未授予通知权限，已关闭连接状态常驻通知")
            }
        }
    }

    private fun themeModeFor(value: String): ColorSchemeMode = when (value) {
        THEME_LIGHT -> ColorSchemeMode.Light
        THEME_DARK -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }

    private fun themeLabel(value: String): String {
        val index = THEME_VALUES.indexOf(value)
        return if (index >= 0) THEME_NAMES[index] else THEME_NAMES[0]
    }

    private fun toast(text: String, long: Boolean = false) {
        Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private fun updateCustomPackCount() {
        customPackCount = IconPackImporter.customIconCount(this)
    }

    private fun loadData() {
        if (isFinishing || isDestroyed) return
        loadConfig()
        loadHistory()
        updateStatus()
        val gen = ++visualGeneration
        appLabelCache.clear()
        appIconCache.clear()
        iconTick++
        prefetchAppVisualsAsync(gen)
        autoFetchIconsIfNeeded()
        autoFetchNamesIfNeeded()
    }

    /**
     * Resolves labels and decodes cached icons off the main thread right after history loads, so
     * the first visit to 应用开关 / 通知历史 does not block a frame on per-row package/disk work.
     */
    private fun prefetchAppVisualsAsync(gen: Int) {
        val ids = history.map { it.appId }.distinct()
        if (ids.isEmpty()) return
        val region = appStoreRegion
        val app = applicationContext
        visualIo.execute {
            var changed = false
            for (id in ids) {
                if (gen != visualGeneration) return@execute
                if (!appLabelCache.containsKey(id)) {
                    val label = resolveAppLabelUncached(id)
                    if (gen == visualGeneration) {
                        appLabelCache[id] = label
                        changed = true
                    }
                }
            }
            for (id in ids) {
                if (gen != visualGeneration) return@execute
                if (!appIconCache.containsKey(id)) {
                    val icon = IconStore.getCustomIcon(app, id)
                        ?: IconStore.getCachedIcon(app, id, region)
                    if (icon != null && gen == visualGeneration) {
                        appIconCache[id] = icon
                        changed = true
                    }
                }
            }
            if (changed && gen == visualGeneration) {
                mainHandler.post { if (gen == visualGeneration) iconTick++ }
            }
        }
    }

    // ------------------------------------------------------------------ data

    private fun loadConfig() {
        appStoreRegions = IconStore.defaultRegions()
        dedupEnabled = true
        debugRepush = false
        autoIconEnabled = true
        fromName = ""
        flipAutoInner = false
        tabletSpoof = false
        dialerIphoneSelector = true
        defaultDialRoute = BridgeContract.DIAL_ROUTE_AUTO
        smsSync = true
        var apps: Set<String> = emptySet()
        try {
            contentResolver.query(BridgeContract.URI_CONFIG, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(BridgeContract.COL_JSON)
                    if (index >= 0) {
                        val parsed = parseConfig(cursor.getString(index))
                        appStoreRegions = parsed.regions
                        dedupEnabled = parsed.dedup
                        debugRepush = parsed.debugRepush
                        autoIconEnabled = parsed.autoIcon
                        fromName = parsed.fromName
                        flipAutoInner = parsed.flipAutoInner
                        tabletSpoof = parsed.tabletSpoof
                        dialerIphoneSelector = parsed.dialerIphoneSelector
                        defaultDialRoute = parsed.defaultDialRoute
                        smsSync = parsed.smsSync
                        apps = parsed.disabledApps
                    }
                }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "loadConfig failed", error)
        }
        disabledApps = apps
        IconStore.setPreferredRegions(appStoreRegions)
    }

    private data class ParsedConfig(
        val regions: List<String>,
        val dedup: Boolean,
        val debugRepush: Boolean,
        val autoIcon: Boolean,
        val fromName: String,
        val flipAutoInner: Boolean,
        val tabletSpoof: Boolean,
        val dialerIphoneSelector: Boolean,
        val defaultDialRoute: String,
        val smsSync: Boolean,
        val disabledApps: Set<String>
    )

    private fun parseConfig(json: String?): ParsedConfig {
        val defaults = ParsedConfig(
            IconStore.defaultRegions(),
            true, false, true, "", false, false, true,
            BridgeContract.DIAL_ROUTE_AUTO, true, setOf(XIAOMI_HYPER_CONNECT_APP_ID)
        )
        if (json.isNullOrEmpty()) return defaults
        return try {
            val root = JSONObject(json)
            val regions = IconStore.regionsFromConfig(root)
            val disabled = LinkedHashSet<String>()
            val apps = root.optJSONObject(BridgeContract.KEY_APPS)
            apps?.let { map ->
                val keys = map.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (!map.optBoolean(key, true)) disabled.add(key)
                }
            }
            if (apps == null || !apps.has(XIAOMI_HYPER_CONNECT_APP_ID)) {
                disabled.add(XIAOMI_HYPER_CONNECT_APP_ID)
            }
            ParsedConfig(
                regions,
                root.optBoolean(BridgeContract.KEY_DEDUP, true),
                root.optBoolean(BridgeContract.KEY_DEBUG_REPUSH, false),
                root.optBoolean(BridgeContract.KEY_AUTO_ICON, true),
                root.optString(BridgeContract.KEY_FROM_NAME, "").trim(),
                root.optBoolean(BridgeContract.KEY_FLIP_AUTO_INNER, false),
                root.optBoolean(BridgeContract.KEY_TABLET_SPOOF, false),
                root.optBoolean(BridgeContract.KEY_DIALER_IPHONE_SELECTOR, true),
                normalizeDialRoute(root.optString(
                    BridgeContract.KEY_DEFAULT_DIAL_ROUTE, BridgeContract.DIAL_ROUTE_AUTO
                )),
                root.optBoolean(BridgeContract.KEY_SMS_SYNC, true),
                disabled
            )
        } catch (_: Throwable) {
            defaults
        }
    }

    private fun normalizeDialRoute(raw: String?): String {
        val value = raw?.trim().orEmpty()
        return when {
            value == BridgeContract.DIAL_ROUTE_IPHONE -> BridgeContract.DIAL_ROUTE_IPHONE
            value == BridgeContract.DIAL_ROUTE_SIM_AUTO -> BridgeContract.DIAL_ROUTE_SIM_AUTO
            value.startsWith(BridgeContract.DIAL_ROUTE_SIM_PREFIX) &&
                    value.removePrefix(BridgeContract.DIAL_ROUTE_SIM_PREFIX).toIntOrNull() != null -> value
            value.isEmpty() || value == BridgeContract.DIAL_ROUTE_AUTO -> BridgeContract.DIAL_ROUTE_AUTO
            else -> BridgeContract.DIAL_ROUTE_AUTO
        }
    }

    private fun dialRouteLabel(route: String): String {
        return when {
            route == BridgeContract.DIAL_ROUTE_IPHONE -> "iPhone"
            route == BridgeContract.DIAL_ROUTE_SIM_AUTO -> "本机SIM卡"
            route.startsWith(BridgeContract.DIAL_ROUTE_SIM_PREFIX) -> {
                val slot = route.removePrefix(BridgeContract.DIAL_ROUTE_SIM_PREFIX).toIntOrNull()
                val name = dialSimOptions.firstOrNull { it.first == slot }?.second.orEmpty()
                when {
                    slot == null -> "本机SIM卡"
                    name.isNotEmpty() -> "SIM卡${slot + 1}・$name"
                    else -> "SIM卡${slot + 1}"
                }
            }
            else -> "自动（iPhone优先）"
        }
    }

    private fun sendTestSmsNotification() {
        try {
            val intent = Intent("io.github.qinwuse.milinkbridge.action.SIMULATE_IPHONE_NOTIFICATION")
                .setPackage("com.milink.service")
                .putExtra("app_id", "com.apple.mobilesms")
                .putExtra("title", "1008611")
                .putExtra("message", "这是一条来自iPhone的测试短信，用于验证系统信息收件箱同步")
                .putExtra("device_name", "iPhone 17 Pro Max")
            sendBroadcast(intent)
            toast("已发送iPhone短信测试，请到系统「信息」查看")
        } catch (error: Throwable) {
            toast("发送失败：${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun shareDiagnosticLogs() {
        if (diagnosticExporting) return
        diagnosticExporting = true
        toast("正在收集诊断日志…")
        Thread {
            val result = try {
                DiagnosticLogs.export(this)
            } catch (error: Throwable) {
                Log.w(TAG, "diagnostic export failed: $error", error)
                null
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                diagnosticExporting = false
                if (result == null) {
                    toast("导出失败，请稍后重试", long = true)
                    return@post
                }
                toast("日志已保存到 ${result.displayPath}", long = true)
                try {
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.fileprovider",
                        result.shareFile
                    )
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "MiLinkBridge 诊断日志")
                        putExtra(Intent.EXTRA_TEXT, "MiLinkBridge ${versionLabel()} 诊断日志")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(send, "发送诊断日志给作者"))
                } catch (error: Throwable) {
                    Log.w(TAG, "share diagnostic failed: $error")
                    toast("无法打开分享面板，日志仍在 ${result.displayPath}", long = true)
                }
            }
        }.start()
    }

    private fun sendTestNotification() {
        try {
            val intent = Intent("io.github.qinwuse.milinkbridge.action.SIMULATE_IPHONE_NOTIFICATION")
                .setPackage("com.milink.service")
                .putExtra("app_id", packageName)
                .putExtra("title", "测试消息")
                .putExtra("message", "这是一条模拟的iPhone通知，用来预览通知样式和标题竖线后的设备名称")
                .putExtra("device_name", "iPhone 17 Pro Max")
            sendBroadcast(intent)
            toast("已发送模拟iPhone通知，请留意通知栏")
        } catch (error: Throwable) {
            toast("发送失败：${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun saveConfig() {
        try {
            val apps = JSONObject()
            for (appId in disabledApps) apps.put(appId, false)
            if (!disabledApps.contains(XIAOMI_HYPER_CONNECT_APP_ID)) {
                apps.put(XIAOMI_HYPER_CONNECT_APP_ID, true)
            }
            val root = JSONObject()
            root.put(BridgeContract.KEY_APPS, apps)
            root.put(BridgeContract.KEY_REGION, appStoreRegion)
            root.put(BridgeContract.KEY_REGIONS, JSONArray(appStoreRegions))
            root.put(BridgeContract.KEY_DEDUP, dedupEnabled)
            root.put(BridgeContract.KEY_DEBUG_REPUSH, debugRepush)
            root.put(BridgeContract.KEY_AUTO_ICON, autoIconEnabled)
            root.put(BridgeContract.KEY_FROM_NAME, fromName)
            root.put(BridgeContract.KEY_FLIP_AUTO_INNER, flipAutoInner)
            root.put(BridgeContract.KEY_TABLET_SPOOF, tabletSpoof)
            root.put(BridgeContract.KEY_DIALER_IPHONE_SELECTOR, dialerIphoneSelector)
            root.put(BridgeContract.KEY_DEFAULT_DIAL_ROUTE, defaultDialRoute)
            root.put(BridgeContract.KEY_SMS_SYNC, smsSync)
            val values = ContentValues()
            values.put(BridgeContract.COL_JSON, root.toString())
            contentResolver.update(BridgeContract.URI_CONFIG, values, null, null)
            IconStore.setPreferredRegions(appStoreRegions)
        } catch (error: Throwable) {
            toast("保存开关失败：$error")
        }
    }

    private fun loadHistory() {
        val items = ArrayList<HistoryItem>()
        val columns = arrayOf(
            BridgeContract.COL_TIME, BridgeContract.COL_APP_ID, BridgeContract.COL_TITLE,
            BridgeContract.COL_MESSAGE, BridgeContract.COL_DEVICE,
            BridgeContract.COL_UID, BridgeContract.COL_STATUS
        )
        try {
            contentResolver.query(BridgeContract.URI_HISTORY, columns, null, null, null)?.use { cursor ->
                val idxTime = cursor.getColumnIndex(BridgeContract.COL_TIME)
                val idxApp = cursor.getColumnIndex(BridgeContract.COL_APP_ID)
                val idxTitle = cursor.getColumnIndex(BridgeContract.COL_TITLE)
                val idxMessage = cursor.getColumnIndex(BridgeContract.COL_MESSAGE)
                val idxDevice = cursor.getColumnIndex(BridgeContract.COL_DEVICE)
                val idxUid = cursor.getColumnIndex(BridgeContract.COL_UID)
                val idxStatus = cursor.getColumnIndex(BridgeContract.COL_STATUS)
                while (cursor.moveToNext()) {
                    val appId = cursor.getString(idxApp) ?: continue
                    if (appId.isEmpty()) continue
                    items.add(
                        HistoryItem(
                            time = cursor.getLong(idxTime),
                            appId = appId,
                            title = cursor.getString(idxTitle) ?: "",
                            message = cursor.getString(idxMessage) ?: "",
                            device = cursor.getString(idxDevice) ?: "",
                            uid = cursor.getInt(idxUid),
                            status = cursor.getInt(idxStatus)
                        )
                    )
                }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "loadHistory failed", error)
        }
        history = items
    }

    // ------------------------------------------------------------------ status

    private fun readStatus(): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        try {
            contentResolver.query(BridgeContract.URI_STATUS, null, null, null, null)?.use { cursor ->
                val k = cursor.getColumnIndex(BridgeContract.COL_KEY)
                val v = cursor.getColumnIndex(BridgeContract.COL_VALUE)
                if (k >= 0 && v >= 0) {
                    while (cursor.moveToNext()) {
                        val key = cursor.getString(k) ?: continue
                        map[key] = cursor.getString(v) ?: ""
                    }
                }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "readStatus failed", error)
        }
        return map
    }

    private fun parseLong(value: String?): Long {
        if (value.isNullOrEmpty()) return -1L
        return try {
            value.trim().toLong()
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun versionLabel(): String =
        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE.toString().padStart(4, '0')})"

    private fun updateStatus() {
        val installed = isMiLinkInstalled()
        val status = readStatus()
        val heartbeat = parseLong(status[BridgeContract.STATUS_HEARTBEAT])
        val hooks = status[BridgeContract.STATUS_HOOKS]
        val lastNotif = parseLong(status[BridgeContract.STATUS_LAST_NOTIFICATION])
        val lastDevice = status[BridgeContract.STATUS_LAST_DEVICE]
        val now = System.currentTimeMillis()

        val title: String
        var detail: String
        var line1: String
        var line2: String
        var line3: String
        val modelText = if (!lastDevice.isNullOrEmpty()) lastDevice else "未连接"
        var line4 = modelText
        val watchLabel = if (watchDisplayName.isBlank()) "Apple Watch" else watchDisplayName
        val line5 = if (watchFeatureEnabled) {
            "$watchLabel · ${if (watchConnected) "正在同步通知" else "未连接"}"
        } else {
            ""
        }
        val moduleActive = installed && heartbeat >= 0
                && now - heartbeat <= BridgeContract.HEARTBEAT_FRESH_MS
        var shownConnected = false
        var shownName = ""

        if (!installed) {
            title = "未检测到小米互联服务"
            detail = "本机未安装「小米互联服务」，无法同步通知\n该模块仅适用于小米 / 红米HyperOS设备"
            line1 = "模块未激活"
            line2 = "未检测到小米互联服务"
            line3 = "更新时间：—"
            statusLevel = StatusLevel.ERROR
            iphoneLevel = StatusLevel.ERROR
        } else if (!moduleActive) {
            title = "模块未激活"
            detail = "请在LSPosed中启用MiLink Bridge、勾选「小米互联服务」作用域，然后重启互联服务或手机"
            line1 = "模块未激活"
            line2 = "请在LSPosed中启用并勾选作用域"
            line3 = "更新时间：—"
            statusLevel = StatusLevel.ERROR
            iphoneLevel = StatusLevel.ERROR
        } else {
            // 模块已激活：顶部模块灯保持绿色；有 root 时使用与通知栏相同的实际连接状态
            statusLevel = StatusLevel.OK
            line1 = "模块运行中"
            shownConnected = if (connectionStateKnown) iphoneConnected else !lastDevice.isNullOrEmpty()
            shownName = lastDevice ?: if (shownConnected) "iPhone" else ""
            if (shownConnected) {
                val age = if (lastNotif > 0) friendlyAge(now - lastNotif) else "暂无"
                val ageText = if (lastNotif > 0) (if (age == "刚刚") "刚刚" else "${age}前") else "暂无"
                title = "已连接 · $shownName"
                detail = "模块运行中，iPhone通知正在同步"
                line2 = ""
                line3 = "更新时间：$ageText"
                line4 = "$shownName · 正在同步通知"
                iphoneLevel = StatusLevel.OK
            } else {
                title = "模块已激活 · iPhone未连接"
                detail = "模块运行中，但当前未检测到iPhone连接\n请确认两台手机靠近、蓝牙已开启，并完成配对"
                line2 = ""
                line3 = "更新时间：暂无"
                line4 = "iPhone未连接"
                iphoneLevel = StatusLevel.ERROR
            }
        }

        val uiVersion = miLinkVersion()
        if (!hooks.isNullOrEmpty() && heartbeat >= 0 && now - heartbeat <= BridgeContract.HEARTBEAT_FRESH_MS) {
            detail += "\nHook装载 $hooks" + if (uiVersion != null) " · 互联服务 $uiVersion" else ""
        }

        statusTitle = title
        statusDetail = detail
        heroLine1 = line1
        heroLine2 = line2
        heroLine3 = line3
        heroLine4 = line4
        heroLine5 = line5
        connectedIphoneName = if (moduleActive && shownConnected) shownName else ""
        statusDetailFull = "$title\n\n$detail"
    }

    private fun friendlyAge(millis: Long): String {
        val minutes = millis / 60_000L
        if (minutes < 1) return "刚刚"
        if (minutes < 60) return "${minutes}分钟"
        return "${minutes / 60} 小时"
    }

    private fun isMiLinkInstalled(): Boolean = miLinkVersion() != null

    private fun miLinkVersion(): String? = try {
        packageManager.getPackageInfo(MI_LINK_PACKAGE, 0).versionName
    } catch (_: Throwable) {
        null
    }

    private fun openAppDetails(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (error: Throwable) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS))
            } catch (_: Throwable) {
                toast("无法打开系统设置：$error")
            }
        }
    }

    // ------------------------------------------------------------ icon library

    private fun startPullIcons() {
        if (pullingIcons) return
        val appIds = LinkedHashSet<String>()
        for (item in history) {
            if (!TextUtils.isEmpty(item.appId)) appIds.add(item.appId)
        }
        if (appIds.isEmpty()) {
            toast("还没有可拉取的应用，请先接收iPhone通知")
            return
        }
        pullingIcons = true
        pullProgress = 0
        pullTotal = appIds.size
        val app = applicationContext
        val ids = ArrayList(appIds)
        val total = ids.size
        iconIo.execute {
            var success = 0
            var skipped = 0
            var failed = 0
            for ((index, appId) in ids.withIndex()) {
                try {
                    if (IconStore.hasIcon(app, appId)) {
                        skipped++
                    } else if (IconStore.fetchAutoSync(app, appId)) {
                        success++
                    } else {
                        failed++
                    }
                } catch (error: Throwable) {
                    failed++
                    Log.w(TAG, "pull icon failed: $appId", error)
                }
                val done = index + 1
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) pullProgress = done
                }
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                pullingIcons = false
                Log.i(TAG, "pull icons done added=$success skipped=$skipped failed=$failed")
                toast("图标拉取完成：新增 $success，已有跳过 $skipped，失败 $failed", long = true)
                reloadRequested.clear()
                loadData()
            }
        }
    }

    /** Background auto-fetch for apps in history without any icon, in configured region priority. */
    private fun autoFetchIconsIfNeeded() {
        if (!autoIconEnabled || pullingIcons || autoFetchRunning) return
        val app = applicationContext
        val missing = LinkedHashSet<String>()
        for (item in history) {
            if (item.appId.isEmpty() || item.appId == packageName) continue
            if (autoFetchAttempted.contains(item.appId)) continue
            if (!IconStore.hasIcon(app, item.appId)) missing.add(item.appId)
        }
        if (missing.isEmpty()) return
        autoFetchRunning = true
        autoFetchAttempted.addAll(missing)
        val ids = ArrayList(missing)
        iconIo.execute {
            var fetched = 0
            try {
                for (appId in ids) {
                    if (IconStore.fetchAutoSync(app, appId)) fetched++
                }
            } finally {
                autoFetchRunning = false
            }
            Log.i(TAG, "auto icon fetch done: fetched=$fetched of ${ids.size}")
            if (fetched > 0) {
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    reloadRequested.clear()
                    loadData()
                }
            }
        }
    }

    /** Background App Store name lookup for bundle ids without a built-in / installed name. */
    private fun autoFetchNamesIfNeeded() {
        if (nameFetchRunning) return
        val app = applicationContext
        val region = appStoreRegion
        val missing = LinkedHashSet<String>()
        for (item in history) {
            val id = item.appId
            if (id.isEmpty() || id == packageName) continue
            if (nameFetchAttempted.contains(id)) continue
            if (AppIconResolver.hasBuiltinName(id) || AppNameStore.hasCachedName(app, id)) continue
            missing.add(id)
        }
        if (missing.isEmpty()) return
        nameFetchRunning = true
        nameFetchAttempted.addAll(missing)
        val ids = ArrayList(missing)
        iconIo.execute {
            var fetched = 0
            try {
                for (appId in ids) {
                    if (AppNameStore.fetchAndCache(app, appId, region) != null) fetched++
                }
            } finally {
                nameFetchRunning = false
            }
            Log.i(TAG, "auto app name fetch done: fetched=$fetched of ${ids.size}")
            if (fetched > 0) {
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    loadData()
                }
            }
        }
    }

    // ---------------------------------------------------------- custom icon pack

    private fun openIconPackPicker() {
        if (importingPack) return
        try {
            importPackLauncher.launch(arrayOf(
                "application/zip", "application/x-zip-compressed", "application/octet-stream"
            ))
        } catch (error: Throwable) {
            toast("无法打开文件选择器：$error", long = true)
        }
    }

    private fun importCustomPack(uri: Uri) {
        if (importingPack) return
        importingPack = true
        val app = applicationContext
        iconIo.execute {
            var count = 0
            var error: String? = null
            try {
                val input = app.contentResolver.openInputStream(uri)
                    ?: throw IOException("无法打开所选文件")
                input.use { count = IconPackImporter.importZip(app, it) }
            } catch (t: Throwable) {
                error = t.message ?: t.toString()
                Log.w(TAG, "import icon pack failed", t)
            }
            mainHandler.post {
                importingPack = false
                if (isFinishing || isDestroyed) return@post
                if (error == null) {
                    IconStore.clearMemoryCache()
                    reloadRequested.clear()
                    updateCustomPackCount()
                    loadData()
                    toast("导入完成：${count}个自定义图标", long = true)
                } else {
                    toast("导入失败：$error", long = true)
                }
            }
        }
    }

    private fun clearCustomPack() {
        IconPackImporter.clear(applicationContext)
        IconStore.clearMemoryCache()
        reloadRequested.clear()
        updateCustomPackCount()
        loadData()
        toast("已清除自定义图标")
    }

    // ------------------------------------------------------------ keep-alive

    private fun rootErrorMessage(detail: String?): String {
        if (detail.isNullOrEmpty()) return "未获得授权"
        if (detail.contains("NO_SU")) return "未找到su（请确认已安装KernelSU/Magisk）"
        if (detail.contains("TIMEOUT")) return "等待授权超时"
        if (detail.contains("MILINK_FAIL")) return "保活守护进程启动失败"
        var compact = detail.replace('\n', ' ').trim()
        if (compact.length > 120) compact = compact.take(120) + "…"
        return compact
    }

    private fun selectKeepAliveMode(mode: String) {
        if (mode == RootKeepAlive.MODE_ROOT && !hasRoot) {
            toast("需要Root权限")
            return
        }
        val previous = RootKeepAlive.getMode(this)
        when (mode) {
            RootKeepAlive.MODE_OFF -> {
                RootKeepAlive.setMode(this, RootKeepAlive.MODE_OFF)
                keepAliveMode = RootKeepAlive.getMode(this)
                if (RootKeepAlive.MODE_ROOT == previous) {
                    RootKeepAlive.applyAsync(this, false) { _, _ ->
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) toast("后台保活已关闭")
                        }
                    }
                } else {
                    toast("后台保活已关闭")
                }
            }
            RootKeepAlive.MODE_MANUAL -> {
                if (RootKeepAlive.MODE_ROOT == previous) {
                    RootKeepAlive.applyAsync(this, false, null)
                }
                RootKeepAlive.setMode(this, RootKeepAlive.MODE_MANUAL)
                keepAliveMode = RootKeepAlive.getMode(this)
                dialog = DialogState.ManualKeepAlive
            }
            else -> {
                toast("正在开启Root模式自动保活…")
                RootKeepAlive.applyAsync(this, true) { ok, detail ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (ok) {
                            RootKeepAlive.setMode(this, RootKeepAlive.MODE_ROOT)
                            keepAliveMode = RootKeepAlive.getMode(this)
                            toast("后台保活已开启（Root模式）")
                        } else {
                            toast("Root模式自动保活失败：${rootErrorMessage(detail)}，可以改用手动设置", long = true)
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ update check

    private fun checkForUpdate(manual: Boolean = true) {
        if (updateChecking) return
        updateChecking = true
        UpdateChecker.checkAsync(BuildConfig.VERSION_NAME, updateSource) { info, error ->
            mainHandler.post {
                updateChecking = false
                if (isFinishing || isDestroyed) return@post
                if (error != null || info == null) {
                    Log.w(TAG, "update check failed: $error")
                    if (manual) toast("检查更新失败：${error ?: "未知错误"}", long = true)
                    return@post
                }
                Log.i(TAG, "update check ok: latest=${info.tagName} current=${BuildConfig.VERSION_NAME} newer=${info.newer}")
                if (!info.newer) {
                    if (manual) {
                        toast(
                            "当前v${versionLabel()} · 最新${info.tagName}",
                            long = true
                        )
                    }
                    return@post
                }
                var notes = info.body?.trim().orEmpty()
                if (notes.length > 1400) notes = notes.take(1400) + "…"
                val message = "当前版本：v${versionLabel()}\n最新版本：${info.tagName}" +
                        if (notes.isNotEmpty()) "\n\n$notes" else ""
                dialog = DialogState.Update(
                    "发现新版本 ${info.tagName}",
                    message,
                    info.apkUrl.orEmpty(),
                    info.htmlUrl
                )
            }
        }
    }

    private fun startUpdateDownload(info: DialogState.Update) {
        val url = info.apkUrl
        if (url.isBlank()) {
            dialog = null
            openExternalUrl(info.htmlUrl)
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            toast("请先允许安装未知应用，然后返回重试", long = true)
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (error: Throwable) {
                toast("无法打开安装权限设置：${error.message ?: error}")
            }
            return
        }
        if (updateDownloading) return
        val dir = File(cacheDir, "updates")
        if (dir.exists()) dir.listFiles()?.forEach { it.delete() } else dir.mkdirs()
        val destination = File(dir, "MiLinkBridge-update.apk")
        updateDownloading = true
        updateProgress = 0f
        UpdateDownloader.downloadAsync(url, destination, { downloaded, total ->
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                updateProgress = if (total > 0L) {
                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else if (downloaded > 0L) {
                    // 没有 Content-Length 时缓慢推进，避免进度条一直停在 0
                    (updateProgress + 0.02f).coerceAtMost(0.95f)
                } else {
                    updateProgress
                }
            }
        }) { file, error ->
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                updateDownloading = false
                if (error != null || file == null) {
                    Log.w(TAG, "update download failed: $error")
                    toast("下载更新失败：${error ?: "未知错误"}", long = true)
                    return@post
                }
                updateProgress = 1f
                dialog = null
                toast("下载完成，正在打开安装界面")
                installApkFile(file)
            }
        }
    }

    private fun installApkFile(file: File) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                toast("请先允许安装未知应用，然后重试", long = true)
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
                return
            }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (error: Throwable) {
            Log.w(TAG, "install apk failed: $error")
            toast("无法打开安装界面：${error.message ?: error}", long = true)
        }
    }

    private fun openExternalUrl(url: String?) {
        if (url.isNullOrEmpty()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (error: Throwable) {
            toast("无法打开链接：$error")
        }
    }

    private fun openQqGroup(groupNumber: String) {
        val uri = Uri.parse(
            "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$groupNumber&card_type=group&source=qrcode"
        )
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(QQ_PACKAGE))
        } catch (_: ActivityNotFoundException) {
            toast("未安装手机QQ，请先安装后再申请加群", long = true)
        } catch (error: Throwable) {
            toast("无法打开QQ群申请页面：${error.message ?: error}", long = true)
        }
    }

    // ------------------------------------------------------------- data helpers

    private fun resolveAppLabel(appId: String): String {
        appLabelCache[appId]?.let { return it }
        val resolved = resolveAppLabelUncached(appId)
        appLabelCache[appId] = resolved
        return resolved
    }

    private fun resolveAppLabelUncached(appId: String): String {
        // iOS bundle id is the single source of truth: App Store lookup cache first,
        // then audited built-in names, and only then the installed Android app label.
        AppNameStore.cachedName(this, appId)?.let { return it }
        if (AppIconResolver.hasBuiltinName(appId)) return AppIconResolver.displayName(appId)
        val pkg = AppIconResolver.resolvePackage(this, appId)
        if (pkg != null) {
            try {
                val label = packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0))
                if (!TextUtils.isEmpty(label)) return label.toString()
            } catch (_: Throwable) {
            }
        }
        return AppIconResolver.displayName(appId)
    }

    private fun resolveAppIcon(appId: String): Bitmap {
        appIconCache[appId]?.let { return it }
        val resolved = resolveAppIconUncached(appId)
        appIconCache[appId] = resolved
        return resolved
    }

    private fun resolveAppIconUncached(appId: String): Bitmap {
        IconStore.getCustomIcon(this, appId)?.let { return it }
        // Prefer icons fetched by the exact iOS bundle id so a wrong Android alias
        // can never permanently replace the real app icon.
        IconStore.getCachedIcon(this, appId, appStoreRegion)?.let { return it }
        val pkg = AppIconResolver.resolvePackage(this, appId)
        if (pkg != null) {
            AppIconResolver.loadIcon(this, pkg)?.let { return it }
        }
        IconStore.getIcon(this, appId, appStoreRegion, autoIconEnabled)?.let { return it }
        if (autoIconEnabled && reloadRequested.add(appId) && !reloadScheduled) {
            reloadScheduled = true
            mainHandler.postDelayed({
                reloadScheduled = false
                loadData()
            }, 2500)
        }
        return AppIconResolver.fallbackBadge(appId)
    }

    private fun regionName(code: String): String = IconStore.regionDisplayName(code)

    private fun moveRegion(index: Int, delta: Int) {
        val target = index + delta
        if (index !in appStoreRegions.indices || target !in appStoreRegions.indices) return
        val list = appStoreRegions.toMutableList()
        val moved = list.removeAt(index)
        list.add(target, moved)
        appStoreRegions = list
        saveConfig()
    }

    private fun resetAppStoreRegions() {
        appStoreRegions = IconStore.defaultRegions()
        saveConfig()
        toast("已恢复默认：仅启用中国大陆(CN)")
    }

    private fun toggleAppStoreRegion(code: String) {
        val normalized = IconStore.normalizeRegion(code)
        val current = appStoreRegions
        if (current.contains(normalized)) {
            if (current.size <= 1) {
                toast("至少保留一个App Store地区")
                return
            }
            appStoreRegions = current.filterNot { it == normalized }
        } else {
            appStoreRegions = current + normalized
        }
        saveConfig()
    }

    private fun handleTitleBarTap() {
        val now = SystemClock.elapsedRealtime()
        if (debugTitleTapCount > 0 && now - debugTitleLastTapAt > 5000L) {
            debugTitleTapCount = 0
        }
        debugTitleLastTapAt = now
        debugTitleTapCount++
        if (debugTitleTapCount >= 5) {
            debugTitleTapCount = 0
            debugTitleLastTapAt = 0L
            if (!debugSwitchVisible) {
                debugSwitchVisible = true
                toast("调试模式开关已显示")
            } else {
                debugSwitchVisible = false
            }
        }
    }

    private fun keepAliveLabel(mode: String): String = when (mode) {
        RootKeepAlive.MODE_ROOT -> "Root 模式"
        RootKeepAlive.MODE_MANUAL -> "手动设置"
        else -> "关闭"
    }

    private fun guardIntervalLabel(minutes: Int): String =
        if (minutes == 0) "实时监测" else "${minutes} 分钟"

    private fun bgModeLabel(mode: String): String = when (mode) {
        BG_SOLID -> "纯白/纯黑"
        BG_IMAGE -> "自定义图片"
        else -> "默认"
    }

    private data class HistoryItem(
        val time: Long,
        val appId: String,
        val title: String,
        val message: String,
        val device: String,
        val uid: Int,
        val status: Int
    )

    private data class AppStat(
        val appId: String,
        var lastTime: Long,
        var synced: Int,
        var blocked: Int
    )

    private enum class StatusLevel { OK, WARN, ERROR }

    private enum class SettingsSubPage(val title: String, val subtitle: String) {
        NOTIFICATIONS("通知偏好", ""),
        CONNECTIVITY("后台保活", ""),
        CALL("通话", ""),
        SMS("短信扩展", ""),
        DEFAULT_DIAL_ROUTE("默认拨号线路", "选择电话应用默认使用的拨出线路"),
        INTERFACE("模块界面", ""),
        ICONS("通知图标", ""),
        THEME("外观模式", ""),
        REGION("App Store 地区优先级", ""),
        REGION_PICKER("选择 App Store 地区", "勾选需要参与图标拉取的 App Store 地区"),
        KEEP_ALIVE("后台保活", ""),
        GUARD_NOTIFY_IPHONE("iPhone 连接状态改变通知", ""),
        GUARD_NOTIFY_WATCH("Apple Watch连接状态改变通知", ""),
        GUARD_INTERVAL_IPHONE("iPhone 检测间隔", ""),
        GUARD_INTERVAL_WATCH("Apple Watch检测间隔", ""),
        BACKGROUND("APP 背景", "更改 APP 的背景样式"),
        UPDATE_SOURCE("检查更新来源", "选择检查更新时使用的站点")
    }

    private sealed interface DialogState {
        data object ManualKeepAlive : DialogState
        data object Status : DialogState
        data object ClearCustomPack : DialogState
        data object ClearHistory : DialogState
        data object HistoryTime : DialogState
        data object HistoryTimeCustom : DialogState
        data object HistoryRetention : DialogState
        data object FromName : DialogState
        data object StatusTitle : DialogState
        data object StatusIphoneName : DialogState
        data object StatusWatchName : DialogState
        data class Update(
            val title: String,
            val message: String,
            val apkUrl: String,
            val htmlUrl: String
        ) : DialogState
    }

    private fun notifyModeLabel(mode: Int): String = when (mode) {
        1 -> "仅断开"
        2 -> "仅恢复"
        3 -> "都通知"
        else -> "不通知"
    }

    private data class HeroStats(val today: Int, val apps: Int, val blocked: Int)

    // ================================================================ compose

    @Suppress("DEPRECATION")
    @Composable
    private fun SystemBarsEffect(isDark: Boolean) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    @Composable
    private fun DashboardScreen() {
        val bgBackdrop = rememberLayerBackdrop()
        val pageBackdrop = rememberLayerBackdrop()
        val listState = rememberLazyListState()
        val subListState = rememberLazyListState()
        var topBarHeightPx by remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
        val isTablet = configuration.smallestScreenWidthDp >= 600
        val useSideDock = isLandscape || isTablet
        val subPage = settingsSubPage

        LaunchedEffect(selectedTab) {
            settingsSubPage = null
            settingsSubPageReturn = null
            listState.scrollToItem(0)
        }
        LaunchedEffect(subPage) {
            if (subPage != null) subListState.scrollToItem(0)
            if (subPage == SettingsSubPage.CALL) {
                loadConfig()
                watchIo.execute {
                    val raw = LinkGuard.queryActiveSimSlots()
                    val parsed = raw.mapNotNull { entry ->
                        val parts = entry.split("|", limit = 2)
                        val slot = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                        slot to parts.getOrNull(1).orEmpty()
                    }
                    runOnUiThread { dialSimOptions = parsed }
                }
            }
        }
        val closeSubPage: () -> Unit = {
            val back = settingsSubPageReturn
            settingsSubPageReturn = null
            settingsSubPage = back
        }
        BackHandler(enabled = subPage != null) { closeSubPage() }

        // Transparent root Scaffold only hosts Miuix dialogs (GlassDialog needs a root Scaffold);
        // its insets padding is intentionally ignored so content can scroll under the glass top bar.
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            // Everything in this layer is sampled by the glass dock and the progressive top bar.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(pageBackdrop)
            ) {
                PageBackground(bgBackdrop)
                val topPad = with(density) { topBarHeightPx.toDp() }
                if (subPage == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (isTablet) Modifier.padding(start = 116.dp) else Modifier)
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = if (isTablet) {
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxHeight()
                                    .widthIn(max = 680.dp)
                                    .fillMaxWidth()
                            } else {
                                Modifier.fillMaxSize()
                            },
                            contentPadding = PaddingValues(
                                start = if (isTablet) 18.dp else if (isLandscape) 98.dp else 18.dp,
                                end = 18.dp,
                                top = if (topBarHeightPx > 0) topPad + 8.dp else 104.dp,
                                bottom = if (isTablet || isLandscape) navBottom + 24.dp else navBottom + 104.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (selectedTab != 1) {
                                item(key = "hero") {
                                    if (selectedTab == 0) {
                                        HeroCard(bgBackdrop, showStats = false)
                                    } else {
                                        PhoneHeroCard(bgBackdrop)
                                    }
                                }
                            } else {
                                item(key = "watch_hero") { WatchHeroCard(bgBackdrop) }
                            }
                            when (selectedTab) {
                                0 -> settingsTabContent(bgBackdrop)
                                1 -> watchTabContent(bgBackdrop)
                                2 -> appsTabContent(bgBackdrop)
                                else -> historyTabContent(bgBackdrop)
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = subListState,
                            modifier = if (isTablet) {
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxHeight()
                                    .widthIn(max = 680.dp)
                                    .fillMaxWidth()
                            } else {
                                Modifier.fillMaxSize()
                            },
                            contentPadding = PaddingValues(
                                start = 18.dp,
                                end = 18.dp,
                                top = if (topBarHeightPx > 0) topPad + 8.dp else 104.dp,
                                bottom = navBottom + 40.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when (subPage) {
                                SettingsSubPage.REGION -> {
                                    val regions = appStoreRegions
                                    val chunks = regions.chunked(REGION_PAGE_CHUNK_SIZE)
                                    item(key = "region_header") {
                                        RegionPriorityHeaderContent(
                                            backdrop = bgBackdrop,
                                            regionCount = regions.size
                                        )
                                    }
                                    itemsIndexed(
                                        items = chunks,
                                        key = { index, _ -> "region_chunk_$index" }
                                    ) { chunkIndex, chunk ->
                                        RegionPriorityChunkContent(
                                            backdrop = bgBackdrop,
                                            startIndex = chunkIndex * REGION_PAGE_CHUNK_SIZE,
                                            regions = chunk,
                                            totalCount = regions.size,
                                            onMoveUp = { index -> moveRegion(index, -1) },
                                            onMoveDown = { index -> moveRegion(index, 1) }
                                        )
                                    }
                                    item(key = "region_footer") {
                                        RegionPriorityFooterContent(
                                            backdrop = bgBackdrop,
                                            onAddRegions = {
                                                settingsSubPageReturn = SettingsSubPage.REGION
                                                settingsSubPage = SettingsSubPage.REGION_PICKER
                                            },
                                            onReset = { resetAppStoreRegions() }
                                        )
                                    }
                                }
                                SettingsSubPage.REGION_PICKER -> {
                                    val allRegions = IconStore.allRegions()
                                    val chunks = allRegions.chunked(REGION_PAGE_CHUNK_SIZE)
                                    val selected = appStoreRegions.toSet()
                                    item(key = "region_picker_done") {
                                        RegionPickerTopButtonContent(
                                            backdrop = bgBackdrop,
                                            onDone = { closeSubPage() }
                                        )
                                    }
                                    item(key = "region_picker_header") {
                                        RegionPickerHeaderContent(
                                            backdrop = bgBackdrop,
                                            selectedCount = selected.size,
                                            totalCount = allRegions.size
                                        )
                                    }
                                    itemsIndexed(
                                        items = chunks,
                                        key = { index, _ -> "region_picker_chunk_$index" }
                                    ) { chunkIndex, chunk ->
                                        RegionPickerChunkContent(
                                            backdrop = bgBackdrop,
                                            startIndex = chunkIndex * REGION_PAGE_CHUNK_SIZE,
                                            regions = chunk,
                                            selectedRegions = selected,
                                            onToggle = { code -> toggleAppStoreRegion(code) }
                                        )
                                    }
                                }
                                else -> {
                                    item(key = "sub_options") { SettingsSubPageContent(subPage, bgBackdrop) }
                                }
                            }
                        }
                    }
                }
            }
            if (subPage == null) {
                GlassTopAppBar(
                    title = "澎湃互联增强",
                    subtitle = "MiLink Bridge・v${versionLabel()}",
                    expandable = false,
                    progressiveBlur = true,
                    backdrop = pageBackdrop,
                    isContentScrolled = listState.canScrollBackward,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .then(if (isTablet) Modifier.padding(start = 116.dp) else Modifier)
                        .onSizeChanged { topBarHeightPx = it.height }
                )
                // 透明点击层盖在顶栏上，连续点击 5 次才会显示隐藏的调试模式开关。
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(
                            with(density) {
                                if (topBarHeightPx > 0) topBarHeightPx.toDp() else 96.dp
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { handleTitleBarTap() }
                )
                FloatingDock(
                    backdrop = pageBackdrop,
                    selectedIndex = selectedTab,
                    showLabels = dockShowLabels,
                    vertical = useSideDock,
                    onSelect = { selectedTab = it },
                    modifier = if (useSideDock) {
                        Modifier
                            .align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Start))
                            .padding(start = 10.dp)
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = navBottom + 10.dp)
                    }
                )
            } else {
                GlassTopAppBar(
                    title = subPage.title,
                    subtitle = subPage.subtitle,
                    expandable = false,
                    progressiveBlur = true,
                    backdrop = pageBackdrop,
                    isContentScrolled = subListState.canScrollBackward,
                    navigationIcon = {
                        GlassIconButton(onClick = closeSubPage) {
                            ChevronLeftGlyph(color = MiuixTheme.colorScheme.onSurface)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onSizeChanged { topBarHeightPx = it.height }
                )
            }
            AppDialogHost(pageBackdrop)
        }
        }
    }

@Composable
    private fun FloatingDock(
        backdrop: LayerBackdrop,
        selectedIndex: Int,
        showLabels: Boolean,
        vertical: Boolean,
        onSelect: (Int) -> Unit,
        modifier: Modifier = Modifier
    ) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val density = LocalDensity.current
        val dockCorner = 28.dp
        val shape = remember {
            // 内外统一使用同一圆角半径，避免竖排时内层滑块因宽高比被拉成椭圆角
            GlassShape(dockCorner, smoothing = 0f)
        }
        val scope = rememberCoroutineScope()
        val indicatorStart = remember { Animatable(0f) }
        val indicatorEnd = remember { Animatable(0f) }
        var indicatorReady by remember { mutableStateOf(false) }
        val itemBounds = remember { arrayOfNulls<Rect>(DOCK_TABS.size) }
        var boundsTick by remember { mutableIntStateOf(0) }
        var dragging by remember { mutableStateOf(false) }
        var hoverIndex by remember { mutableIntStateOf(selectedIndex) }
        // pointerInput(vertical) 的手势闭包不会随重组刷新，必须通过 State 读取最新的选中项，
        // 否则在非首个标签页拖动后松手时，target == 当前标签却被旧值判成“不同”，导致滑块卡在中间。
        val currentSelected by rememberUpdatedState(selectedIndex)
        val dragStart = remember { mutableFloatStateOf(0f) }
        val dragEnd = remember { mutableFloatStateOf(0f) }
        val indicatorSpring = remember {
            // 快速跟手：临界阻尼、较高刚度，约 0.25s 内滑到位且不回弹。
            spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 900f)
        }
        // 参考系统电话 App 底栏：选中项是一颗柔和的中性浅灰胶囊（不抢眼的白色/深灰填充），
        // 图标和文字用主色；按下立即切换，不额外叠加灰色触摸遮罩。
        val indicatorFill = Brush.verticalGradient(
            if (isDark) {
                listOf(Color.White.copy(alpha = if (dragging) 0.20f else 0.14f), Color.White.copy(alpha = if (dragging) 0.14f else 0.09f))
            } else {
                listOf(Color.Black.copy(alpha = if (dragging) 0.085f else 0.055f), Color.Black.copy(alpha = if (dragging) 0.06f else 0.035f))
            }
        )

        fun axisStart(rect: Rect): Float = if (vertical) rect.top else rect.left
        fun axisEnd(rect: Rect): Float = if (vertical) rect.bottom else rect.right
        fun axisCenter(rect: Rect): Float = (axisStart(rect) + axisEnd(rect)) / 2f

        LaunchedEffect(selectedIndex, boundsTick, vertical) {
            val target = itemBounds.getOrNull(selectedIndex) ?: return@LaunchedEffect
            if (!indicatorReady) {
                indicatorStart.snapTo(axisStart(target))
                indicatorEnd.snapTo(axisEnd(target))
                indicatorReady = true
            } else {
                coroutineScope {
                    launch { indicatorStart.animateTo(axisStart(target), indicatorSpring) }
                    launch { indicatorEnd.animateTo(axisEnd(target), indicatorSpring) }
                }
            }
        }

        val containerModifier = modifier
            .glassPanel(
                backdrop = backdrop,
                shape = shape,
                style = GlassDefaults.style(isDark),
                material = GlassMaterials.puredThinGlass(isDark),
                stroke = GlassEdgeStrokes.forTheme(isDark),
                shading = false
            )
            .clip(shape)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .pointerInput(vertical) {
                detectDragGestures(
                    onDragStart = {
                        if (indicatorReady) {
                            dragging = true
                            hoverIndex = currentSelected
                            dragStart.floatValue = indicatorStart.value
                            dragEnd.floatValue = indicatorEnd.value
                        }
                    },
                    onDragCancel = {
                        if (dragging) {
                            dragging = false
                            val target = itemBounds.getOrNull(hoverIndex)
                            scope.launch {
                                indicatorStart.snapTo(dragStart.floatValue)
                                indicatorEnd.snapTo(dragEnd.floatValue)
                                if (hoverIndex != currentSelected) onSelect(hoverIndex)
                                else if (target != null) {
                                    coroutineScope {
                                        launch { indicatorStart.animateTo(axisStart(target), indicatorSpring) }
                                        launch { indicatorEnd.animateTo(axisEnd(target), indicatorSpring) }
                                    }
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        if (dragging) {
                            val target = hoverIndex
                            dragging = false
                            scope.launch {
                                indicatorStart.snapTo(dragStart.floatValue)
                                indicatorEnd.snapTo(dragEnd.floatValue)
                                val bounds = itemBounds.getOrNull(target)
                                if (target != currentSelected) {
                                    onSelect(target)
                                } else if (bounds != null) {
                                    coroutineScope {
                                        launch { indicatorStart.animateTo(axisStart(bounds), indicatorSpring) }
                                        launch { indicatorEnd.animateTo(axisEnd(bounds), indicatorSpring) }
                                    }
                                }
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        if (!dragging) return@detectDragGestures
                        change.consume()
                        val first = itemBounds.firstOrNull { it != null } ?: return@detectDragGestures
                        val last = itemBounds.lastOrNull { it != null } ?: return@detectDragGestures
                        val span = dragEnd.floatValue - dragStart.floatValue
                        val delta = if (vertical) dragAmount.y else dragAmount.x
                        val minStart = axisStart(first)
                        val maxStart = (axisEnd(last) - span).coerceAtLeast(minStart)
                        val nextStart = (dragStart.floatValue + delta).coerceIn(minStart, maxStart)
                        dragStart.floatValue = nextStart
                        dragEnd.floatValue = nextStart + span
                        val center = nextStart + span / 2f
                        var best = 0
                        var bestDist = Float.MAX_VALUE
                        itemBounds.forEachIndexed { index, rect ->
                            if (rect != null) {
                                val dist = kotlin.math.abs(center - axisCenter(rect))
                                if (dist < bestDist) {
                                    bestDist = dist
                                    best = index
                                }
                            }
                        }
                        hoverIndex = best
                    }
                )
            }

        val dockItems: @Composable () -> Unit = {
            val activeIndex = if (dragging) hoverIndex else selectedIndex
            DOCK_TABS.forEachIndexed { index, label ->
                val selected = index == activeIndex
                val tint = if (selected) onSurface else onSurface.copy(alpha = 0.55f)
                val itemWidth = if (showLabels) 82.dp else 62.dp
                val itemHeight = if (showLabels) 56.dp else 40.dp
                Column(
                    modifier = Modifier
                        .then(
                            if (vertical) Modifier.height(itemHeight).width(if (showLabels) 92.dp else 72.dp)
                            else Modifier.width(itemWidth)
                        )
                        .onGloballyPositioned { coords ->
                            val rect = coords.boundsInParent()
                            if (itemBounds[index] != rect) {
                                itemBounds[index] = rect
                                boundsTick++
                            }
                        }
                        .clip(RoundedCornerShape(dockCorner))
                        .pointerInput(index, selectedIndex) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                // 手指一按下就立即切换，不等抬起
                                onSelect(index)
                                // 等待手势结束；不消费事件，让外层仍可检测横向拖动
                                do {
                                    val event = awaitPointerEvent()
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .padding(vertical = if (showLabels) 7.dp else 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    DockGlyph(
                        index = index,
                        color = onSurface,
                        modifier = Modifier
                            .size(22.dp)
                            .alpha(if (selected) 1f else 0.55f)
                    )
                    if (showLabels) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = label,
                            style = MiuixTheme.textStyles.footnote2,
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Box(modifier = containerModifier) {
            // Draw the sliding indicator in the draw phase only: reading the Animatable values
            // inside the Canvas lambda skips recomposition/layout, so animating the pill no longer
            // rebuilds the glass dock subtree every frame.
            val baseRect = itemBounds.firstOrNull { it != null }
            if (indicatorReady && baseRect != null) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val rawStart = if (dragging) dragStart.floatValue else indicatorStart.value
                    val rawEnd = if (dragging) dragEnd.floatValue else indicatorEnd.value
                    val length = (rawEnd - rawStart).coerceAtLeast(1f)
                    val thickness = if (vertical) baseRect.width else baseRect.height
                    val corner = CornerRadius(dockCorner.toPx(), dockCorner.toPx())
                    if (vertical) {
                        drawRoundRect(
                            brush = indicatorFill,
                            topLeft = Offset(0f, rawStart),
                            size = Size(thickness, length),
                            cornerRadius = corner
                        )
                    } else {
                        drawRoundRect(
                            brush = indicatorFill,
                            topLeft = Offset(rawStart, 0f),
                            size = Size(length, thickness),
                            cornerRadius = corner
                        )
                    }
                }
            }
            if (vertical) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { dockItems() }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) { dockItems() }
            }
        }
    }
    @Composable
    private fun DockGlyph(index: Int, color: Color, modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
            val unit = size.minDimension / 24f
            when (index) {
                0 -> {
                    // 设置：三条滑杆
                    val stroke = 2f * unit
                    val ys = floatArrayOf(6f, 12f, 18f)
                    val knobs = floatArrayOf(8f, 16f, 10f)
                    for (i in 0..2) {
                        val y = ys[i] * unit
                        drawLine(color, Offset(3f * unit, y), Offset(21f * unit, y), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawCircle(color, radius = 2.6f * unit, center = Offset(knobs[i] * unit, y))
                    }
                }
                1 -> {
                    // 手表连接：表盘与表冠
                    val stroke = 2f * unit
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(6.2f * unit, 4.4f * unit),
                        size = Size(11.2f * unit, 15.2f * unit),
                        cornerRadius = CornerRadius(3.3f * unit, 3.3f * unit),
                        style = Stroke(width = stroke)
                    )
                    drawLine(
                        color,
                        Offset(17.4f * unit, 9.4f * unit),
                        Offset(20f * unit, 9.4f * unit),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    val center = Offset(11.8f * unit, 12f * unit)
                    drawLine(color, center, Offset(11.8f * unit, 8.7f * unit), strokeWidth = 1.7f * unit, cap = StrokeCap.Round)
                    drawLine(color, center, Offset(14.3f * unit, 13.3f * unit), strokeWidth = 1.7f * unit, cap = StrokeCap.Round)
                }
                2 -> {
                    // 应用开关：四宫格
                    val side = 7.4f * unit
                    val radius = CornerRadius(2.2f * unit, 2.2f * unit)
                    drawRoundRect(color, Offset(3f * unit, 3f * unit), Size(side, side), radius)
                    drawRoundRect(color, Offset(13.6f * unit, 3f * unit), Size(side, side), radius)
                    drawRoundRect(color, Offset(3f * unit, 13.6f * unit), Size(side, side), radius)
                    drawRoundRect(color, Offset(13.6f * unit, 13.6f * unit), Size(side, side), radius)
                }
                else -> {
                    // 通知历史：时钟
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color, radius = 8.6f * unit, center = center, style = Stroke(width = 2f * unit))
                    drawLine(
                        color,
                        center,
                        Offset(center.x, center.y - 5f * unit),
                        strokeWidth = 2f * unit,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color,
                        center,
                        Offset(center.x + 3.4f * unit, center.y + 1.8f * unit),
                        strokeWidth = 2f * unit,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }

    private fun backgroundImageFile(): File = File(filesDir, BG_IMAGE_FILE)

    private fun loadBackgroundImage(): ImageBitmap? {
        val file = backgroundImageFile()
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveBackgroundImage(uri: Uri) {
        try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width.coerceAtLeast(1)
                val h = info.size.height.coerceAtLeast(1)
                val scale = minOf(1f, 2400f / maxOf(w, h))
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1)
                )
            }
            backgroundImageFile().outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bitmap.recycle()
            prefs().edit().putString(KEY_BG_MODE, BG_IMAGE).apply()
            bgImageVersion++
            bgMode = BG_IMAGE
            toast("已设置自定义背景图片")
        } catch (_: Throwable) {
            toast("设置背景图片失败，请换一张图片重试")
        }
    }

    @Composable
    private fun PageBackground(backdrop: LayerBackdrop) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val background = MiuixTheme.colorScheme.background
        val image = remember(bgMode, bgImageVersion) {
            if (bgMode == BG_IMAGE) loadBackgroundImage() else null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .drawBehind {
                    drawRect(background)
                    if (bgMode == BG_IMAGE && image != null) {
                        val iw = image.width.toFloat()
                        val ih = image.height.toFloat()
                        val scale = maxOf(size.width / iw, size.height / ih)
                        val srcW = (size.width / scale).coerceAtMost(iw).coerceAtLeast(1f)
                        val srcH = (size.height / scale).coerceAtMost(ih).coerceAtLeast(1f)
                        drawImage(
                            image = image,
                            srcOffset = IntOffset(
                                ((iw - srcW) / 2f).toInt().coerceAtLeast(0),
                                ((ih - srcH) / 2f).toInt().coerceAtLeast(0)
                            ),
                            srcSize = IntSize(srcW.toInt(), srcH.toInt()),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.Medium
                        )
                        drawRect(if (isDark) Color(0x4D000000) else Color(0x40FFFFFF))
                        return@drawBehind
                    }
                    if (bgMode == BG_SOLID) {
                        drawRect(if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF))
                        return@drawBehind
                    }
                    if (isDark) {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0B0E15), Color(0xFF11152A), Color(0xFF0C1018))
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x993482FF), Color(0x003482FF)),
                                center = Offset(size.width * 0.86f, size.height * 0.10f),
                                radius = size.width * 0.95f
                            ),
                            radius = size.width * 0.95f,
                            center = Offset(size.width * 0.86f, size.height * 0.10f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x777C5CFC), Color(0x007C5CFC)),
                                center = Offset(size.width * 0.02f, size.height * 0.40f),
                                radius = size.width * 0.92f
                            ),
                            radius = size.width * 0.92f,
                            center = Offset(size.width * 0.02f, size.height * 0.40f)
                        )
                    } else {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color(0xFFEDF3FF), Color(0xFFF5F2FF), Color(0xFFF4F6FB))
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xB35C9CFF), Color(0x005C9CFF)),
                                center = Offset(size.width * 0.90f, size.height * 0.07f),
                                radius = size.width * 0.95f
                            ),
                            radius = size.width * 0.95f,
                            center = Offset(size.width * 0.90f, size.height * 0.07f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x998A6CFF), Color(0x008A6CFF)),
                                center = Offset(size.width * 0.0f, size.height * 0.42f),
                                radius = size.width * 0.95f
                            ),
                            radius = size.width * 0.95f,
                            center = Offset(size.width * 0.0f, size.height * 0.42f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x66FF9EC4), Color(0x00FF9EC4)),
                                center = Offset(size.width * 0.78f, size.height * 0.64f),
                                radius = size.width * 0.72f
                            ),
                            radius = size.width * 0.72f,
                            center = Offset(size.width * 0.78f, size.height * 0.64f)
                        )
                    }
                }
        )
    }

    @Composable
    private fun PhoneHeroCard(backdrop: LayerBackdrop) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val secondary = onSurface.copy(alpha = 0.68f)
        val shape = GlassShape(28.dp, smoothing = 0f)
        val stats = remember(history) { computeHeroStats(history) }
        val connected = statusLevel == StatusLevel.OK && connectedIphoneName.isNotBlank()
        val statusText = when {
            statusLevel != StatusLevel.OK -> heroLine1
            connected -> "正在同步通知"
            else -> "未连接"
        }
        val statusColor = when {
            statusLevel != StatusLevel.OK -> statusLevel.color()
            connected -> Color(0xFF34C759)
            else -> Color(0xFFFF453A)
        }
        val modelText = when {
            statusLevel != StatusLevel.OK -> heroLine2.ifEmpty { "模块未激活" }
            connected -> connectedIphoneName
            else -> "未检测到iPhone型号"
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = false
                )
                .clip(shape)
                .clickable { dialog = DialogState.Status }
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_iphone_xiaomi),
                        contentDescription = if (connected) connectedIphoneName else "iPhone",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(80.dp)
                            .height(94.dp)
                            .alpha(if (statusLevel == StatusLevel.OK) 1f else 0.45f)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(statusColor, CircleShape)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = statusText,
                                style = MiuixTheme.textStyles.headline2,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = modelText,
                            style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
                            color = onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    HeroStat("今日同步", stats.today, onSurface, secondary, Modifier.weight(1f))
                    HeroStat("记录应用", stats.apps, onSurface, secondary, Modifier.weight(1f))
                    HeroStat("已拦截", stats.blocked, onSurface, secondary, Modifier.weight(1f))
                }
            }
        }
    }

    @Composable
    private fun HeroCard(backdrop: LayerBackdrop, showStats: Boolean = true) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val secondary = onSurface.copy(alpha = 0.68f)
        val shape = GlassShape(28.dp, smoothing = 0f)
        val stats = remember(history) { computeHeroStats(history) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = false
                )
                .clip(shape)
                .clickable { dialog = DialogState.Status }
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_brand),
                        contentDescription = null,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .background(statusLevel.color(), CircleShape)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = heroLine1,
                                    style = MiuixTheme.textStyles.headline2,
                                    color = onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (heroLine2.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = heroLine2,
                                    style = MiuixTheme.textStyles.body2,
                                    color = secondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 16.dp),
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (heroLine3.isNotEmpty()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = heroLine3,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = secondary.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (heroLine4.isNotEmpty()) {
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = heroLine4,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = if (iphoneLevel == StatusLevel.ERROR) Color(0xFFFF453A) else secondary.copy(alpha = 0.82f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (heroLine5.isNotEmpty()) {
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = heroLine5,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = secondary.copy(alpha = 0.82f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                }
                if (showStats) {
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        HeroStat("今日同步", stats.today, onSurface, secondary, Modifier.weight(1f))
                        HeroStat("记录应用", stats.apps, onSurface, secondary, Modifier.weight(1f))
                        HeroStat("已拦截", stats.blocked, onSurface, secondary, Modifier.weight(1f))
                    }
                }
            }
        }
    }

    private enum class WatchFamily { SERIES, SE, ULTRA }

    private data class WatchModelInfo(
        val fullName: String,
        val family: WatchFamily,
        val familyLabel: String?,
        val sizeLabel: String?,
        val networkLabel: String?,
        val cellular: Boolean
    )

    private fun parseWatchModel(raw: String): WatchModelInfo {
        val name = raw.trim().ifEmpty { "Apple Watch" }
        val lower = name.lowercase()
        val family = when {
            lower.contains("ultra") -> WatchFamily.ULTRA
            Regex("(?i)\\bSE\\b").containsMatchIn(name) -> WatchFamily.SE
            else -> WatchFamily.SERIES
        }
        val seriesMatch = Regex("(?i)Series\\s*([0-9]+)").find(name)
        val ultraMatch = Regex("(?i)Ultra\\s*([0-9]+)").find(name)
        val familyLabel = when (family) {
            WatchFamily.ULTRA -> if (ultraMatch != null) "Ultra ${ultraMatch.groupValues[1]}" else "Ultra"
            WatchFamily.SE -> "SE"
            WatchFamily.SERIES -> if (seriesMatch != null) "Series ${seriesMatch.groupValues[1]}" else null
        }
        val sizeLabel = Regex("(?i)([0-9]{2})\\s*mm").find(name)?.let { "${it.groupValues[1]}mm" }
        val cellular = lower.contains("cellular") || name.contains("蜂窝")
        val hasNetwork = cellular || lower.contains("gps")
        val networkLabel = when {
            cellular -> "GPS+Cellular"
            hasNetwork -> "GPS"
            else -> null
        }
        return WatchModelInfo(name, family, familyLabel, sizeLabel, networkLabel, cellular)
    }

    @Composable
    private fun WatchHeroCard(backdrop: LayerBackdrop) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val secondary = onSurface.copy(alpha = 0.68f)
        val shape = GlassShape(28.dp, smoothing = 0f)
        val rawName = watchDisplayName.trim().ifEmpty { "Apple Watch" }
        val info = remember(rawName) { parseWatchModel(rawName) }
        val specific = rawName != "Apple Watch"
        val statusText = when {
            !watchFeatureEnabled -> "Apple Watch功能已关闭"
            watchConnected -> "正在同步通知"
            else -> "未连接"
        }
        val statusColor = when {
            !watchFeatureEnabled -> secondary
            watchConnected -> Color(0xFF34C759)
            else -> Color(0xFFFF453A)
        }
        val details = listOfNotNull(info.familyLabel, info.sizeLabel, info.networkLabel)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = false
                )
                .clip(shape)
                .clickable { dialog = DialogState.Status }
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val watchArtRes = when (info.family) {
                    WatchFamily.ULTRA -> R.drawable.watch_ultra_xiaomi
                    WatchFamily.SE -> R.drawable.watch_se_xiaomi
                    else -> R.drawable.watch_series_xiaomi
                }
                Image(
                    painter = painterResource(watchArtRes),
                    contentDescription = if (specific) rawName else "Apple Watch",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(112.dp)
                        .height(132.dp)
                        .alpha(if (watchFeatureEnabled) 1f else 0.45f)
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(statusColor, CircleShape)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = statusText,
                            style = MiuixTheme.textStyles.headline2,
                            color = onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (specific) rawName else if (watchFeatureEnabled) "未检测到Apple Watch型号" else "Apple Watch",
                        style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
                        color = onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (details.isEmpty() && watchFeatureEnabled) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "连接后将自动读取型号与尺寸",
                            style = MiuixTheme.textStyles.footnote1,
                            color = secondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun HeroStat(
        label: String,
        value: Int,
        valueColor: Color,
        labelColor: Color,
        modifier: Modifier = Modifier
    ) {
        Column(modifier = modifier) {
            Text(
                text = value.toString(),
                style = MiuixTheme.textStyles.title1,
                color = valueColor,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                color = labelColor,
                maxLines = 1
            )
        }
    }

    private fun StatusLevel.color(): Color = when (this) {
        StatusLevel.OK -> Color(0xFF34C759)
        StatusLevel.WARN -> Color(0xFFFFB020)
        StatusLevel.ERROR -> Color(0xFFFF453A)
    }

    private fun computeHeroStats(items: List<HistoryItem>): HeroStats {
        val todayStart = startOfToday()
        var today = 0
        var blocked = 0
        val apps = HashSet<String>()
        for (item in items) {
            apps.add(item.appId)
            if (item.time >= todayStart && item.status == BridgeContract.STATUS_SYNCED) today++
            if (item.status == BridgeContract.STATUS_BLOCKED) blocked++
        }
        return HeroStats(today, apps.size, blocked)
    }

    private fun startOfToday(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    // ------------------------------------------------------------- lazy tabs

    private fun LazyListScope.settingsTabContent(backdrop: LayerBackdrop) {
        item(key = "settings_overview") {
            SettingsOverviewContent(
                backdrop = backdrop,
                scrollableInPreview = false,
                flipAutoInner = flipAutoInner,
                onFlipAutoInnerChange = { checked ->
                    flipAutoInner = checked
                    saveConfig()
                    toast(
                        if (checked) "已开启：折叠时自动切换内屏桌面（请在LSPosed中勾选妙享桌面作用域）"
                        else "已关闭折叠自动切换内屏桌面"
                    )
                },
                tabletSpoof = tabletSpoof,
                onTabletSpoofChange = { checked ->
                    tabletSpoof = checked
                    saveConfig()
                    toast(
                        if (checked) "已开启平板解锁互联，重启设备后生效"
                        else "已关闭平板解锁互联，重启设备后生效"
                    )
                },
                debugRepush = debugRepush,
                onDebugRepushChange = { checked ->
                    debugRepush = checked
                    saveConfig()
                    toast(
                        if (checked) "已开启调试模式：服务重启后将重推全部通知"
                        else "已关闭调试模式：重启后不再重推旧通知"
                    )
                },
                showDebugModeSwitch = debugSwitchVisible,
                versionLabel = versionLabel(),
                updateChecking = updateChecking,
                onCheckUpdate = { checkForUpdate() },
                diagnosticExporting = diagnosticExporting,
                onExportDiagnostics = { shareDiagnosticLogs() },
                onOpenGithub = { openExternalUrl(GITHUB_REPO_URL) },
                updateSourceLabel = when (updateSource) {
                    1 -> "镜像仓库"
                    2 -> "国内镜像"
                    else -> "GitHub 主站"
                },
                onOpenUpdateSource = { settingsSubPage = SettingsSubPage.UPDATE_SOURCE },
                onOpenNotifications = { settingsSubPage = SettingsSubPage.NOTIFICATIONS },
                onOpenConnectivity = { settingsSubPage = SettingsSubPage.CONNECTIVITY },
                onOpenCall = { settingsSubPage = SettingsSubPage.CALL },
                onOpenSms = { settingsSubPage = SettingsSubPage.SMS },
                onOpenInterface = { settingsSubPage = SettingsSubPage.INTERFACE },
                onOpenIcons = { settingsSubPage = SettingsSubPage.ICONS },
                showCoolapk = COOLAPK_PROFILE_URL.isNotEmpty(),
                onOpenCoolapk = { openExternalUrl(COOLAPK_PROFILE_URL) },
                onOpenQqGroup = { openQqGroup(QQ_GROUP_NUMBER) }
            )
        }
    }

    private fun LazyListScope.watchTabContent(backdrop: LayerBackdrop) {
        val context = this@MainActivity
        val rootHint: () -> Unit = { toast("需要Root权限") }
        val watchOffHint: () -> Unit = { toast("请先开启Apple Watch功能") }
        val watchGuardInteractive = watchFeatureEnabled && hasRoot
        val watchGuardHint: (() -> Unit)? = when {
            !watchFeatureEnabled -> watchOffHint
            !hasRoot -> rootHint
            else -> null
        }
        item(key = "card_watch_master") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "Apple Watch功能",
                    summary = null,
                    checked = watchFeatureEnabled,
                    onCheckedChange = { checked ->
                        watchFeatureEnabled = checked
                        LinkGuard.setWatchFeatureEnabled(context, checked)
                        LinkGuard.syncAsync(context)
                        StatusNotificationService.requestRefresh(context)
                        updateStatus()
                        if (checked) {
                            mainHandler.removeCallbacks(watchPollRunnable)
                            mainHandler.post(watchPollRunnable)
                        }
                        toast(
                            if (checked) "已开启Apple Watch功能"
                            else "已关闭Apple Watch功能"
                        )
                    }
                )
            }
        }
        item(key = "card_watch_guard") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingSwitchRow(
                        title = "Apple Watch连接守护",
                        summary = "检测Apple Watch断连并自动尝试恢复",
                        checked = guardWatch,
                        enabled = watchGuardInteractive,
                        onDisabledClick = watchGuardHint,
                        onCheckedChange = { checked ->
                            guardWatch = checked
                            LinkGuard.setBoolean(context, LinkGuard.KEY_WATCH, checked)
                            LinkGuard.syncAsync(context)
                            toast(
                                if (checked) "已开启Apple Watch连接守护"
                                else "已关闭Apple Watch连接守护"
                            )
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "Apple Watch连接状态改变通知",
                        summary = null,
                        value = notifyModeLabel(guardNotifyModeWatch),
                        enabled = watchGuardInteractive,
                        onDisabledClick = watchGuardHint,
                        onClick = {
                            settingsSubPageReturn = null
                            settingsSubPage = SettingsSubPage.GUARD_NOTIFY_WATCH
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "检测间隔",
                        summary = null,
                        value = guardIntervalLabel(guardIntervalWatch),
                        enabled = watchGuardInteractive,
                        onDisabledClick = watchGuardHint,
                        onClick = {
                            settingsSubPageReturn = null
                            settingsSubPage = SettingsSubPage.GUARD_INTERVAL_WATCH
                        }
                    )
                }
            }
        }
        item(key = "title_watch_misc") { SectionHeader("手表通知与设备") }
        item(key = "card_watch_misc") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (watchFeatureEnabled) 1f else 0.45f)
                            .clickable {
                                if (watchFeatureEnabled) {
                                    LinkGuard.sendTestNotification(context, "Apple Watch")
                                    toast("已发送Apple Watch测试通知，请留意通知栏")
                                } else {
                                    watchOffHint()
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "测试Apple Watch通知",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "验证Apple Watch连接状态改变通知能否正常送达",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip("测试")
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "Apple Watch设备名称",
                        summary = "修改连接状态常驻通知显示的Apple Watch名称；留空跟随型号",
                        value = if (statusNotifNameWatch.isEmpty()) "跟随设备名称" else statusNotifNameWatch,
                        enabled = watchFeatureEnabled,
                        onDisabledClick = if (!watchFeatureEnabled) watchOffHint else null,
                        onClick = {
                            statusEditDraft = statusNotifNameWatch
                            dialog = DialogState.StatusWatchName
                        }
                    )
                }
            }
        }
    }

    private fun LazyListScope.appsTabContent(backdrop: LayerBackdrop) {
        item(key = "title_apps") {
            SectionHeaderWithAction("按应用控制同步", "刷新") {
                loadData()
                toast("已刷新")
            }
        }
        val stats = buildAppStats(history)
        item(key = "card_apps") {
            val tick = iconTick
            val themeRegion = appStoreRegion
            val packCount = customPackCount
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    stats.forEachIndexed { index, stat ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = 66.dp))
                        }
                        val enabled = !disabledApps.contains(stat.appId)
                        val label = remember(stat.appId, tick) {
                            if (stat.appId == XIAOMI_HYPER_CONNECT_APP_ID) "小米互联服务"
                            else resolveAppLabel(stat.appId)
                        }
                        val icon = remember(stat.appId, tick, themeRegion, packCount) {
                            resolveAppIcon(stat.appId)
                        }
                        val sub = if (enabled) {
                            "已同步 ${stat.synced} 条" + if (stat.blocked > 0) " · 已拦截 ${stat.blocked} 条" else ""
                        } else {
                            "已暂停同步 · 已拦截 ${stat.blocked} 条"
                        }
                        AppSwitchRow(
                            icon = icon,
                            label = label,
                            subtitle = sub,
                            checked = enabled,
                            onCheckedChange = { checked ->
                                val next = disabledApps.toMutableSet()
                                if (checked) next.remove(stat.appId) else next.add(stat.appId)
                                disabledApps = next
                                saveConfig()
                                toast(
                                    if (checked) "已开启「$label」的通知同步"
                                    else "已关闭「$label」的通知同步"
                                )
                            }
                        )
                    }
                }
            }
        }
        item(key = "apps_footnote") {
            Text(
                text = "关闭开关后，该应用后续来自iPhone的通知不会显示在小米通知栏，历史记录仍会保留并标记为「已拦截」",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        item(key = "footer_apps") { FooterNote() }
    }

    private fun LazyListScope.historyTabContent(backdrop: LayerBackdrop) {
        item(key = "history_header") {
            SectionHeaderWithAction("iPhone通知记录", "清空记录") {
                dialog = DialogState.ClearHistory
            }
        }
        item(key = "history_filters") { HistoryFilterCard(backdrop) }
        val now = System.currentTimeMillis()
        val cutoff = when {
            historyRangeMinutes == 0 -> Long.MIN_VALUE
            historyRangeMinutes < 0 -> startOfToday()
            else -> now - historyRangeMinutes * 60_000L
        }
        val query = historyAppQuery.trim()
        val filtered = history.filter { item ->
            val inRange = item.time >= cutoff
            val matchesApp = query.isEmpty() ||
                resolveAppLabel(item.appId).contains(query, ignoreCase = true)
            inRange && matchesApp
        }
        val shown = filtered.take(100)
        if (shown.isEmpty()) {
            item(key = "history_empty") {
                GlassCardBox(backdrop) {
                    EmptyHint(
                        if (history.isEmpty()) "暂时没有通知记录\n收到iPhone通知后会自动记录在这里，最多保留最近 300 条"
                        else "没有符合筛选条件的记录\n可以调整时间范围或应用名称"
                    )
                }
            }
        } else {
            item(key = "history_card") {
                val tick = iconTick
                val themeRegion = appStoreRegion
                val packCount = customPackCount
                GlassCardBox(backdrop) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        shown.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(modifier = Modifier.padding(start = 68.dp))
                            }
                            val label = remember(item.appId, tick) { resolveAppLabel(item.appId) }
                            val icon = remember(item.appId, tick, themeRegion, packCount) {
                                resolveAppIcon(item.appId)
                            }
                            HistoryRow(item = item, label = label, icon = icon)
                        }
                    }
                }
            }
        }
    }

    private fun historyRangeLabel(minutes: Int): String = when {
        minutes == 0 -> "全部时间"
        minutes == -1 -> "今天"
        minutes > 0 && minutes % 1440 == 0 -> "近 ${minutes / 1440} 天"
        minutes > 0 && minutes % 60 == 0 -> "近 ${minutes / 60} 小时"
        minutes > 0 -> "近${minutes}分钟"
        else -> "全部时间"
    }

    @Composable
    private fun HistoryFilterCard(backdrop: LayerBackdrop) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        val accent = chipAccent()
        GlassCardBox(backdrop) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(onSurface.copy(alpha = 0.06f))
                        .clickable { dialog = DialogState.HistoryTime }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = historyRangeLabel(historyRangeMinutes),
                        style = MiuixTheme.textStyles.footnote1,
                        color = onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    ChevronDownGlyph(color = onSurface.copy(alpha = 0.45f))
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(onSurface.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = historyAppQuery,
                        onValueChange = { historyAppQuery = it },
                        singleLine = true,
                        textStyle = MiuixTheme.textStyles.footnote1.copy(color = onSurface),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (historyAppQuery.isEmpty()) {
                                    Text(
                                        text = "按应用名称筛选",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = onSurface.copy(alpha = 0.42f),
                                        maxLines = 1
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                    if (historyAppQuery.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .clickable { historyAppQuery = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "×",
                                style = MiuixTheme.textStyles.footnote1,
                                color = onSurface.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ChevronDownGlyph(color: Color) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.36f)
                lineTo(size.width * 0.5f, size.height * 0.66f)
                lineTo(size.width * 0.8f, size.height * 0.36f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    private fun buildAppStats(items: List<HistoryItem>): List<AppStat> {
        val map = LinkedHashMap<String, AppStat>()
        map[XIAOMI_HYPER_CONNECT_APP_ID] = AppStat(XIAOMI_HYPER_CONNECT_APP_ID, 0L, 0, 0)
        for (item in items) {
            val stat = map.getOrPut(item.appId) { AppStat(item.appId, item.time, 0, 0) }
            stat.lastTime = maxOf(stat.lastTime, item.time)
            if (item.status == BridgeContract.STATUS_SYNCED) stat.synced++ else stat.blocked++
        }
        return map.values.toList()
    }

    // ---------------------------------------------------------- rows & cards

    @Composable
    private fun SectionHeader(text: String) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
            modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 1.dp)
        )
    }

    @Composable
    private fun SectionHeaderWithAction(
        text: String,
        actionText: String,
        actionEnabled: Boolean = true,
        onAction: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                modifier = Modifier.weight(1f)
            )
            PillAction(text = actionText, onClick = onAction, enabled = actionEnabled)
        }
    }

    @Composable
    private fun chipAccent(): Color = if (MiuixTheme.colorScheme.background.luminance() < 0.5f) {
        Color(0xFF7EA9FF)
    } else {
        Color(0xFF3482FF)
    }

    @Composable
    private fun PillAction(text: String, onClick: () -> Unit, enabled: Boolean = true) {
        val accent = chipAccent()
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = if (enabled) 0.12f else 0.06f))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = accent.copy(alpha = if (enabled) 1f else 0.45f),
                maxLines = 1
            )
        }
    }

    @Composable
    private fun NotificationSettingsPage(backdrop: LayerBackdrop) {
        NotificationSettingsContent(
            backdrop = backdrop,
            dedupEnabled = dedupEnabled,
            historyRetentionForever = historyRetentionForever,
            historyRetentionDays = historyRetentionDays,
            fromName = fromName,
            watchFeatureEnabled = watchFeatureEnabled,
            statusNotifEnabled = statusNotifEnabled,
            statusNotifTitle = statusNotifTitle,
            statusNotifNameIphone = statusNotifNameIphone,
            onDedupChange = { checked ->
                dedupEnabled = checked
                saveConfig()
                toast(if (checked) "已开启通知去重" else "已关闭通知去重")
            },
            onHistoryRetentionClick = {
                retentionDraft = historyRetentionDays.toString()
                retentionForeverDraft = historyRetentionForever
                dialog = DialogState.HistoryRetention
            },
            onFromNameClick = {
                fromNameDraft = fromName
                dialog = DialogState.FromName
            },
            onSendTestNotification = { sendTestNotification() },
            onStatusNotifChange = { checked -> setStatusNotification(checked) },
            onStatusTitleClick = {
                statusEditDraft = statusNotifTitle
                dialog = DialogState.StatusTitle
            },
            onStatusIphoneNameClick = {
                statusEditDraft = statusNotifNameIphone
                dialog = DialogState.StatusIphoneName
            }
        )
    }


    @Composable
    private fun ConnectivitySettingsPage(backdrop: LayerBackdrop) {
        val context = this@MainActivity
        ConnectivitySettingsContent(
            backdrop = backdrop,
            keepAliveLabel = keepAliveLabel(keepAliveMode),
            guardEnabled = guardEnabled,
            guardRestart = guardRestart,
            guardBtToggle = guardBtToggle,
            guardPauseCall = guardPauseCall,
            notifyModeLabel = notifyModeLabel(guardNotifyModeIphone),
            intervalLabel = guardIntervalLabel(guardIntervalIphone),
            hasRoot = hasRoot,
            onKeepAliveClick = {
                settingsSubPageReturn = SettingsSubPage.CONNECTIVITY
                settingsSubPage = SettingsSubPage.KEEP_ALIVE
            },
            onGuardEnabledChange = { checked ->
                guardEnabled = checked
                LinkGuard.setBoolean(context, LinkGuard.KEY_ENABLED, checked)
                LinkGuard.syncAsync(context)
                toast(
                    if (checked) "已开启连接守护，恢复脚本已启动"
                    else "已关闭连接守护"
                )
            },
            onGuardRestartChange = { checked ->
                guardRestart = checked
                LinkGuard.setBoolean(context, LinkGuard.KEY_RESTART, checked)
                LinkGuard.syncAsync(context)
            },
            onGuardBtToggleChange = { checked ->
                guardBtToggle = checked
                LinkGuard.setBoolean(context, LinkGuard.KEY_BT_TOGGLE, checked)
                LinkGuard.syncAsync(context)
            },
            onGuardPauseCallChange = { checked ->
                guardPauseCall = checked
                LinkGuard.setBoolean(context, LinkGuard.KEY_PAUSE_CALL, checked)
                LinkGuard.syncAsync(context)
            },
            onNotifyModeClick = {
                settingsSubPageReturn = SettingsSubPage.CONNECTIVITY
                settingsSubPage = SettingsSubPage.GUARD_NOTIFY_IPHONE
            },
            onIntervalClick = {
                settingsSubPageReturn = SettingsSubPage.CONNECTIVITY
                settingsSubPage = SettingsSubPage.GUARD_INTERVAL_IPHONE
            },
            onSendTestNotification = {
                LinkGuard.sendTestNotification(context, "iPhone")
                toast("已发送iPhone测试通知，请留意通知栏")
            },
            onRootHint = { toast("需要Root权限") }
        )
    }


    @Composable
    private fun CallSettingsPage(backdrop: LayerBackdrop) {
        val context = this@MainActivity
        CallSettingsContent(
            backdrop = backdrop,
            iphoneCallRecord = iphoneCallRecord,
            dialerIphoneSelector = dialerIphoneSelector,
            defaultDialRoute = dialRouteLabel(defaultDialRoute),
            hasRoot = hasRoot,
            onDialerIphoneSelectorChange = { checked ->
                dialerIphoneSelector = checked
                saveConfig()
                toast(
                    if (checked) "已开启电话应用左上角选择iPhone"
                    else "已关闭电话应用左上角选择iPhone"
                )
            },
            onIphoneCallRecordChange = { checked ->
                iphoneCallRecord = checked
                LinkGuard.setCallRecordEnabled(context, checked)
                LinkGuard.syncCallRecorderAsync(context)
                toast(
                    if (checked) "已开启iPhone通话自动录音"
                    else "已关闭iPhone通话自动录音"
                )
            },
            onDefaultDialRouteClick = {
                settingsSubPageReturn = SettingsSubPage.CALL
                settingsSubPage = SettingsSubPage.DEFAULT_DIAL_ROUTE
            },
            onRootHint = { toast("需要Root权限") }
        )
    }

    @Composable
    private fun SmsSettingsPage(backdrop: LayerBackdrop) {
        val context = this@MainActivity
        SmsSettingsContent(
            backdrop = backdrop,
            smsSync = smsSync,
            hasRoot = hasRoot,
            onSmsSyncChange = { checked ->
                smsSync = checked
                saveConfig()
                toast(
                    if (checked) "已开启iPhone短信同步"
                    else "已关闭iPhone短信同步"
                )
            },
            onSendTestSms = { sendTestSmsNotification() },
            onRootHint = { toast("需要Root权限") }
        )
    }


    @Composable
    private fun InterfaceSettingsPage(backdrop: LayerBackdrop) {
        InterfaceSettingsContent(
            backdrop = backdrop,
            themeLabel = themeLabel(themeMode),
            dockShowLabels = dockShowLabels,
            lockPortrait = lockPortrait,
            bgModeLabel = bgModeLabel(bgMode),
            onThemeClick = {
                settingsSubPageReturn = SettingsSubPage.INTERFACE
                settingsSubPage = SettingsSubPage.THEME
            },
            onDockShowLabelsChange = { checked ->
                dockShowLabels = checked
                prefs().edit().putBoolean(KEY_DOCK_LABELS, checked).apply()
            },
            onLockPortraitChange = { checked ->
                lockPortrait = checked
                prefs().edit().putBoolean(KEY_LOCK_PORTRAIT, checked).apply()
                applyOrientation()
                toast(if (checked) "已锁定竖屏" else "已允许自动旋转")
            },
            onBackgroundClick = {
                settingsSubPageReturn = SettingsSubPage.INTERFACE
                settingsSubPage = SettingsSubPage.BACKGROUND
            }
        )
    }

    @Composable
    private fun IconSettingsPage(backdrop: LayerBackdrop) {
        IconSettingsContent(
            backdrop = backdrop,
            autoIconEnabled = autoIconEnabled,
            regionLabel = regionName(appStoreRegion),
            regionCountLabel = "${appStoreRegions.size} 个地区",
            pullingIcons = pullingIcons,
            pullProgress = pullProgress,
            pullTotal = pullTotal,
            importingPack = importingPack,
            customPackCount = customPackCount,
            onAutoIconChange = { checked ->
                autoIconEnabled = checked
                saveConfig()
                toast(
                    if (checked) "已开启自动拉取图标（按地区优先级依次尝试）"
                    else "已关闭自动拉取图标"
                )
                if (checked) autoFetchIconsIfNeeded()
            },
            onRegionClick = {
                settingsSubPageReturn = SettingsSubPage.ICONS
                settingsSubPage = SettingsSubPage.REGION
            },
            onPullIcons = { startPullIcons() },
            onImportIcons = { openIconPackPicker() },
            onClearCustomPack = { dialog = DialogState.ClearCustomPack }
        )
    }

    @Composable
    private fun SettingsSubPageContent(subPage: SettingsSubPage, backdrop: LayerBackdrop) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        val accent = chipAccent()
        val context = this@MainActivity
        when (subPage) {
            SettingsSubPage.NOTIFICATIONS -> {
                NotificationSettingsPage(backdrop)
                return
            }
            SettingsSubPage.CONNECTIVITY -> {
                ConnectivitySettingsPage(backdrop)
                return
            }
            SettingsSubPage.CALL -> {
                CallSettingsPage(backdrop)
                return
            }
            SettingsSubPage.SMS -> {
                SmsSettingsPage(backdrop)
                return
            }
            SettingsSubPage.INTERFACE -> {
                InterfaceSettingsPage(backdrop)
                return
            }
            SettingsSubPage.ICONS -> {
                IconSettingsPage(backdrop)
                return
            }
            else -> Unit
        }

        val options: List<SettingsOption> = when (subPage) {
            SettingsSubPage.NOTIFICATIONS, SettingsSubPage.CONNECTIVITY,
            SettingsSubPage.CALL, SettingsSubPage.SMS,
            SettingsSubPage.INTERFACE, SettingsSubPage.ICONS,
            SettingsSubPage.REGION, SettingsSubPage.REGION_PICKER -> emptyList()
            SettingsSubPage.DEFAULT_DIAL_ROUTE -> buildList {
                val saveRouteChoice: (String, String) -> Unit = { route, label ->
                    defaultDialRoute = route
                    saveConfig()
                    toast("默认拨号线路：$label")
                }
                add(
                    SettingsOption(
                        title = "自动（优先 iPhone）",
                        summary = "iPhone连接时经iPhone拨出，未连接时自动使用本机SIM卡",
                        selected = defaultDialRoute == BridgeContract.DIAL_ROUTE_AUTO,
                        onClick = { saveRouteChoice(BridgeContract.DIAL_ROUTE_AUTO, "自动（优先 iPhone）") }
                    )
                )
                add(
                    SettingsOption(
                        title = "始终iPhone",
                        summary = "始终经 iPhone 拨出；iPhone未连接时拨号会提示",
                        selected = defaultDialRoute == BridgeContract.DIAL_ROUTE_IPHONE,
                        onClick = { saveRouteChoice(BridgeContract.DIAL_ROUTE_IPHONE, "始终iPhone") }
                    )
                )
                if (dialSimOptions.isEmpty()) {
                    add(
                        SettingsOption(
                            title = "本机SIM卡",
                            summary = "使用本机 SIM 卡拨出；双卡时使用系统默认 SIM 卡",
                            selected = defaultDialRoute == BridgeContract.DIAL_ROUTE_SIM_AUTO,
                            onClick = { saveRouteChoice(BridgeContract.DIAL_ROUTE_SIM_AUTO, "本机SIM卡") }
                        )
                    )
                } else {
                    for ((slot, name) in dialSimOptions) {
                        val title = if (name.isNotEmpty()) "SIM 卡 ${slot + 1}・$name" else "SIM 卡 ${slot + 1}"
                        add(
                            SettingsOption(
                                title = title,
                                summary = "使用该 SIM 卡拨出",
                                selected = defaultDialRoute == "${BridgeContract.DIAL_ROUTE_SIM_PREFIX}$slot",
                                onClick = { saveRouteChoice("${BridgeContract.DIAL_ROUTE_SIM_PREFIX}$slot", title) }
                            )
                        )
                    }
                }
            }
            SettingsSubPage.THEME -> {
                val current = THEME_VALUES.indexOf(themeMode).coerceAtLeast(0)
                THEME_VALUES.indices.map { index ->
                    SettingsOption(
                        title = THEME_NAMES[index],
                        summary = null,
                        selected = index == current,
                        onClick = {
                            val chosen = THEME_VALUES[index]
                            prefs().edit().putString(KEY_THEME, chosen).apply()
                            themeMode = chosen
                            toast("已切换：${THEME_NAMES[index]}")
                        }
                    )
                }
            }
            SettingsSubPage.KEEP_ALIVE -> {
                val currentIndex = when (keepAliveMode) {
                    RootKeepAlive.MODE_ROOT -> 1
                    RootKeepAlive.MODE_MANUAL -> 2
                    else -> 0
                }
                val titles = arrayOf("关闭", "自动保活（Root 模式）", "手动设置")
                val summaries: Array<String?> = arrayOf(
                    "不使用额外的保活方式",
                    null,
                    "按引导在系统设置里逐项开启"
                )
                titles.indices.map { index ->
                    SettingsOption(
                        title = titles[index],
                        summary = summaries[index],
                        selected = index == currentIndex,
                        enabled = index != 1 || hasRoot,
                        onDisabledClick = if (index == 1 && !hasRoot) {
                            { toast("需要Root权限") }
                        } else {
                            null
                        },
                        onClick = {
                            val mode = when (index) {
                                1 -> RootKeepAlive.MODE_ROOT
                                2 -> RootKeepAlive.MODE_MANUAL
                                else -> RootKeepAlive.MODE_OFF
                            }
                            selectKeepAliveMode(mode)
                        }
                    )
                }
            }
            SettingsSubPage.GUARD_NOTIFY_IPHONE -> {
                val labels = arrayOf("不通知", "断开时通知", "恢复时通知", "断开和恢复时都通知")
                labels.indices.map { mode ->
                    SettingsOption(
                        title = labels[mode],
                        summary = null,
                        selected = guardNotifyModeIphone == mode,
                        onClick = {
                            guardNotifyModeIphone = mode
                            LinkGuard.setNotifyModeIphone(context, mode)
                            LinkGuard.syncAsync(context)
                            toast("iPhone 连接状态改变通知：${labels[mode]}")
                        }
                    )
                }
            }
            SettingsSubPage.GUARD_NOTIFY_WATCH -> {
                val labels = arrayOf("不通知", "断开时通知", "恢复时通知", "断开和恢复时都通知")
                labels.indices.map { mode ->
                    SettingsOption(
                        title = labels[mode],
                        summary = null,
                        selected = guardNotifyModeWatch == mode,
                        onClick = {
                            guardNotifyModeWatch = mode
                            LinkGuard.setNotifyModeWatch(context, mode)
                            LinkGuard.syncAsync(context)
                            toast("Apple Watch连接状态改变通知：${labels[mode]}")
                        }
                    )
                }
            }
            SettingsSubPage.GUARD_INTERVAL_IPHONE, SettingsSubPage.GUARD_INTERVAL_WATCH -> {
                val isIphone = subPage == SettingsSubPage.GUARD_INTERVAL_IPHONE
                val currentInterval = if (isIphone) guardIntervalIphone else guardIntervalWatch
                listOf(0, 1, 2, 5).map { minutes ->
                    SettingsOption(
                        title = if (minutes == 0) "实时监测" else "${minutes} 分钟",
                        summary = if (minutes == 0) "每 10 秒检测一次，需要后台持续运行，会明显增加耗电" else null,
                        selected = currentInterval == minutes,
                        onClick = {
                            if (isIphone) {
                                guardIntervalIphone = minutes
                                LinkGuard.setIntervalIphone(context, minutes)
                            } else {
                                guardIntervalWatch = minutes
                                LinkGuard.setIntervalWatch(context, minutes)
                            }
                            LinkGuard.syncAsync(context)
                            val who = if (isIphone) "iPhone" else "Apple Watch"
                            toast(
                                if (minutes == 0) "${who}检测间隔：实时监测（会明显增加耗电）"
                                else "${who}检测间隔：${minutes}分钟"
                            )
                        }
                    )
                }
            }
            SettingsSubPage.UPDATE_SOURCE -> listOf(
                SettingsOption(
                    title = "GitHub 主站",
                    summary = "直接从 GitHub 原仓库获取最新版本",
                    selected = updateSource == UpdateChecker.SOURCE_MAIN,
                    onClick = {
                        updateSource = UpdateChecker.SOURCE_MAIN
                        prefs().edit().putInt(KEY_UPDATE_SOURCE, updateSource).apply()
                        toast("检查更新来源：GitHub 主站")
                    }
                ),
                SettingsOption(
                    title = "镜像仓库",
                    summary = "从 LSPosed 镜像仓库获取最新版本",
                    selected = updateSource == UpdateChecker.SOURCE_LSP,
                    onClick = {
                        updateSource = UpdateChecker.SOURCE_LSP
                        prefs().edit().putInt(KEY_UPDATE_SOURCE, updateSource).apply()
                        toast("检查更新来源：镜像仓库")
                    }
                ),
                SettingsOption(
                    title = "国内镜像",
                    summary = "通过 gh-proxy 加速访问 GitHub",
                    selected = updateSource == UpdateChecker.SOURCE_CN,
                    onClick = {
                        updateSource = UpdateChecker.SOURCE_CN
                        prefs().edit().putInt(KEY_UPDATE_SOURCE, updateSource).apply()
                        toast("检查更新来源：国内镜像")
                    }
                )
            )
            SettingsSubPage.BACKGROUND -> listOf(
                SettingsOption(
                    title = "默认",
                    summary = "使用模块默认的渐变光晕背景",
                    selected = bgMode == BG_DEFAULT,
                    onClick = {
                        bgMode = BG_DEFAULT
                        prefs().edit().putString(KEY_BG_MODE, BG_DEFAULT).apply()
                        toast("已切换背景：默认")
                    }
                ),
                SettingsOption(
                    title = "纯白/纯黑",
                    summary = "浅色模式为纯白，深色模式为纯黑",
                    selected = bgMode == BG_SOLID,
                    onClick = {
                        bgMode = BG_SOLID
                        prefs().edit().putString(KEY_BG_MODE, BG_SOLID).apply()
                        toast("已切换背景：纯白/纯黑")
                    }
                ),
                SettingsOption(
                    title = "自定义图片",
                    summary = if (bgMode == BG_IMAGE) "当前使用自定义图片，点击可更换" else "从相册选择一张图片作为 APP 背景",
                    selected = bgMode == BG_IMAGE,
                    onClick = { bgImageLauncher.launch("image/*") }
                )
            )
        }

        SettingsOptionsContent(backdrop = backdrop, options = options)
    }

    @Composable
    private fun ChevronLeftGlyph(color: Color) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.64f, size.height * 0.2f)
                lineTo(size.width * 0.32f, size.height * 0.5f)
                lineTo(size.width * 0.64f, size.height * 0.8f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    @Composable
    private fun CheckGlyph(color: Color) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.16f, size.height * 0.52f)
                lineTo(size.width * 0.42f, size.height * 0.76f)
                lineTo(size.width * 0.84f, size.height * 0.26f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    @Composable
    private fun AppSwitchRow(
        icon: Bitmap,
        label: String,
        subtitle: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }

    @Composable
    private fun HistoryRow(item: HistoryItem, label: String, icon: Bitmap) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(40.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (item.status == BridgeContract.STATUS_BLOCKED) {
                        Spacer(Modifier.width(6.dp))
                        BlockedBadge()
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatTime(item.time),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.48f),
                        maxLines = 1
                    )
                }
                if (item.title.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.title,
                        style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.SemiBold),
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.message.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.message,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    @Composable
    private fun BlockedBadge() {
        val errorColor = Color(0xFFFF453A)
        Box(
            modifier = Modifier
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                .background(errorColor.copy(alpha = 0.12f))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = "已拦截",
                style = MiuixTheme.textStyles.footnote2,
                color = errorColor,
                maxLines = 1
            )
        }
    }

    @Composable
    private fun EmptyHint(text: String) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp)
        )
    }

    private fun formatTime(time: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance()
        target.timeInMillis = time
        val pattern = when {
            now.get(Calendar.YEAR) != target.get(Calendar.YEAR) -> "yyyy年M月d日HH:mm"
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> "HH:mm"
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "'昨天' HH:mm"
            else -> "M月d日HH:mm"
        }
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
    }

    // ------------------------------------------------------------- dialogs

    @Composable
    private fun AppDialogHost(backdrop: LayerBackdrop) {
        val current = dialog ?: return
        when (current) {
            DialogState.ManualKeepAlive -> GlassDialog(
                title = "手动设置后台保活",
                summary = "请按下方步骤在系统设置里手动允许后台运行：\n\n"
                        + "1. 打开「小米互联服务」的应用信息 → 省电策略 / 电池 → 设为「无限制」，自启动设为允许\n"
                        + "2. 打开「MiLink Bridge」的应用信息，同样设为「无限制」并允许自启动\n"
                        + "3. 电池优化里把这两个应用设为「不优化」\n"
                        + "4. 在最近任务里锁定两个应用，避免被一键清理\n\n"
                        + "不同系统版本的菜单名称可能略有差异，可点击下方按钮直接打开对应应用信息页",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            dialog = null
                            openAppDetails(packageName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text("本应用设置")
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            dialog = null
                            openAppDetails("com.milink.service")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("互联服务设置")
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        text = "关闭",
                        onClick = { dialog = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            DialogState.Status -> GlassDialog(
                title = "运行状态",
                summary = statusDetailFull.ifEmpty { "正在检测状态…" },
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            dialog = null
                            loadData()
                            toast("已重新检测状态")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text("重新检测")
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        text = "知道了",
                        onClick = { dialog = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            DialogState.ClearCustomPack -> GlassDialog(
                title = "清除自定义图标包",
                summary = "将删除已导入的 ${customPackCount} 个自定义图标，恢复使用已安装应用图标、缓存与在线图标",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                DialogButtons(
                    confirmText = "清除",
                    onConfirm = {
                        dialog = null
                        clearCustomPack()
                    }
                )
            }
            DialogState.ClearHistory -> GlassDialog(
                title = "清空通知历史？",
                summary = "将删除全部已记录的iPhone通知，应用开关不受影响",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                DialogButtons(
                    confirmText = "清空",
                    onConfirm = {
                        dialog = null
                        try {
                            contentResolver.delete(BridgeContract.URI_HISTORY, null, null)
                            loadData()
                        } catch (_: Throwable) {
                        }
                    }
                )
            }
            DialogState.HistoryTime -> GlassDialog(
                title = "筛选时间范围",
                summary = "只显示所选时间范围内收到的通知记录，最长可筛选近 15 天",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                val accent = chipAccent()
                val onSurface = MiuixTheme.colorScheme.onSurface
                val presets = listOf(
                    0 to "全部时间",
                    -1 to "今天",
                    3 * 1440 to "近 3 天",
                    7 * 1440 to "近 7 天",
                    15 * 1440 to "近 15 天"
                )
                val isCustom = historyRangeMinutes > 0 &&
                    presets.none { it.first == historyRangeMinutes }
                Column(modifier = Modifier.fillMaxWidth()) {
                    presets.forEach { (minutes, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    historyRangeMinutes = minutes
                                    dialog = null
                                }
                                .padding(horizontal = 8.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MiuixTheme.textStyles.body1,
                                color = onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (historyRangeMinutes == minutes) {
                                CheckGlyph(color = accent)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val current = if (isCustom) historyRangeMinutes else 60
                                historyCustomUnitHours = current >= 60 && current % 60 == 0
                                historyCustomDraft = if (historyCustomUnitHours) {
                                    (current / 60).toString()
                                } else {
                                    current.toString()
                                }
                                dialog = DialogState.HistoryTimeCustom
                            }
                            .padding(horizontal = 8.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "自定义…",
                                style = MiuixTheme.textStyles.body1,
                                color = onSurface
                            )
                            Text(
                                text = if (isCustom) historyRangeLabel(historyRangeMinutes)
                                else "可填写分钟或小时，最长 15 天",
                                style = MiuixTheme.textStyles.footnote1,
                                color = onSurface.copy(alpha = 0.55f)
                            )
                        }
                        if (isCustom) {
                            CheckGlyph(color = accent)
                        } else {
                            ChevronRightGlyph(color = onSurface.copy(alpha = 0.36f))
                        }
                    }
                }
            }
            DialogState.HistoryTimeCustom -> {
                val accent = chipAccent()
                val onSurface = MiuixTheme.colorScheme.onSurface
                GlassDialog(
                    title = "自定义时间范围",
                    summary = "填写数字并选择单位，最长可筛选 15 天（360 小时 / 21600 分钟）",
                    show = true,
                    backdrop = backdrop,
                    onDismissRequest = { dialog = DialogState.HistoryTime }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            BasicTextField(
                                value = historyCustomDraft,
                                onValueChange = { value ->
                                    if (value.length <= 5 && value.all { it.isDigit() }) {
                                        historyCustomDraft = value
                                    }
                                },
                                singleLine = true,
                                textStyle = MiuixTheme.textStyles.body1.copy(color = onSurface),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (historyCustomDraft.isEmpty()) {
                                            Text(
                                                text = "例如：30",
                                                style = MiuixTheme.textStyles.body1,
                                                color = onSurface.copy(alpha = 0.4f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf(false to "分钟", true to "小时").forEach { (hours, label) ->
                                val selected = historyCustomUnitHours == hours
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) accent.copy(alpha = 0.14f)
                                            else onSurface.copy(alpha = 0.06f)
                                        )
                                        .clickable { historyCustomUnitHours = hours }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MiuixTheme.textStyles.body1,
                                        color = if (selected) accent else onSurface.copy(alpha = 0.72f)
                                    )
                                }
                                if (!hours) Spacer(Modifier.width(8.dp))
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        DialogButtons(
                            confirmText = "确定",
                            onConfirm = confirm@{
                                val raw = historyCustomDraft.trim().toIntOrNull()
                                if (raw == null || raw <= 0) {
                                    toast("请输入大于 0 的数字")
                                    return@confirm
                                }
                                val minutes = if (historyCustomUnitHours) raw * 60 else raw
                                if (minutes > 15 * 24 * 60) {
                                    toast("最长只能筛选近 15 天")
                                    return@confirm
                                }
                                historyRangeMinutes = minutes
                                dialog = null
                            }
                        )
                    }
                }
            }
            DialogState.HistoryRetention -> {
                val accent = chipAccent()
                val onSurface = MiuixTheme.colorScheme.onSurface
                GlassDialog(
                    title = "本地保存通知记录",
                    summary = "填写保存天数（1–30 天）；超出期限的记录会自动清理",
                    show = true,
                    backdrop = backdrop,
                    onDismissRequest = { dialog = null }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = retentionDraft,
                                onValueChange = { value ->
                                    if (value.length <= 2 && value.all { it.isDigit() }) {
                                        retentionDraft = value
                                        retentionForeverDraft = false
                                    }
                                },
                                singleLine = true,
                                enabled = !retentionForeverDraft,
                                textStyle = MiuixTheme.textStyles.body1.copy(
                                    color = if (retentionForeverDraft) onSurface.copy(alpha = 0.35f) else onSurface
                                ),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.weight(1f),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (retentionDraft.isEmpty()) {
                                            Text(
                                                text = "例如：30",
                                                style = MiuixTheme.textStyles.body1,
                                                color = onSurface.copy(alpha = 0.4f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                            Text(
                                text = "天",
                                style = MiuixTheme.textStyles.body1,
                                color = if (retentionForeverDraft) onSurface.copy(alpha = 0.35f) else onSurface
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { retentionForeverDraft = !retentionForeverDraft }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "永久保存（不按天数清理）",
                                style = MiuixTheme.textStyles.body1,
                                color = onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = retentionForeverDraft, onCheckedChange = { checked ->
                                retentionForeverDraft = checked
                            })
                        }
                        Spacer(Modifier.height(10.dp))
                        DialogButtons(
                            confirmText = "保存",
                            onConfirm = confirm@{
                                if (retentionForeverDraft) {
                                    historyRetentionForever = true
                                    prefs().edit()
                                        .putBoolean(BridgeContract.PREF_HISTORY_RETENTION_FOREVER, true)
                                        .apply()
                                    dialog = null
                                    loadData()
                                    toast("已设为永久保存通知记录")
                                    return@confirm
                                }
                                val days = retentionDraft.trim().toIntOrNull()
                                if (days == null || days !in 1..30) {
                                    toast("请输入 1–30 之间的天数")
                                    return@confirm
                                }
                                historyRetentionDays = days
                                historyRetentionForever = false
                                prefs().edit()
                                    .putInt(BridgeContract.PREF_HISTORY_RETENTION_DAYS, days)
                                    .putBoolean(BridgeContract.PREF_HISTORY_RETENTION_FOREVER, false)
                                    .apply()
                                try {
                                    val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
                                    contentResolver.delete(
                                        BridgeContract.URI_HISTORY,
                                        "time<?",
                                        arrayOf(cutoff.toString())
                                    )
                                } catch (_: Throwable) {
                                }
                                dialog = null
                                loadData()
                                toast("通知记录将保存 ${days}天")
                            }
                        )
                    }
                }
            }
            DialogState.StatusTitle,
            DialogState.StatusIphoneName,
            DialogState.StatusWatchName -> {
                val isTitle = current == DialogState.StatusTitle
                val isWatch = current == DialogState.StatusWatchName
                val dialogTitle = when {
                    isTitle -> "常驻通知标题"
                    isWatch -> "Apple Watch设备名称"
                    else -> "iPhone 设备名称"
                }
                val dialogSummary = when {
                    isTitle -> "修改常驻通知标题；留空恢复默认"
                    isWatch -> "修改常驻通知显示的Apple Watch名称；留空跟随设备型号"
                    else -> "修改常驻通知显示的 iPhone 名称；留空跟随设备名称"
                }
                val placeholder = when {
                    isTitle -> "默认：MiLink Bridge（留空恢复默认）"
                    isWatch -> "例如：我的手表（留空跟随设备型号）"
                    else -> "例如：我的 iPhone（留空跟随设备名称）"
                }
                GlassDialog(
                    title = dialogTitle,
                    summary = dialogSummary,
                    show = true,
                    backdrop = backdrop,
                    onDismissRequest = { dialog = null }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            BasicTextField(
                                value = statusEditDraft,
                                onValueChange = { if (it.length <= 24) statusEditDraft = it },
                                singleLine = true,
                                textStyle = MiuixTheme.textStyles.body1.copy(
                                    color = MiuixTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.onSurface),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (statusEditDraft.isEmpty()) {
                                            Text(
                                                text = placeholder,
                                                style = MiuixTheme.textStyles.body1,
                                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val preview = when {
                            isTitle -> statusEditDraft.trim().ifEmpty { StatusNotificationService.DEFAULT_TITLE }
                            isWatch -> (statusEditDraft.trim().ifEmpty { "Apple Watch" }) + " 已连接"
                            else -> (statusEditDraft.trim().ifEmpty { "iPhone" }) + " 已连接"
                        }
                        Text(
                            text = if (isTitle) "预览标题：$preview" else "预览：$preview",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                        Spacer(Modifier.height(14.dp))
                        DialogButtons(
                            confirmText = "保存",
                            onConfirm = {
                                val appContext = this@MainActivity
                                val value = statusEditDraft.trim()
                                if (isTitle) {
                                    StatusNotificationService.setTitle(appContext, value)
                                    statusNotifTitle = StatusNotificationService.getTitle(appContext)
                                } else if (isWatch) {
                                    StatusNotificationService.setNameWatch(appContext, value)
                                    statusNotifNameWatch = StatusNotificationService.getNameWatch(appContext)
                                } else {
                                    StatusNotificationService.setNameIphone(appContext, value)
                                    statusNotifNameIphone = StatusNotificationService.getNameIphone(appContext)
                                }
                                if (statusNotifEnabled) StatusNotificationService.requestRefresh(appContext)
                                dialog = null
                                toast(
                                    when {
                                        isTitle && value.isEmpty() -> "已恢复默认常驻通知标题"
                                        isTitle -> "常驻通知标题已更新"
                                        isWatch && value.isEmpty() -> "Apple Watch名称已恢复跟随设备"
                                        isWatch -> "常驻通知Apple Watch名称已更新"
                                        value.isEmpty() -> "iPhone名称已恢复跟随设备"
                                        else -> "常驻通知iPhone名称已更新"
                                    }
                                )
                            }
                        )
                    }
                }
            }
            DialogState.FromName -> GlassDialog(
                title = "通知标题中的设备名称",
                summary = "修改后，新收到的 iPhone 通知标题竖线后的设备名称会改用这里的名称；留空则使用设备真实名称",
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        BasicTextField(
                            value = fromNameDraft,
                            onValueChange = { if (it.length <= 24) fromNameDraft = it },
                            singleLine = true,
                            textStyle = MiuixTheme.textStyles.body1.copy(
                                color = MiuixTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MiuixTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (fromNameDraft.isEmpty()) {
                                        Text(
                                            text = "例如：iPhone（留空恢复默认）",
                                            style = MiuixTheme.textStyles.body1,
                                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val previewName = fromNameDraft.trim().ifEmpty {
                        connectedIphoneName.ifBlank { "iPhone" }
                    }
                    Text(
                        text = "预览：测试消息 | $previewName",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                    Spacer(Modifier.height(14.dp))
                    DialogButtons(
                        confirmText = "保存",
                        onConfirm = {
                            val value = fromNameDraft.trim()
                            fromName = value
                            saveConfig()
                            dialog = null
                            toast(
                                if (value.isEmpty()) "已恢复使用设备真实名称"
                                else "通知标题将显示为「测试消息 | $value」"
                            )
                        }
                    )
                }
            }
            is DialogState.Update -> GlassDialog(
                title = current.title,
                show = true,
                backdrop = backdrop,
                onDismissRequest = { if (!updateDownloading) dialog = null }
            ) {
                val accent = chipAccent()
                val onSurface = MiuixTheme.colorScheme.onSurface
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = current.message,
                            style = MiuixTheme.textStyles.body2,
                            color = onSurface.copy(alpha = 0.72f)
                        )
                    }
                    if (updateDownloading) {
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(onSurface.copy(alpha = 0.12f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(updateProgress.coerceIn(0.02f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "正在下载安装包… ${(updateProgress * 100).toInt().coerceIn(0, 100)}%",
                            style = MiuixTheme.textStyles.footnote1,
                            color = onSurface.copy(alpha = 0.55f)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { startUpdateDownload(current) },
                        enabled = !updateDownloading,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text(
                            when {
                                updateDownloading -> "正在下载…"
                                current.apkUrl.isEmpty() -> "前往下载页面"
                                else -> "下载并安装"
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        text = "稍后",
                        onClick = { if (!updateDownloading) dialog = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    @Composable
    private fun DialogButtons(confirmText: String, onConfirm: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { dialog = null },
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary()
            ) {
                Text(confirmText)
            }
        }
    }

    companion object {
        private const val TAG = "MiLinkBridgeUI"
        private const val PREFS_NAME = "milinkbridge_ui"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DOCK_LABELS = "dock_show_labels"
        private const val KEY_LOCK_PORTRAIT = "lock_portrait"
        private const val KEY_BG_MODE = "bg_mode"
        private const val KEY_UPDATE_SOURCE = "update_source"
        private const val BG_DEFAULT = "default"
        private const val BG_SOLID = "solid"
        private const val BG_IMAGE = "image"
        private const val BG_IMAGE_FILE = "bg_custom.jpg"
        private const val GITHUB_REPO_URL = "https://github.com/QinWuse/MiLinkBridge"
        // 填入酷安主页链接后即可在设置页底部显示入口，例如 https://www.coolapk.com/u/xxxxx
        private const val COOLAPK_PROFILE_URL = "https://www.coolapk.com/u/3005970"
        private const val QQ_GROUP_NUMBER = "1132756664"
        private const val QQ_PACKAGE = "com.tencent.mobileqq"
        private const val REQ_POST_NOTIFICATIONS = 1001
        private const val THEME_SYSTEM = "system"
        private const val THEME_LIGHT = "light"
        private const val THEME_DARK = "dark"
        private val THEME_VALUES = arrayOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)
        private val THEME_NAMES = arrayOf("跟随系统", "浅色模式", "深色模式")
        private val DOCK_TABS = listOf("模块设置", "手表连接", "应用开关", "通知历史")

        private const val MI_LINK_PACKAGE = "com.milink.service"
        private const val XIAOMI_HYPER_CONNECT_APP_ID = "com.xiaomi.hyperConnect"
        private const val REGION_PAGE_CHUNK_SIZE = 12
    }
}

