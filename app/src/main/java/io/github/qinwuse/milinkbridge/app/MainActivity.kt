package io.github.qinwuse.milinkbridge.app

import android.app.Activity
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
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
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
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
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.overlay.OverlayDialog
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

    private var selectedTab by mutableStateOf(0)
    private var history by mutableStateOf<List<HistoryItem>>(emptyList())
    private var iconTick by mutableIntStateOf(0)
    private var disabledApps by mutableStateOf<Set<String>>(emptySet())
    private var dedupEnabled by mutableStateOf(true)
    private var debugRepush by mutableStateOf(false)
    private var autoIconEnabled by mutableStateOf(true)
    private var appStoreRegion by mutableStateOf(BridgeContract.DEFAULT_REGION)
    private var statusTitle by mutableStateOf("正在检测状态…")
    private var statusDetail by mutableStateOf("检查模块是否激活、互联服务是否安装")
    private var statusLevel by mutableStateOf(StatusLevel.WARN)
    private var statusDetailFull by mutableStateOf("")
    private var themeMode by mutableStateOf(THEME_SYSTEM)
    private var keepAliveMode by mutableStateOf(RootKeepAlive.MODE_OFF)
    private var pullingIcons by mutableStateOf(false)
    private var pullProgress by mutableStateOf(0)
    private var pullTotal by mutableStateOf(0)
    private var importingPack by mutableStateOf(false)
    private var customPackCount by mutableIntStateOf(0)
    private var updateChecking by mutableStateOf(false)
    private var dialog by mutableStateOf<DialogState?>(null)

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
        val disabledApps: Set<String>
    )

    private fun parseConfig(json: String?): ParsedConfig {
        val defaults = ParsedConfig(
            IconStore.normalizeRegion(BridgeContract.DEFAULT_REGION),
            true, false, true, emptySet()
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
        RootKeepAlive.MODE_ROOT -> "Root 自动 ▾"
        RootKeepAlive.MODE_MANUAL -> "手动设置 ▾"
        else -> "关闭 ▾"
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

    private sealed interface DialogState {
        data object Theme : DialogState
        data object Region : DialogState
        data object KeepAlive : DialogState
        data object ManualKeepAlive : DialogState
        data object Status : DialogState
        data object ClearCustomPack : DialogState
        data object ClearHistory : DialogState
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
        val backdrop = rememberLayerBackdrop()
        val listState = rememberLazyListState()
        Box(modifier = Modifier.fillMaxSize()) {
            PageBackground(backdrop)
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    GlassTopAppBar(
                        title = "通知互联",
                        subtitle = "MiLink Bridge · v${BuildConfig.VERSION_NAME}",
                        expandable = false,
                        backdrop = backdrop,
                        isContentScrolled = listState.canScrollBackward
                    )
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize()) {
                    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding()),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = 8.dp,
                            bottom = navBottom + 30.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "hero") { HeroCard(backdrop) }
                        item(key = "tabs") {
                            GlassSegmentedTabRow(
                                tabs = listOf("应用开关", "通知历史"),
                                selectedIndex = selectedTab,
                                onSelect = { selectedTab = it },
                                backdrop = backdrop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        if (selectedTab == 0) {
                            appsTabContent()
                        } else {
                            historyTabContent()
                        }
                    }
                    AppDialogHost()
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

    private fun LazyListScope.appsTabContent() {
        item(key = "title_icons") { SectionHeader("图标资源") }
        item(key = "card_store_icons") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dialog = DialogState.Region }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "App Store 地区",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SelectorChip("${regionName(appStoreRegion)} ▾")
                    }
                }
            }
        }
        item(key = "card_custom_pack") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { dialog = DialogState.KeepAlive }
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "后台保活",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "可选 Root 自动或手动设置（无需 Root）。Root 方式会请求权限并把互联服务加入电池优化白名单、允许后台运行、降低进程回收优先级；手动方式会引导你在系统设置里逐项允许后台运行",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SelectorChip(keepAliveLabel(keepAliveMode))
                }
            }
        }
        item(key = "card_actions") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dialog = DialogState.Theme }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "外观模式",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "跟随系统 / 浅色模式 / 深色模式，当前：${themeLabel(themeMode)}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SelectorChip("${themeLabel(themeMode)} ▾")
                    }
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
                        SelectorChip(if (updateChecking) "检查中…" else "检查 ▾")
                    }
                }
            }
        }
        item(key = "title_apps") { SectionHeader("按应用控制同步") }
        item(key = "card_refresh") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            loadData()
                            toast("已刷新")
                        }
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "刷新",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "重新读取通知历史、应用开关与运行状态",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SelectorChip("立即刷新 ▾")
                }
            }
        }
        val stats = buildAppStats(history)
        if (stats.isEmpty()) {
            item(key = "empty_apps") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    insideMargin = PaddingValues(0.dp)
                ) {
                    EmptyHint("还没有来自 iPhone 的通知\n在 iPhone 上触发任意应用通知后，这里会出现对应的应用开关")
                }
            }
        } else {
            item(key = "card_apps") {
                val tick = iconTick
                val themeRegion = appStoreRegion
                val packCount = customPackCount
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    insideMargin = PaddingValues(0.dp)
                ) {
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

    private fun LazyListScope.historyTabContent() {
        item(key = "history_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "iPhone 通知记录",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "清空记录",
                    onClick = { dialog = DialogState.ClearHistory },
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        val shown = history.take(100)
        if (shown.isEmpty()) {
            item(key = "history_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    insideMargin = PaddingValues(0.dp)
                ) {
                    EmptyHint("暂时没有通知记录\n收到 iPhone 通知后会自动记录在这里，最多保留最近 300 条")
                }
            }
        } else {
            item(key = "history_card") {
                val tick = iconTick
                val themeRegion = appStoreRegion
                val packCount = customPackCount
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    insideMargin = PaddingValues(0.dp)
                ) {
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
    private fun AppDialogHost() {
        val current = dialog ?: return
        when (current) {
            DialogState.Theme -> ChoiceDialog(
                title = "外观模式",
                options = THEME_NAMES.toList(),
                selectedIndex = THEME_VALUES.indexOf(themeMode).coerceAtLeast(0)
            ) { index ->
                val chosen = THEME_VALUES[index]
                prefs().edit().putString(KEY_THEME, chosen).apply()
                themeMode = chosen
                dialog = null
                toast("已切换：${THEME_NAMES[index]}")
            }
            DialogState.Region -> ChoiceDialog(
                title = "选择 App Store 地区",
                options = REGION_NAMES.toList(),
                selectedIndex = REGION_CODES.indexOf(appStoreRegion).coerceAtLeast(0)
            ) { index ->
                appStoreRegion = IconStore.normalizeRegion(REGION_CODES[index])
                saveConfig()
                dialog = null
            }
            DialogState.KeepAlive -> ChoiceDialog(
                title = "后台保活方式",
                options = listOf("关闭", "Root 自动保活", "手动设置（无需 Root）"),
                selectedIndex = when (keepAliveMode) {
                    RootKeepAlive.MODE_ROOT -> 1
                    RootKeepAlive.MODE_MANUAL -> 2
                    else -> 0
                }
            ) { index ->
                val mode = when (index) {
                    1 -> RootKeepAlive.MODE_ROOT
                    2 -> RootKeepAlive.MODE_MANUAL
                    else -> RootKeepAlive.MODE_OFF
                }
                dialog = null
                selectKeepAliveMode(mode)
            }
            DialogState.ManualKeepAlive -> OverlayDialog(
                title = "手动设置后台保活",
                summary = "无需 Root，按下面步骤在系统设置里手动允许后台运行：\n\n"
                        + "1. 打开「小米互联服务」的应用信息 → 省电策略 / 电池 → 设为「无限制」，自启动设为允许\n"
                        + "2. 打开「MiLink Bridge」的应用信息，同样设为「无限制」并允许自启动\n"
                        + "3. 电池优化里把这两个应用设为「不优化」\n"
                        + "4. 在最近任务里给它们加锁，避免被一键清理\n\n"
                        + "不同系统版本的菜单名称可能略有差异，也可以点下方按钮直接打开对应的应用信息页。",
                show = true,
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
            DialogState.Status -> OverlayDialog(
                title = "运行状态",
                summary = statusDetailFull.ifEmpty { "正在检测状态…" },
                show = true,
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
            DialogState.ClearCustomPack -> OverlayDialog(
                title = "清除自定义图标包",
                summary = "将删除已导入的 $customPackCount 个自定义图标，恢复使用已安装应用图标、缓存与在线图标。",
                show = true,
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
            DialogState.ClearHistory -> OverlayDialog(
                title = "清空通知历史？",
                summary = "将删除全部已记录的 iPhone 通知，应用开关不受影响。",
                show = true,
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
            is DialogState.Update -> OverlayDialog(
                title = current.title,
                show = true,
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
    private fun ChoiceDialog(
        title: String,
        options: List<String>,
        selectedIndex: Int,
        onSelect: (Int) -> Unit
    ) {
        OverlayDialog(
            title = title,
            show = true,
            onDismissRequest = { dialog = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                options.forEachIndexed { index, option ->
                    TextButton(
                        text = if (index == selectedIndex) "✓  $option" else "     $option",
                        onClick = { onSelect(index) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    text = "取消",
                    onClick = { dialog = null },
                    modifier = Modifier.fillMaxWidth()
                )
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
        private const val THEME_SYSTEM = "system"
        private const val THEME_LIGHT = "light"
        private const val THEME_DARK = "dark"
        private val THEME_VALUES = arrayOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)
        private val THEME_NAMES = arrayOf("跟随系统", "浅色模式", "深色模式")

        private const val MI_LINK_PACKAGE = "com.milink.service"
        private val REGION_CODES = arrayOf("cn", "hk", "tw", "us", "jp", "kr", "sg", "gb", "de", "fr")
        private val REGION_NAMES = arrayOf(
            "中国大陆 (CN)", "中国香港 (HK)", "中国台湾 (TW)", "美国 (US)", "日本 (JP)",
            "韩国 (KR)", "新加坡 (SG)", "英国 (GB)", "德国 (DE)", "法国 (FR)"
        )
    }
}
