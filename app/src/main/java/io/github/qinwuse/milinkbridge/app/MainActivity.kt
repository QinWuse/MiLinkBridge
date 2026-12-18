package io.github.qinwuse.milinkbridge.app

import android.app.Activity
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.database.ContentObserver
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.qinwuse.milinkbridge.BuildConfig
import io.github.qinwuse.milinkbridge.R
import io.github.qinwuse.milinkbridge.data.BridgeContract
import io.github.qinwuse.milinkbridge.icon.AppIconResolver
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

    // ------------------------------------------------------------ ui state

    /** 0 = 设置, 1 = 应用开关, 2 = 通知历史. Defaults to the middle tab. */
    private var selectedTab by mutableStateOf(1)
    private var history by mutableStateOf<List<HistoryItem>>(emptyList())
    private var iconTick by mutableIntStateOf(0)
    private var disabledApps by mutableStateOf<Set<String>>(emptySet())
    private var dedupEnabled by mutableStateOf(true)
    private var debugRepush by mutableStateOf(false)
    private var autoIconEnabled by mutableStateOf(true)
    private var fromName by mutableStateOf("")
    private var fromNameDraft by mutableStateOf("")
    private var flipAutoInner by mutableStateOf(false)
    private var appStoreRegion by mutableStateOf(BridgeContract.DEFAULT_REGION)
    private var statusTitle by mutableStateOf("正在检测状态…")
    private var statusDetail by mutableStateOf("检查模块是否激活、互联服务是否安装")
    private var statusLevel by mutableStateOf(StatusLevel.WARN)
    private var statusDetailFull by mutableStateOf("")
    private var themeMode by mutableStateOf(THEME_SYSTEM)
    private var dockShowLabels by mutableStateOf(true)
    private var lockPortrait by mutableStateOf(true)
    private var keepAliveMode by mutableStateOf(RootKeepAlive.MODE_OFF)
    private var pullingIcons by mutableStateOf(false)
    private var pullProgress by mutableStateOf(0)
    private var pullTotal by mutableStateOf(0)
    private var importingPack by mutableStateOf(false)
    private var customPackCount by mutableIntStateOf(0)
    private var updateChecking by mutableStateOf(false)
    private var dialog by mutableStateOf<DialogState?>(null)
    private var settingsSubPage by mutableStateOf<SettingsSubPage?>(null)

    private val autoFetchAttempted = HashSet<String>()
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keepAliveMode = RootKeepAlive.getMode(this)
        themeMode = prefs().getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        dockShowLabels = prefs().getBoolean(KEY_DOCK_LABELS, true)
        lockPortrait = prefs().getBoolean(KEY_LOCK_PORTRAIT, true)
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
        loadData()
        Log.i(TAG, "compose ui loaded theme=$themeMode prefsLightResource="
                + resources.getColor(R.color.bg_page, null))
    }

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(BridgeContract.URI_HISTORY, true, historyObserver)
        updateCustomPackCount()
        loadData()
    }

    override fun onPause() {
        super.onPause()
        try {
            contentResolver.unregisterContentObserver(historyObserver)
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        iconIo.shutdownNow()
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
    }

    // ------------------------------------------------------------------ data

    private fun loadConfig() {
        appStoreRegion = BridgeContract.DEFAULT_REGION
        dedupEnabled = true
        debugRepush = false
        autoIconEnabled = true
        fromName = ""
        flipAutoInner = false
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
        val disabledApps: Set<String>
    )

    private fun parseConfig(json: String?): ParsedConfig {
        val defaults = ParsedConfig(
            IconStore.normalizeRegion(BridgeContract.DEFAULT_REGION),
            true, false, true, "", false, emptySet()
        )
        if (json.isNullOrEmpty()) return defaults
        return try {
            val root = JSONObject(json)
            val region = IconStore.normalizeRegion(
                root.optString(BridgeContract.KEY_REGION, BridgeContract.DEFAULT_REGION)
            )
            val disabled = LinkedHashSet<String>()
            root.optJSONObject(BridgeContract.KEY_APPS)?.let { apps ->
                val keys = apps.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (!apps.optBoolean(key, true)) disabled.add(key)
                }
            }
            ParsedConfig(
                region,
                root.optBoolean(BridgeContract.KEY_DEDUP, true),
                root.optBoolean(BridgeContract.KEY_DEBUG_REPUSH, false),
                root.optBoolean(BridgeContract.KEY_AUTO_ICON, true),
                root.optString(BridgeContract.KEY_FROM_NAME, "").trim(),
                root.optBoolean(BridgeContract.KEY_FLIP_AUTO_INNER, false),
                disabled
            )
        } catch (_: Throwable) {
            defaults
        }
    }

    private fun saveConfig() {
        try {
            val apps = JSONObject()
            for (appId in disabledApps) apps.put(appId, false)
            val root = JSONObject()
            root.put(BridgeContract.KEY_APPS, apps)
            root.put(BridgeContract.KEY_REGION, appStoreRegion)
            root.put(BridgeContract.KEY_DEDUP, dedupEnabled)
            root.put(BridgeContract.KEY_DEBUG_REPUSH, debugRepush)
            root.put(BridgeContract.KEY_AUTO_ICON, autoIconEnabled)
            root.put(BridgeContract.KEY_FROM_NAME, fromName)
            root.put(BridgeContract.KEY_FLIP_AUTO_INNER, flipAutoInner)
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
        val level: StatusLevel
        if (!installed) {
            title = "未检测到小米互联服务"
            detail = "本机未安装「小米互联服务」，无法同步通知。该模块仅适用于小米 / 红米 HyperOS 设备。"
            level = StatusLevel.ERROR
        } else if (heartbeat < 0 || now - heartbeat > BridgeContract.HEARTBEAT_FRESH_MS) {
            title = "模块未激活"
            detail = "请在 LSPosed 中启用 MiLink Bridge、勾选「小米互联服务」作用域，然后重启互联服务或手机。"
            level = StatusLevel.ERROR
        } else if (lastNotif > 0 && now - lastNotif <= BridgeContract.DEVICE_CONNECTED_MS
            && !lastDevice.isNullOrEmpty()
        ) {
            title = "已连接 · $lastDevice"
            val age = friendlyAge(now - lastNotif)
            val ageText = if (age == "刚刚") "刚刚更新" else "${age}前更新"
            detail = "模块运行中，iPhone 通知正在同步（$ageText）"
            level = StatusLevel.OK
        } else {
            title = "模块已激活 · 等待 iPhone 通知"
            detail = "模块运行中，但未检测到近期通知。请确认两台手机靠近、蓝牙已开启，且在 iPhone 上触发一条通知。"
            level = StatusLevel.WARN
        }

        val uiVersion = miLinkVersion()
        if (!hooks.isNullOrEmpty() && heartbeat >= 0 && now - heartbeat <= BridgeContract.HEARTBEAT_FRESH_MS) {
            detail += "\nHook 装载 $hooks" + if (uiVersion != null) " · 互联服务 $uiVersion" else ""
        }

        statusTitle = title
        statusDetail = detail
        statusLevel = level
        statusDetailFull = "$title\n\n$detail"
    }

    private fun friendlyAge(millis: Long): String {
        val minutes = millis / 60_000L
        if (minutes < 1) return "刚刚"
        if (minutes < 60) return "$minutes 分钟"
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
            toast("还没有可拉取的应用，请先接收 iPhone 通知")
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
            if (item.appId.isEmpty()) continue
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
                    toast("导入完成：$count 个自定义图标", long = true)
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
        if (detail.contains("NO_SU")) return "未找到 su（请确认已安装 KernelSU/Magisk）"
        if (detail.contains("TIMEOUT")) return "等待授权超时"
        if (detail.contains("MILINK_FAIL")) return "保活守护进程启动失败"
        var compact = detail.replace('\n', ' ').trim()
        if (compact.length > 120) compact = compact.take(120) + "…"
        return compact
    }

    private fun selectKeepAliveMode(mode: String) {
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
                toast("正在请求 Root 权限…")
                RootKeepAlive.applyAsync(this, true) { ok, detail ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (ok) {
                            RootKeepAlive.setMode(this, RootKeepAlive.MODE_ROOT)
                            keepAliveMode = RootKeepAlive.getMode(this)
                            toast("后台保活已开启（Root 自动）")
                        } else {
                            toast("Root 自动保活失败：${rootErrorMessage(detail)}，可以改用手动设置", long = true)
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ update check

    private fun checkForUpdate() {
        if (updateChecking) return
        updateChecking = true
        UpdateChecker.checkAsync(BuildConfig.VERSION_NAME) { info, error ->
            mainHandler.post {
                updateChecking = false
                if (isFinishing || isDestroyed) return@post
                if (error != null || info == null) {
                    Log.w(TAG, "update check failed: $error")
                    toast("检查更新失败：${error ?: "未知错误"}", long = true)
                    return@post
                }
                Log.i(TAG, "update check ok: latest=${info.tagName} current=${BuildConfig.VERSION_NAME} newer=${info.newer}")
                if (!info.newer) {
                    toast("已是最新版本 v${BuildConfig.VERSION_NAME}")
                    return@post
                }
                var notes = info.body?.trim().orEmpty()
                if (notes.length > 1400) notes = notes.take(1400) + "…"
                val downloadUrl = if (!info.apkUrl.isNullOrEmpty()) info.apkUrl else info.htmlUrl
                val message = "当前版本：v${BuildConfig.VERSION_NAME}\n最新版本：${info.tagName}\n\n$notes"
                dialog = DialogState.Update("发现新版本 ${info.tagName}", message, downloadUrl, info.htmlUrl)
            }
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
        RootKeepAlive.MODE_ROOT -> "Root 自动"
        RootKeepAlive.MODE_MANUAL -> "手动设置"
        else -> "关闭"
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
        THEME("外观模式", "跟随系统、浅色或深色外观"),
        REGION("App Store 地区", "选择拉取官方图标使用的 App Store 地区"),
        KEEP_ALIVE("后台保活", "选择小米互联服务保持后台运行的方式")
    }

    private sealed interface DialogState {
        data object ManualKeepAlive : DialogState
        data object Status : DialogState
        data object ClearCustomPack : DialogState
        data object ClearHistory : DialogState
        data object FromName : DialogState
        data class Update(
            val title: String,
            val message: String,
            val downloadUrl: String,
            val htmlUrl: String
        ) : DialogState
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
            listState.scrollToItem(0)
        }
        LaunchedEffect(subPage) {
            if (subPage != null) subListState.scrollToItem(0)
        }
        BackHandler(enabled = subPage != null) { settingsSubPage = null }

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
                        item(key = "hero") { HeroCard(bgBackdrop) }
                        when (selectedTab) {
                            0 -> settingsTabContent(bgBackdrop)
                            1 -> appsTabContent(bgBackdrop)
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
                        item(key = "sub_footer") { FooterNote() }
                    }
                }
            }
            if (subPage == null) {
                GlassTopAppBar(
                    title = "通知互联",
                    subtitle = "MiLink Bridge · v${BuildConfig.VERSION_NAME}",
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
                        GlassIconButton(onClick = { settingsSubPage = null }) {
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
        val shape = remember { GlassShape(32.dp) }
        val scope = rememberCoroutineScope()
        val indicatorStart = remember { Animatable(0f) }
        val indicatorEnd = remember { Animatable(0f) }
        var indicatorReady by remember { mutableStateOf(false) }
        val itemBounds = remember { arrayOfNulls<Rect>(DOCK_TABS.size) }
        var boundsTick by remember { mutableIntStateOf(0) }
        var dragging by remember { mutableStateOf(false) }
        var hoverIndex by remember { mutableIntStateOf(selectedIndex) }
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
        val indicatorShape = remember(indicatorThickness) { GlassShape(indicatorThickness / 2) }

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
                shading = true
            )
            .clip(shape)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .pointerInput(vertical) {
                detectDragGestures(
                    onDragStart = {
                        if (indicatorReady) {
                            dragging = true
                            hoverIndex = selectedIndex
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
                                if (hoverIndex != selectedIndex) onSelect(hoverIndex)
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
                                if (target != selectedIndex) {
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
                Column(
                    modifier = Modifier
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
                        .padding(horizontal = 18.dp, vertical = if (showLabels) 7.dp else 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DockGlyph(
                        index = index,
                        color = tint,
                        modifier = Modifier.size(22.dp)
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

    @Composable
    private fun PageBackground(backdrop: LayerBackdrop) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val background = MiuixTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .drawBehind {
                    drawRect(background)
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
    private fun HeroCard(backdrop: LayerBackdrop) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val onSurface = MiuixTheme.colorScheme.onSurface
        val secondary = onSurface.copy(alpha = 0.68f)
        val shape = GlassShape(28.dp)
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
                    shading = true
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
                                text = statusTitle,
                                style = MiuixTheme.textStyles.headline2,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = statusDetail,
                            style = MiuixTheme.textStyles.body2,
                            color = secondary,
                            maxLines = 2,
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
        item(key = "title_icons") { SectionHeader("图标资源") }
        item(key = "card_store_icons") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Text(
                            text = "App Store 图标库",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "按 iOS 包名从所选地区的 App Store 拉取官方图标并缓存到本机，已有图标不会重复下载，切换地区也不会丢失已有图标",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingSwitchRow(
                        title = "自动拉取图标",
                        summary = "自动为新出现的应用补全图标：先中国大陆、后美国 App Store；已有图标不会重复下载",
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
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                        Button(
                            onClick = { startPullIcons() },
                            enabled = !pullingIcons,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary()
                        ) {
                            Text(
                                text = if (pullingIcons) "正在拉取… $pullProgress/$pullTotal" else "手动拉取图标"
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "App Store 地区",
                        summary = null,
                        value = regionName(appStoreRegion),
                        onClick = { settingsSubPage = SettingsSubPage.REGION }
                    )
                }
            }
        }
        item(key = "card_custom_pack") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Text(
                        text = "自定义图标包",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "导入 ZIP 图标包：图片文件名即 iOS 包名（如 com.tencent.xin.png、com.taobao.fleamarket.webp），支持 PNG/JPG/WEBP。自定义图标优先于已安装应用图标、App Store 缓存与在线拉取",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (customPackCount > 0) {
                            "已导入 $customPackCount 个自定义图标（优先于已安装应用图标与在线图标）"
                        } else {
                            "尚未导入自定义图标包"
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { openIconPackPicker() },
                            enabled = !importingPack,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (importingPack) "正在导入…" else "导入 ZIP 图标包")
                        }
                        if (customPackCount > 0) {
                            Spacer(Modifier.width(10.dp))
                            TextButton(
                                text = "清除",
                                onClick = { dialog = DialogState.ClearCustomPack }
                            )
                        }
                    }
                }
            }
        }
        item(key = "title_general") { SectionHeader("通用") }
        item(key = "card_dedup") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "通知去重",
                    summary = "跳过与小米本机已有通知相同、或重复重推的 iPhone 镜像通知",
                    extra = "原理：先与小米本机近期通知做文本相似度比对，忽略“新消息：”等前缀和标点；同一条通知被重推时，再按设备、应用、时间与内容生成的指纹识别并跳过。",
                    checked = dedupEnabled,
                    onCheckedChange = { checked ->
                        dedupEnabled = checked
                        saveConfig()
                        toast(if (checked) "已开启通知去重" else "已关闭通知去重")
                    }
                )
            }
        }
        item(key = "card_debug") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "调试模式",
                    summary = "服务重启或蓝牙重连后重新展示 iPhone 当前的全部通知，并跳过所有去重。仅用于调试，日常使用建议关闭",
                    extra = "日常关闭时：MiLink 重连后重新推送的旧通知会按 iPhone 原始通知时间自动过滤，不再成批刷屏。",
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
        item(key = "card_keepalive") {
            GlassCardBox(backdrop) {
                SettingsNavRow(
                    title = "后台保活",
                    summary = "可选 Root 自动或手动设置（无需 Root）。Root 方式会请求权限并把互联服务加入电池优化白名单、允许后台运行、降低进程回收优先级；手动方式会引导你在系统设置里逐项允许后台运行",
                    value = keepAliveLabel(keepAliveMode),
                    onClick = { settingsSubPage = SettingsSubPage.KEEP_ALIVE }
                )
            }
        }
        item(key = "card_dock_labels") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "显示导航栏文字",
                    summary = "在底部 Dock 栏图标下方显示「设置 / 应用开关 / 通知历史」文字；关闭后只显示图标",
                    checked = dockShowLabels,
                    onCheckedChange = { checked ->
                        dockShowLabels = checked
                        prefs().edit().putBoolean(KEY_DOCK_LABELS, checked).apply()
                    }
                )
            }
        }
        item(key = "card_lock_portrait") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "锁定竖屏",
                    summary = "使用本应用时禁止自动旋转为横屏；关闭后跟随系统自动旋转，横屏时 Dock 栏会停靠在屏幕左侧",
                    checked = lockPortrait,
                    onCheckedChange = { checked ->
                        lockPortrait = checked
                        prefs().edit().putBoolean(KEY_LOCK_PORTRAIT, checked).apply()
                        applyOrientation()
                        toast(if (checked) "已锁定竖屏" else "已允许自动旋转")
                    }
                )
            }
        }
        item(key = "card_actions") {
            GlassCardBox(backdrop) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsNavRow(
                        title = "外观模式",
                        summary = "跟随系统 / 浅色模式 / 深色模式",
                        value = themeLabel(themeMode),
                        onClick = { settingsSubPage = SettingsSubPage.THEME }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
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
                                text = "当前版本 v${BuildConfig.VERSION_NAME}，从 GitHub Releases 获取最新版本",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip(if (updateChecking) "检查中…" else "检查")
                    }
                }
            }
        }
        item(key = "title_notification_display") { SectionHeader("通知显示") }
        item(key = "card_from_name") {
            GlassCardBox(backdrop) {
                SettingsNavRow(
                    title = "「来自」显示的设备名称",
                    summary = "自定义 iPhone 通知标题后缀与「来自 …」中显示的设备名称，例如改成 iPhone；留空则使用设备真实名称",
                    value = if (fromName.isEmpty()) "跟随设备名称" else "来自 $fromName",
                    onClick = {
                        fromNameDraft = fromName
                        dialog = DialogState.FromName
                    }
                )
            }
        }
        item(key = "title_experimental") { SectionHeader("试验性功能") }
        item(key = "card_flip_auto_inner") {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "折叠时自动互通内屏桌面",
                    summary = "MIX Flip 2 与 iPhone 互通桌面（妙享桌面）时，合盖状态下自动改用内屏桌面继续投屏，展开或断开后恢复",
                    extra = "需在 LSPosed 中为本模块勾选「妙享桌面」作用域并重启妙享桌面；仅对折叠屏生效，实验性功能，可能增加耗电与发热。",
                    checked = flipAutoInner,
                    onCheckedChange = { checked ->
                        flipAutoInner = checked
                        saveConfig()
                        toast(
                            if (checked) "已开启：折叠时自动切换内屏桌面（请在 LSPosed 中勾选妙享桌面作用域）"
                            else "已关闭折叠自动切换内屏桌面"
                        )
                    }
                )
            }
        }
        item(key = "footer_settings") { FooterNote() }
    }

    private fun LazyListScope.appsTabContent(backdrop: LayerBackdrop) {
        item(key = "title_apps") {
            SectionHeaderWithAction("按应用控制同步", "刷新") {
                loadData()
                toast("已刷新")
            }
        }
        val stats = buildAppStats(history)
        if (stats.isEmpty()) {
            item(key = "empty_apps") {
                GlassCardBox(backdrop) {
                    EmptyHint("还没有来自 iPhone 的通知\n在 iPhone 上触发任意应用通知后，这里会出现对应的应用开关")
                }
            }
        } else {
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
                            val label = remember(stat.appId) { resolveAppLabel(stat.appId) }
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
        }
        item(key = "apps_footnote") {
            Text(
                text = "关闭开关后，该应用后续来自 iPhone 的通知不会显示在小米通知栏，历史记录仍会保留并标记为「已拦截」。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        item(key = "footer_apps") { FooterNote() }
    }

    private fun LazyListScope.historyTabContent(backdrop: LayerBackdrop) {
        item(key = "history_header") {
            SectionHeaderWithAction("iPhone 通知记录", "清空记录") {
                dialog = DialogState.ClearHistory
            }
        }
        val shown = history.take(100)
        if (shown.isEmpty()) {
            item(key = "history_empty") {
                GlassCardBox(backdrop) {
                    EmptyHint("暂时没有通知记录\n收到 iPhone 通知后会自动记录在这里，最多保留最近 300 条")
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
                            val label = remember(item.appId) { resolveAppLabel(item.appId) }
                            val icon = remember(item.appId, tick, themeRegion, packCount) {
                                resolveAppIcon(item.appId)
                            }
                            HistoryRow(item = item, label = label, icon = icon)
                        }
                    }
                }
            }
        }
        item(key = "footer_history") { FooterNote() }
    }

    private fun buildAppStats(items: List<HistoryItem>): List<AppStat> {
        val map = LinkedHashMap<String, AppStat>()
        for (item in items) {
            val stat = map.getOrPut(item.appId) { AppStat(item.appId, item.time, 0, 0) }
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
        val shape = remember { GlassShape(24.dp) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassPanel(
                    backdrop = backdrop,
                    shape = shape,
                    style = GlassDefaults.style(isDark),
                    material = GlassMaterials.puredThinGlass(isDark),
                    stroke = GlassEdgeStrokes.forTheme(isDark),
                    shading = true
                )
                .clip(shape),
            content = content
        )
    }

    @Composable
    private fun FooterNote() {
        Text(
            text = "通知记录与开关仅保存在本机",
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
        summary: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        extra: String? = null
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
                Spacer(Modifier.height(4.dp))
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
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
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }

    /** 设置项右侧「当前值 + 向右箭头」，点击进入二级选项页。 */
    @Composable
    private fun SettingsNavRow(
        title: String,
        summary: String?,
        value: String?,
        onClick: () -> Unit
    ) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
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
        val onClick: () -> Unit
    )

    @Composable
    private fun SettingsSubPageContent(subPage: SettingsSubPage, backdrop: LayerBackdrop) {
        val onSurface = MiuixTheme.colorScheme.onSurface
        val accent = chipAccent()
        val options: List<SubOption> = when (subPage) {
            SettingsSubPage.THEME -> {
                val summaries = arrayOf("跟随系统设置自动切换浅色或深色", "始终使用浅色外观", "始终使用深色外观")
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
                        summary = if (index == current) "当前用于拉取 App Store 图标" else null,
                        selected = index == current,
                        onClick = {
                            appStoreRegion = IconStore.normalizeRegion(REGION_CODES[index])
                            saveConfig()
                            toast("已切换 App Store 地区：${REGION_NAMES[index]}")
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
                val titles = arrayOf("关闭", "Root 自动保活", "手动设置（无需 Root）")
                val summaries = arrayOf(
                    "不使用额外的后台保活机制",
                    "请求 Root 权限，把互联服务加入电池优化白名单、允许后台运行并降低进程回收优先级",
                    "无需 Root，引导你在系统设置里逐项允许后台运行"
                )
                titles.indices.map { index ->
                    SubOption(
                        title = titles[index],
                        summary = summaries[index],
                        selected = index == currentIndex,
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
        }

        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = option.onClick)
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
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.onSurface,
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
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.title,
                        style = MiuixTheme.textStyles.body1,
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
            now.get(Calendar.YEAR) != target.get(Calendar.YEAR) -> "yyyy年M月d日 HH:mm"
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> "HH:mm"
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "'昨天' HH:mm"
            else -> "M月d日 HH:mm"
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
                summary = "无需 Root，按下面步骤在系统设置里手动允许后台运行：\n\n"
                        + "1. 打开「小米互联服务」的应用信息 → 省电策略 / 电池 → 设为「无限制」，自启动设为允许\n"
                        + "2. 打开「MiLink Bridge」的应用信息，同样设为「无限制」并允许自启动\n"
                        + "3. 电池优化里把这两个应用设为「不优化」\n"
                        + "4. 在最近任务里给它们加锁，避免被一键清理\n\n"
                        + "不同系统版本的菜单名称可能略有差异，也可以点下方按钮直接打开对应的应用信息页。",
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
                summary = "将删除已导入的 $customPackCount 个自定义图标，恢复使用已安装应用图标、缓存与在线图标。",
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
                summary = "将删除全部已记录的 iPhone 通知，应用开关不受影响。",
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
            DialogState.FromName -> GlassDialog(
                title = "「来自」显示的设备名称",
                summary = "修改后，新收到的 iPhone 通知标题后缀与「来自 …」提示会改用这里的名称；留空则使用设备真实名称。",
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
                        text = "预览：来自 $previewName  ·  通知标题后缀 | $previewName",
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
                                else "通知来源将显示为「来自 $value」"
                            )
                        }
                    )
                }
            }
            is DialogState.Update -> GlassDialog(
                title = current.title,
                show = true,
                backdrop = backdrop,
                onDismissRequest = { dialog = null }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = current.message,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            dialog = null
                            openExternalUrl(current.downloadUrl)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary()
                    ) {
                        Text("前往下载")
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            dialog = null
                            openExternalUrl(current.htmlUrl)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Release 页面")
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        text = "稍后",
                        onClick = { dialog = null },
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
        private const val THEME_SYSTEM = "system"
        private const val THEME_LIGHT = "light"
        private const val THEME_DARK = "dark"
        private val THEME_VALUES = arrayOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)
        private val THEME_NAMES = arrayOf("跟随系统", "浅色模式", "深色模式")
        private val DOCK_TABS = listOf("设置", "应用开关", "通知历史")

        private const val MI_LINK_PACKAGE = "com.milink.service"
        private val REGION_CODES = arrayOf("cn", "hk", "tw", "us", "jp", "kr", "sg", "gb", "de", "fr")
        private val REGION_NAMES = arrayOf(
            "中国大陆 (CN)", "中国香港 (HK)", "中国台湾 (TW)", "美国 (US)", "日本 (JP)",
            "韩国 (KR)", "新加坡 (SG)", "英国 (GB)", "德国 (DE)", "法国 (FR)"
        )
    }
}
