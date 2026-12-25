package io.github.qinwuse.milinkbridge.app

import android.Manifest
import android.app.Activity
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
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
    private val watchPollRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            watchIo.execute {
                val state = LinkGuard.queryConnectionStateStable()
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
    private var autoIconEnabled by mutableStateOf(true)
    private var fromName by mutableStateOf("")
    private var fromNameDraft by mutableStateOf("")
    private var flipAutoInner by mutableStateOf(false)
    private var guardEnabled by mutableStateOf(false)
    private var guardRestart by mutableStateOf(true)
    private var guardBtToggle by mutableStateOf(false)
    private var guardPauseCall by mutableStateOf(true)
    private var iphoneCallRecord by mutableStateOf(false)
    private var smsSync by mutableStateOf(true)
    private var defaultDialRoute by mutableStateOf("检测中")
    private var guardNotifyModeIphone by mutableIntStateOf(0)
    private var guardNotifyModeWatch by mutableIntStateOf(0)
    private var guardWatch by mutableStateOf(false)
    private var guardIntervalIphone by mutableIntStateOf(1)
    private var guardIntervalWatch by mutableIntStateOf(1)
    private var appStoreRegion by mutableStateOf(BridgeContract.DEFAULT_REGION)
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
        iconTick++
        autoFetchIconsIfNeeded()
        autoFetchNamesIfNeeded()
    }

    // ------------------------------------------------------------------ data

    private fun loadConfig() {
        appStoreRegion = BridgeContract.DEFAULT_REGION
        dedupEnabled = true
        debugRepush = false
        autoIconEnabled = true
        fromName = ""
        flipAutoInner = false
        smsSync = true
        var apps: Set<String> = emptySet()
        try {
            contentResolver.query(BridgeContract.URI_CONFIG, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(BridgeContract.COL_JSON)
                    if (index >= 0) {
                        val parsed = parseConfig(cursor.getString(index))
                        appStoreRegion = parsed.region
                        dedupEnabled = parsed.dedup
                        debugRepush = parsed.debugRepush
                        autoIconEnabled = parsed.autoIcon
                        fromName = parsed.fromName
                        flipAutoInner = parsed.flipAutoInner
                        smsSync = parsed.smsSync
                        apps = parsed.disabledApps
                    }
                }
            }
        } catch (error: Throwable) {
            Log.w(TAG, "loadConfig failed", error)
        }
        disabledApps = apps
    }

    private data class ParsedConfig(
        val region: String,
        val dedup: Boolean,
        val debugRepush: Boolean,
        val autoIcon: Boolean,
        val fromName: String,
        val flipAutoInner: Boolean,
        val smsSync: Boolean,
        val disabledApps: Set<String>
    )

    private fun parseConfig(json: String?): ParsedConfig {
        val defaults = ParsedConfig(
            IconStore.normalizeRegion(BridgeContract.DEFAULT_REGION),
            true, false, true, "", false, true, setOf(XIAOMI_HYPER_CONNECT_APP_ID)
        )
        if (json.isNullOrEmpty()) return defaults
        return try {
            val root = JSONObject(json)
            val region = IconStore.normalizeRegion(
                root.optString(BridgeContract.KEY_REGION, BridgeContract.DEFAULT_REGION)
            )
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
                region,
                root.optBoolean(BridgeContract.KEY_DEDUP, true),
                root.optBoolean(BridgeContract.KEY_DEBUG_REPUSH, false),
                root.optBoolean(BridgeContract.KEY_AUTO_ICON, true),
                root.optString(BridgeContract.KEY_FROM_NAME, "").trim(),
                root.optBoolean(BridgeContract.KEY_FLIP_AUTO_INNER, false),
                root.optBoolean(BridgeContract.KEY_SMS_SYNC, true),
                disabled
            )
        } catch (_: Throwable) {
            defaults
        }
    }

    private fun refreshDefaultDialRoute() {
        defaultDialRoute = "检测中"
        watchIo.execute {
            val route = LinkGuard.queryDefaultOutgoingRoute()
            runOnUiThread { defaultDialRoute = route }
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
            root.put(BridgeContract.KEY_DEDUP, dedupEnabled)
            root.put(BridgeContract.KEY_DEBUG_REPUSH, debugRepush)
            root.put(BridgeContract.KEY_AUTO_ICON, autoIconEnabled)
            root.put(BridgeContract.KEY_FROM_NAME, fromName)
            root.put(BridgeContract.KEY_FLIP_AUTO_INNER, flipAutoInner)
            root.put(BridgeContract.KEY_SMS_SYNC, smsSync)
            val values = ContentValues()
            values.put(BridgeContract.COL_JSON, root.toString())
            contentResolver.update(BridgeContract.URI_CONFIG, values, null, null)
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
        val region = appStoreRegion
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
                    } else {
                        IconStore.fetchIconNow(app, appId, region)
                        success++
                    }
                } catch (error: Throwable) {
                    failed++
                    Log.w(TAG, "pull icon failed: $appId ($region)", error)
                }
                val done = index + 1
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) pullProgress = done
                }
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                pullingIcons = false
                Log.i(TAG, "pull icons done region=$region added=$success skipped=$skipped failed=$failed")
                toast("图标拉取完成：${regionName(region)} 新增 $success，已有跳过 $skipped，失败 $failed", long = true)
                reloadRequested.clear()
                loadData()
            }
        }
    }

    /** Background auto-fetch for apps in history without any icon (CN then US). */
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
                toast("正在开启自动保活…")
                RootKeepAlive.applyAsync(this, true) { ok, detail ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (ok) {
                            RootKeepAlive.setMode(this, RootKeepAlive.MODE_ROOT)
                            keepAliveMode = RootKeepAlive.getMode(this)
                            toast("后台保活已开启（自动）")
                        } else {
                            toast("自动保活失败：${rootErrorMessage(detail)}，可以改用手动设置", long = true)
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

    // ------------------------------------------------------------- data helpers

    private fun resolveAppLabel(appId: String): String {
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

    private fun regionName(code: String): String {
        val normalized = IconStore.normalizeRegion(code)
        for (i in REGION_CODES.indices) {
            if (REGION_CODES[i] == normalized) return REGION_NAMES[i]
        }
        return normalized.uppercase(Locale.ROOT)
    }

    private fun keepAliveLabel(mode: String): String = when (mode) {
        RootKeepAlive.MODE_ROOT -> "自动"
        RootKeepAlive.MODE_MANUAL -> "手动设置"
        else -> "关闭"
    }

    private fun guardIntervalLabel(minutes: Int): String =
        if (minutes == 0) "实时监测" else "${minutes}分钟"

    private fun bgModeLabel(mode: String): String = when (mode) {
        BG_SOLID -> "纯白 / 纯黑"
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
        NOTIFICATIONS("通知与设备", "通知去重、保存时长、常驻通知与设备名称"),
        CONNECTIVITY("连接与保活", "后台保活与iPhone连接守护"),
        CALL_SMS("通话与短信", "默认拨号线路、自动录音与iPhone短信同步"),
        APPEARANCE("外观与图标", "界面外观、App Store图标库与自定义图标包"),
        THEME("外观模式", "跟随系统、浅色或深色外观"),
        REGION("App Store地区", "选择拉取官方图标使用的App Store地区"),
        KEEP_ALIVE("后台保活", "选择小米互联服务保持后台运行的方式"),
        GUARD_NOTIFY_IPHONE("iPhone连接状态改变通知", ""),
        GUARD_NOTIFY_WATCH("Apple Watch连接状态改变通知", ""),
        GUARD_INTERVAL_IPHONE("iPhone检测间隔", ""),
        GUARD_INTERVAL_WATCH("Apple Watch检测间隔", ""),
        BACKGROUND("APP背景", "更改APP的背景样式"),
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
        val subPage = settingsSubPage

        LaunchedEffect(selectedTab) {
            settingsSubPage = null
            settingsSubPageReturn = null
            listState.scrollToItem(0)
        }
        LaunchedEffect(subPage) {
            if (subPage != null) subListState.scrollToItem(0)
            if (subPage == SettingsSubPage.CALL_SMS) refreshDefaultDialRoute()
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
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = if (isLandscape) 98.dp else 18.dp,
                            end = 18.dp,
                            top = if (topBarHeightPx > 0) topPad + 8.dp else 104.dp,
                            bottom = if (isLandscape) navBottom + 24.dp else navBottom + 104.dp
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
                } else {
                    LazyColumn(
                        state = subListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = if (topBarHeightPx > 0) topPad + 8.dp else 104.dp,
                            bottom = navBottom + 40.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "sub_options") { SettingsSubPageContent(subPage, bgBackdrop) }
                    }
                }
            }
            if (subPage == null) {
                GlassTopAppBar(
                    title = "通知互联",
                    subtitle = "MiLink Bridge · v${versionLabel()}",
                    expandable = false,
                    progressiveBlur = true,
                    backdrop = pageBackdrop,
                    isContentScrolled = listState.canScrollBackward,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onSizeChanged { topBarHeightPx = it.height }
                )
                FloatingDock(
                    backdrop = pageBackdrop,
                    selectedIndex = selectedTab,
                    showLabels = dockShowLabels,
                    vertical = isLandscape,
                    onSelect = { selectedTab = it },
                    modifier = if (isLandscape) {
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
        val shape = remember {
            // 胶囊形 + 普通圆角：与 clip/描边几何完全一致，避免连续圆角在四角产生折线感
            GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50), smoothing = 0f)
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

        val baseRect = itemBounds.firstOrNull { it != null }
        val indicatorThickness = if (baseRect == null) {
            44.dp
        } else with(density) {
            (if (vertical) baseRect.width else baseRect.height).toDp()
        }
        val indicatorShape = remember(indicatorThickness) {
            GlassShape(indicatorThickness / 2, smoothing = 0f)
        }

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
            .padding(horizontal = 6.dp, vertical = 6.dp)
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
                        .clip(RoundedCornerShape(24.dp))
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
            if (indicatorReady && baseRect != null) {
                val rawStart = if (dragging) dragStart.floatValue else indicatorStart.value
                val rawEnd = if (dragging) dragEnd.floatValue else indicatorEnd.value
                val lengthDp = with(density) { (rawEnd - rawStart).coerceAtLeast(1f).toDp() }
                val thicknessDp = with(density) {
                    (if (vertical) baseRect.width else baseRect.height).toDp()
                }
                val xDp = with(density) { (if (vertical) 0f else rawStart).toDp() }
                val yDp = with(density) { (if (vertical) rawStart else 0f).toDp() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = xDp, y = yDp)
                        .then(
                            if (vertical) {
                                Modifier.width(thicknessDp).height(lengthDp)
                            } else {
                                Modifier.width(lengthDp).height(thicknessDp)
                            }
                        )
                        .clip(indicatorShape)
                        .background(indicatorFill)
                )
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
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_iphone_xiaomi),
                        contentDescription = if (connected) connectedIphoneName else "iPhone",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(112.dp)
                            .height(132.dp)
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
                Spacer(Modifier.height(18.dp))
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
        item(key = "settings_groups") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsNavRow(
                        title = "通知与设备",
                        summary = "通知去重、保存时长、常驻通知与设备名称",
                        value = null,
                        onClick = { settingsSubPage = SettingsSubPage.NOTIFICATIONS }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "连接与保活",
                        summary = "后台保活与iPhone连接守护",
                        value = null,
                        onClick = { settingsSubPage = SettingsSubPage.CONNECTIVITY }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "通话与短信",
                        summary = "默认拨号线路、自动录音与iPhone短信同步",
                        value = null,
                        onClick = { settingsSubPage = SettingsSubPage.CALL_SMS }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "外观与图标",
                        summary = "界面外观、App Store图标库与自定义图标包",
                        value = null,
                        onClick = { settingsSubPage = SettingsSubPage.APPEARANCE }
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 14.dp)
                    ) {
                        GlassActionButton(
                            text = if (pullingIcons) "正在拉取… $pullProgress/$pullTotal" else "手动拉取图标",
                            backdrop = backdrop,
                            accent = MiuixTheme.colorScheme.primary,
                            enabled = !pullingIcons,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { startPullIcons() }
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "按当前App Store地区补全本机缺失的图标",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        item(key = "card_flip_desktop") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingSwitchRow(
                        title = "折叠屏桌面",
                        summary = "和iPhone互通桌面时，合盖后自动切到内屏桌面继续显示，展开或断开后恢复",
                        extra = "仅限MIX Flip系列可用，普通设备及Fold请谨慎开启\n需在LSPosed中为模块勾选「妙享桌面」作用域",
                        checked = flipAutoInner,
                        onCheckedChange = { checked ->
                            flipAutoInner = checked
                            saveConfig()
                            toast(
                                if (checked) "已开启：折叠时自动切换内屏桌面（请在LSPosed中勾选妙享桌面作用域）"
                                else "已关闭折叠自动切换内屏桌面"
                            )
                        }
                    )
                }
            }
        }
        item(key = "card_debug") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "调试模式",
                    summary = "重连后重新显示iPhone当前全部通知，并跳过去重；日常使用建议关闭",
                    extra = "仅用于排查通知问题",
                    checked = debugRepush,
                    onCheckedChange = { checked ->
                        debugRepush = checked
                        saveConfig()
                        toast(
                            if (checked) "已开启调试模式：服务重启后将重推全部通知"
                            else "已关闭调试模式：重启后不再重推旧通知"
                        )
                    }
                )
            }
        }
        item(key = "card_about_links") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !updateChecking) { checkForUpdate() }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "检查更新",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "当前版本v${versionLabel()}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip(if (updateChecking) "检查中…" else "检查")
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "反馈诊断日志",
                        summary = "打包连接守护、通知投递与去重日志到 下载/MiLinkBridge，并可直接分享给作者",
                        value = if (diagnosticExporting) "正在导出…" else null,
                        enabled = !diagnosticExporting,
                        onClick = { shareDiagnosticLogs() }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "GitHub",
                        summary = "查看项目源码、提交问题与下载最新版本",
                        value = null,
                        onClick = { openExternalUrl(GITHUB_REPO_URL) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "检查更新来源",
                        summary = null,
                        value = when (updateSource) {
                            1 -> "镜像仓库"
                            2 -> "国内镜像"
                            else -> "GitHub 主站"
                        },
                        onClick = { settingsSubPage = SettingsSubPage.UPDATE_SOURCE }
                    )
                    if (COOLAPK_PROFILE_URL.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                        SettingsNavRow(
                            title = "酷安主页",
                            summary = "模块作者：酷安@倾城渐无色",
                            value = null,
                            onClick = { openExternalUrl(COOLAPK_PROFILE_URL) }
                        )
                    }
                }
            }
        }
        item(key = "footer_settings") { FooterNote() }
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
        item(key = "title_watch_misc") { SectionHeader("通知与设备") }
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

    /** 柔光玻璃卡片：每张卡片都是一块采样页面背景的玻璃材质。 */
    @Composable
    private fun GlassCardBox(backdrop: LayerBackdrop, content: @Composable ColumnScope.() -> Unit) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val shape = remember { GlassShape(24.dp, smoothing = 0f) }
        Column(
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
                .clip(shape),
            content = content
        )
    }

    /** 柔光玻璃按钮：与页面背景采样，用于次要操作（如导入图标包）。 */
    @Composable
    private fun GlassActionButton(
        text: String,
        backdrop: LayerBackdrop,
        modifier: Modifier = Modifier,
        accent: Color? = null,
        enabled: Boolean = true,
        onClick: () -> Unit
    ) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val shape = RoundedCornerShape(18.dp)
        val background = accent ?: if (isDark) Color(0xFF2E2E30) else Color(0xFFE0E0E3)
        Box(
            modifier = modifier
                .height(48.dp)
                .clip(shape)
                .then(
                    if (accent == null) {
                        Modifier.border(
                            width = 1.dp,
                            color = onSurface.copy(alpha = if (isDark) 0.14f else 0.10f),
                            shape = shape
                        )
                    } else {
                        Modifier
                    }
                )
                .background(background.copy(alpha = if (enabled) 1f else 0.5f))
                .clickable(enabled = enabled) { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.SemiBold),
                color = if (accent != null) {
                    Color.White.copy(alpha = if (enabled) 0.98f else 0.7f)
                } else {
                    onSurface.copy(alpha = if (enabled) 0.9f else 0.4f)
                }
            )
        }
    }

    @Composable
    private fun FooterNote() {
        Text(
            text = "通知记录仅保存在本机",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.48f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
    }

    @Composable
    private fun SelectorChip(text: String) {
        val accent = if (MiuixTheme.colorScheme.background.luminance() < 0.5f) {
            Color(0xFF7EA9FF)
        } else {
            Color(0xFF3482FF)
        }
        Box(
            modifier = Modifier
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.12f))
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = accent,
                maxLines = 1
            )
        }
    }

    @Composable
    private fun SettingSwitchRow(
        title: String,
        summary: String?,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        extra: String? = null,
        enabled: Boolean = true,
        onDisabledClick: (() -> Unit)? = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.45f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    if (!summary.isNullOrEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = summary,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                    if (!extra.isNullOrEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = extra,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
            }
            if (!enabled && onDisabledClick != null) {
                // 盖一层点击区域，确保点到开关本身也能触发提示而不是被禁用控件吞掉
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { onDisabledClick() }
                )
            }
        }
    }

    /** 设置项右侧「当前值 + 向右箭头」，点击进入二级选项页。 */
    @Composable
    private fun SettingsNavRow(
        title: String,
        summary: String?,
        value: String?,
        onClick: () -> Unit,
        enabled: Boolean = true,
        onDisabledClick: (() -> Unit)? = null
    ) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.45f)
                .clickable(enabled = enabled || onDisabledClick != null) {
                    if (enabled) onClick() else onDisabledClick?.invoke()
                }
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    color = onSurface
                )
                if (!summary.isNullOrEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = summary,
                        style = MiuixTheme.textStyles.body2,
                        color = onSurface.copy(alpha = 0.62f)
                    )
                }
            }
            if (!value.isNullOrEmpty()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = value,
                    style = MiuixTheme.textStyles.body2,
                    color = onSurface.copy(alpha = 0.62f),
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(4.dp))
            ChevronRightGlyph(color = onSurface.copy(alpha = 0.36f))
        }
    }

    private data class SubOption(
        val title: String,
        val summary: String?,
        val selected: Boolean,
        val onClick: () -> Unit,
        val enabled: Boolean = true,
        val onDisabledClick: (() -> Unit)? = null
    )

    @Composable
    private fun NotificationSettingsPage(backdrop: LayerBackdrop) {
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingSwitchRow(
                    title = "通知去重",
                    summary = "跳过本机已有的相同通知和重复推送的通知",
                    checked = dedupEnabled,
                    onCheckedChange = { checked ->
                        dedupEnabled = checked
                        saveConfig()
                        toast(if (checked) "已开启通知去重" else "已关闭通知去重")
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "本地保存通知记录",
                    summary = "设置通知记录在本机保存的天数（1–30 天），也可以改为永久保存",
                    value = if (historyRetentionForever) "永久保存" else "${historyRetentionDays} 天",
                    onClick = {
                        retentionDraft = historyRetentionDays.toString()
                        retentionForeverDraft = historyRetentionForever
                        dialog = DialogState.HistoryRetention
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "通知标题中的设备名称",
                    summary = "自定义通知标题竖线后显示的设备名称；留空则使用真实设备名",
                    value = if (fromName.isEmpty()) "跟随设备名称" else fromName,
                    onClick = {
                        fromNameDraft = fromName
                        dialog = DialogState.FromName
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { sendTestNotification() }
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "发送测试通知",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "直接模拟一条来自iPhone的通知（不经过iPhone），预览通知标题竖线后的设备名称和通知样式",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SelectorChip("发送")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingSwitchRow(
                    title = "连接状态常驻通知",
                    summary = if (watchFeatureEnabled) {
                        "在通知栏常驻显示iPhone与Apple Watch的连接状态"
                    } else {
                        "在通知栏常驻显示iPhone的连接状态"
                    },
                    checked = statusNotifEnabled,
                    onCheckedChange = { checked -> setStatusNotification(checked) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "常驻通知标题",
                    summary = "修改常驻通知标题；留空恢复默认",
                    value = statusNotifTitle.ifEmpty { StatusNotificationService.DEFAULT_TITLE },
                    onClick = {
                        statusEditDraft = statusNotifTitle
                        dialog = DialogState.StatusTitle
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "iPhone设备名称",
                    summary = "修改常驻通知显示的名称；留空跟随设备",
                    value = if (statusNotifNameIphone.isEmpty()) "跟随设备名称" else statusNotifNameIphone,
                    onClick = {
                        statusEditDraft = statusNotifNameIphone
                        dialog = DialogState.StatusIphoneName
                    }
                )
            }
        }
    }

    @Composable
    private fun ConnectivitySettingsPage(backdrop: LayerBackdrop) {
        val context = this@MainActivity
        val rootHint: () -> Unit = { toast("需要Root权限") }
        GlassCardBox(backdrop) {
            SettingsNavRow(
                title = "后台保活",
                summary = "让互联服务保持在后台运行\n可选择自动保活或手动设置",
                value = keepAliveLabel(keepAliveMode),
                onClick = {
                    settingsSubPageReturn = SettingsSubPage.CONNECTIVITY
                    settingsSubPage = SettingsSubPage.KEEP_ALIVE
                }
            )
        }
        Spacer(Modifier.height(12.dp))
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingSwitchRow(
                    title = "iPhone 蓝牙自动重连",
                    summary = "连接断开时自动唤醒互联服务并尝试恢复",
                    checked = guardEnabled,
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onCheckedChange = { checked ->
                        guardEnabled = checked
                        LinkGuard.setBoolean(context, LinkGuard.KEY_ENABLED, checked)
                        LinkGuard.syncAsync(context)
                        toast(
                            if (checked) "已开启连接守护，恢复脚本已启动"
                            else "已关闭连接守护"
                        )
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "重启互联服务",
                    summary = "恢复时结束并重新拉起小米互联服务",
                    extra = "先尝试唤醒服务，连续失败后才执行；执行时会短暂中断当前同步",
                    checked = guardRestart,
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onCheckedChange = { checked ->
                        guardRestart = checked
                        LinkGuard.setBoolean(context, LinkGuard.KEY_RESTART, checked)
                        LinkGuard.syncAsync(context)
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "关开蓝牙",
                    summary = "前两步无效时关闭再打开蓝牙，会短暂断开其他蓝牙设备",
                    checked = guardBtToggle,
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onCheckedChange = { checked ->
                        guardBtToggle = checked
                        LinkGuard.setBoolean(context, LinkGuard.KEY_BT_TOGGLE, checked)
                        LinkGuard.syncAsync(context)
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "通话时暂停",
                    summary = "通话期间不执行恢复动作",
                    checked = guardPauseCall,
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onCheckedChange = { checked ->
                        guardPauseCall = checked
                        LinkGuard.setBoolean(context, LinkGuard.KEY_PAUSE_CALL, checked)
                        LinkGuard.syncAsync(context)
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "iPhone连接状态改变通知",
                    summary = null,
                    value = notifyModeLabel(guardNotifyModeIphone),
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onClick = {
                        settingsSubPageReturn = SettingsSubPage.CONNECTIVITY
                        settingsSubPage = SettingsSubPage.GUARD_NOTIFY_IPHONE
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "检测间隔",
                    summary = null,
                    value = guardIntervalLabel(guardIntervalIphone),
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onClick = {
                        settingsSubPageReturn = SettingsSubPage.CONNECTIVITY
                        settingsSubPage = SettingsSubPage.GUARD_INTERVAL_IPHONE
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionHeader("通知测试")
        GlassCardBox(backdrop) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        LinkGuard.sendTestNotification(context, "iPhone")
                        toast("已发送iPhone测试通知，请留意通知栏")
                    }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "测试iPhone通知",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "验证iPhone连接状态改变通知能否正常送达",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                SelectorChip("测试")
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    @Composable
    private fun CallSmsSettingsPage(backdrop: LayerBackdrop) {
        val context = this@MainActivity
        val rootHint: () -> Unit = { toast("需要Root权限") }
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingSwitchRow(
                    title = "iPhone通话自动录音",
                    summary = "小米拨号器可直接经iPhone拨打电话，通话建立后自动切到小米并录音，挂断后保存到「音乐/MiLinkBridge通话录音」",
                    extra = "需在LSPosed中为MiLinkBridge勾选com.android.bluetooth作用域并重启设备；录音文件仅保存在本机",
                    checked = iphoneCallRecord,
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onCheckedChange = { checked ->
                        iphoneCallRecord = checked
                        LinkGuard.setCallRecordEnabled(context, checked)
                        LinkGuard.syncCallRecorderAsync(context)
                        toast(
                            if (checked) "已开启iPhone通话自动录音"
                            else "已关闭iPhone通话自动录音"
                        )
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "当前默认拨号线路",
                    summary = "小米拨号器没有手动选择号码时使用的线路；手动选择SIM卡时以拨号器为准",
                    value = defaultDialRoute,
                    onClick = { refreshDefaultDialRoute() }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "同步iPhone短信到系统短信",
                    summary = "将iPhone收到的短信写入系统「信息」应用的收件箱",
                    extra = "需Root权限；仅同步开启后新收到的短信",
                    checked = smsSync,
                    enabled = hasRoot,
                    onDisabledClick = if (!hasRoot) rootHint else null,
                    onCheckedChange = { checked ->
                        smsSync = checked
                        saveConfig()
                        toast(
                            if (checked) "已开启iPhone短信同步"
                            else "已关闭iPhone短信同步"
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassCardBox(backdrop) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        sendTestSmsNotification()
                    }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "测试iPhone短信入库",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "模拟一条来自iPhone的短信，验证系统「信息」收件箱同步",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                SelectorChip("测试")
            }
        }
    }

    @Composable
    private fun AppearanceSettingsPage(backdrop: LayerBackdrop) {
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingsNavRow(
                    title = "外观模式",
                    summary = null,
                    value = themeLabel(themeMode),
                    onClick = {
                        settingsSubPageReturn = SettingsSubPage.APPEARANCE
                        settingsSubPage = SettingsSubPage.THEME
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "显示导航栏文字",
                    summary = "在导航栏图标下方显示文字，关闭后只显示图标",
                    checked = dockShowLabels,
                    onCheckedChange = { checked ->
                        dockShowLabels = checked
                        prefs().edit().putBoolean(KEY_DOCK_LABELS, checked).apply()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "锁定竖屏",
                    summary = "使用本应用时保持竖屏；关闭后跟随系统旋转，横屏时Dock会靠在左侧",
                    checked = lockPortrait,
                    onCheckedChange = { checked ->
                        lockPortrait = checked
                        prefs().edit().putBoolean(KEY_LOCK_PORTRAIT, checked).apply()
                        applyOrientation()
                        toast(if (checked) "已锁定竖屏" else "已允许自动旋转")
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "APP背景",
                    summary = null,
                    value = bgModeLabel(bgMode),
                    onClick = {
                        settingsSubPageReturn = SettingsSubPage.APPEARANCE
                        settingsSubPage = SettingsSubPage.BACKGROUND
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionHeader("图标资源")
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text(
                        text = "App Store图标库",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "按iOS包名从App Store下载官方图标并保存在本机",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "自动拉取图标",
                    summary = "有新应用时自动补全图标，与本机重复的应用直接使用本机图标；受iOS系统限制，首次推送通知无法显示图标，下次通知即可正常显示",
                    checked = autoIconEnabled,
                    onCheckedChange = { checked ->
                        autoIconEnabled = checked
                        saveConfig()
                        toast(
                            if (checked) "已开启自动拉取图标（先中国大陆，后美国）"
                            else "已关闭自动拉取图标"
                        )
                        if (checked) autoFetchIconsIfNeeded()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "App Store地区",
                    summary = null,
                    value = regionName(appStoreRegion),
                    onClick = {
                        settingsSubPageReturn = SettingsSubPage.APPEARANCE
                        settingsSubPage = SettingsSubPage.REGION
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Text(
                    text = "自定义图标包",
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "导入ZIP图标包，图片文件名即iOS包名\n（如com.tencent.xin.png）\n支持PNG/JPG/WEBP，自定义图标优先使用",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassActionButton(
                        text = if (importingPack) "正在导入…" else "导入ZIP图标包",
                        backdrop = backdrop,
                        accent = MiuixTheme.colorScheme.primary,
                        enabled = !importingPack,
                        modifier = Modifier.weight(1f),
                        onClick = { openIconPackPicker() }
                    )
                    if (customPackCount > 0) {
                        Spacer(Modifier.width(10.dp))
                        TextButton(
                            text = "清除",
                            onClick = { dialog = DialogState.ClearCustomPack }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (customPackCount > 0) {
                        "已导入 ${customPackCount}个自定义图标（优先于已安装应用图标与在线图标）"
                    } else {
                        "尚未导入自定义图标包"
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    textAlign = if (customPackCount == 0) TextAlign.Center else TextAlign.Start,
                    modifier = if (customPackCount == 0) Modifier.fillMaxWidth() else Modifier
                )
            }
        }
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
            SettingsSubPage.CALL_SMS -> {
                CallSmsSettingsPage(backdrop)
                return
            }
            SettingsSubPage.APPEARANCE -> {
                AppearanceSettingsPage(backdrop)
                return
            }
            else -> Unit
        }

        val options: List<SubOption> = when (subPage) {
            SettingsSubPage.NOTIFICATIONS, SettingsSubPage.CONNECTIVITY, SettingsSubPage.CALL_SMS, SettingsSubPage.APPEARANCE -> emptyList()
            SettingsSubPage.THEME -> {
                val summaries = arrayOf("跟随系统自动切换", "始终使用浅色", "始终使用深色")
                val current = THEME_VALUES.indexOf(themeMode).coerceAtLeast(0)
                THEME_VALUES.indices.map { index ->
                    SubOption(
                        title = THEME_NAMES[index],
                        summary = summaries[index],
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
            SettingsSubPage.REGION -> {
                val current = REGION_CODES.indexOf(IconStore.normalizeRegion(appStoreRegion)).coerceAtLeast(0)
                REGION_CODES.indices.map { index ->
                    SubOption(
                        title = REGION_NAMES[index],
                        summary = if (index == current) "当前用于拉取App Store图标" else null,
                        selected = index == current,
                        onClick = {
                            appStoreRegion = IconStore.normalizeRegion(REGION_CODES[index])
                            saveConfig()
                            toast("已切换App Store地区：${REGION_NAMES[index]}")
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
                val titles = arrayOf("关闭", "自动保活", "手动设置")
                val summaries = arrayOf(
                    "不使用额外的保活方式",
                    "自动把互联服务加入白名单并允许后台运行",
                    "按引导在系统设置里逐项开启"
                )
                titles.indices.map { index ->
                    SubOption(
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
                    SubOption(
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
                    SubOption(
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
                    SubOption(
                        title = if (minutes == 0) "实时监测" else "${minutes} 分钟",
                        summary = if (minutes == 0) "每10秒检测一次，需要后台持续运行，会明显增加耗电" else null,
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
                SubOption(
                    title = "GitHub 主站",
                    summary = "直接从 GitHub 原仓库获取最新版本",
                    selected = updateSource == UpdateChecker.SOURCE_MAIN,
                    onClick = {
                        updateSource = UpdateChecker.SOURCE_MAIN
                        prefs().edit().putInt(KEY_UPDATE_SOURCE, updateSource).apply()
                        toast("检查更新来源：GitHub 主站")
                    }
                ),
                SubOption(
                    title = "镜像仓库",
                    summary = "从 LSPosed 镜像仓库获取最新版本",
                    selected = updateSource == UpdateChecker.SOURCE_LSP,
                    onClick = {
                        updateSource = UpdateChecker.SOURCE_LSP
                        prefs().edit().putInt(KEY_UPDATE_SOURCE, updateSource).apply()
                        toast("检查更新来源：镜像仓库")
                    }
                ),
                SubOption(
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
                SubOption(
                    title = "默认",
                    summary = "使用默认渐变光晕背景",
                    selected = bgMode == BG_DEFAULT,
                    onClick = {
                        bgMode = BG_DEFAULT
                        prefs().edit().putString(KEY_BG_MODE, BG_DEFAULT).apply()
                        toast("已切换背景：默认")
                    }
                ),
                SubOption(
                    title = "纯白 / 纯黑",
                    summary = "浅色模式为纯白，深色模式为纯黑",
                    selected = bgMode == BG_SOLID,
                    onClick = {
                        bgMode = BG_SOLID
                        prefs().edit().putString(KEY_BG_MODE, BG_SOLID).apply()
                        toast("已切换背景：纯白 / 纯黑")
                    }
                ),
                SubOption(
                    title = "自定义图片",
                    summary = if (bgMode == BG_IMAGE) "当前使用自定义图片，点击可更换" else "从相册选择一张图片作为APP背景",
                    selected = bgMode == BG_IMAGE,
                    onClick = { bgImageLauncher.launch("image/*") }
                )
            )
        }

        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                for (index in options.indices) {
                    val option = options[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (option.enabled) 1f else 0.45f)
                            .clickable(enabled = option.enabled || option.onDisabledClick != null) {
                                if (option.enabled) option.onClick() else option.onDisabledClick?.invoke()
                            }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MiuixTheme.textStyles.headline2,
                                color = onSurface
                            )
                            if (!option.summary.isNullOrEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = option.summary,
                                    style = MiuixTheme.textStyles.body2,
                                    color = onSurface.copy(alpha = 0.62f)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        if (option.selected) {
                            CheckGlyph(color = accent)
                        } else {
                            Spacer(Modifier.size(20.dp))
                        }
                    }
                    if (index != options.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun ChevronRightGlyph(color: Color) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.34f, size.height * 0.22f)
                lineTo(size.width * 0.66f, size.height * 0.5f)
                lineTo(size.width * 0.34f, size.height * 0.78f)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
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
                summary = "按下面步骤在系统设置里手动允许后台运行：\n\n"
                        + "1. 打开「小米互联服务」的应用信息 → 省电策略 / 电池 → 设为「无限制」，自启动设为允许\n"
                        + "2. 打开「MiLink Bridge」的应用信息，同样设为「无限制」并允许自启动\n"
                        + "3. 电池优化里把这两个应用设为「不优化」\n"
                        + "4. 在最近任务里给它们加锁，避免被一键清理\n\n"
                        + "不同系统版本的菜单名称可能略有差异，也可以点下方按钮直接打开对应的应用信息页",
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
                summary = "将删除已导入的 ${customPackCount}个自定义图标，恢复使用已安装应用图标、缓存与在线图标",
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
                    summary = "填写保存天数（1–30 天），也可以改为永久保存；超出期限的记录会自动清理",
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
                    else -> "iPhone设备名称"
                }
                val dialogSummary = when {
                    isTitle -> "修改常驻通知标题；留空恢复默认"
                    isWatch -> "修改常驻通知显示的Apple Watch名称；留空跟随设备型号"
                    else -> "修改常驻通知显示的iPhone名称；留空跟随设备名称"
                }
                val placeholder = when {
                    isTitle -> "默认：MiLink Bridge（留空恢复默认）"
                    isWatch -> "例如：我的手表（留空跟随设备型号）"
                    else -> "例如：我的iPhone（留空跟随设备名称）"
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
                summary = "修改后，新收到的iPhone通知标题竖线后的设备名称会改用这里的名称；留空则使用设备真实名称",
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
                    val previewName = fromNameDraft.trim().ifEmpty { "iPhone 17 Pro Max" }
                    Text(
                        text = "预览：测试消息  |  $previewName",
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
        private const val REQ_POST_NOTIFICATIONS = 1001
        private const val THEME_SYSTEM = "system"
        private const val THEME_LIGHT = "light"
        private const val THEME_DARK = "dark"
        private val THEME_VALUES = arrayOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)
        private val THEME_NAMES = arrayOf("跟随系统", "浅色模式", "深色模式")
        private val DOCK_TABS = listOf("模块设置", "手表连接", "应用开关", "通知历史")

        private const val MI_LINK_PACKAGE = "com.milink.service"
        private const val XIAOMI_HYPER_CONNECT_APP_ID = "com.xiaomi.hyperConnect"
        private val REGION_CODES = arrayOf("cn", "hk", "tw", "us", "jp", "kr", "sg", "gb", "de", "fr")
        private val REGION_NAMES = arrayOf(
            "中国大陆 (CN)", "中国香港 (HK)", "中国台湾 (TW)", "美国 (US)", "日本 (JP)",
            "韩国 (KR)", "新加坡 (SG)", "英国 (GB)", "德国 (DE)", "法国 (FR)"
        )
    }
}
