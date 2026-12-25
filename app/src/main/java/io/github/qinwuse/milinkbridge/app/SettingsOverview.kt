package io.github.qinwuse.milinkbridge.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「模块设置」首页的实际界面内容。正式页面与 Compose Preview 共用此函数，
 * 这样在 Android Studio 预览里点击文字轮廓即可跳到这里对应的 Text。
 */
@Preview(name = "模块设置", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun SettingsOverviewContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    scrollableInPreview: Boolean = true,
    flipAutoInner: Boolean = false,
    onFlipAutoInnerChange: (Boolean) -> Unit = {},
    tabletSpoof: Boolean = false,
    onTabletSpoofChange: (Boolean) -> Unit = {},
    debugRepush: Boolean = false,
    onDebugRepushChange: (Boolean) -> Unit = {},
    showDebugModeSwitch: Boolean = false,
    versionLabel: String = "1.1.6 (0044)",
    updateChecking: Boolean = false,
    onCheckUpdate: () -> Unit = {},
    diagnosticExporting: Boolean = false,
    onExportDiagnostics: () -> Unit = {},
    onOpenGithub: () -> Unit = {},
    updateSourceLabel: String = "GitHub 主站",
    onOpenUpdateSource: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenConnectivity: () -> Unit = {},
    onOpenCall: () -> Unit = {},
    onOpenSms: () -> Unit = {},
    onOpenInterface: () -> Unit = {},
    onOpenIcons: () -> Unit = {},
    showCoolapk: Boolean = true,
    onOpenCoolapk: () -> Unit = {},
    onOpenQqGroup: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = if (scrollableInPreview) Modifier.verticalScroll(scrollState) else Modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingsNavRow(
                    title = "通知图标",
                    summary = null,
                    value = null,
                    onClick = onOpenIcons,
                    leading = {
                        SettingsEntryIcon(
                            glyph = SettingsEntryGlyph.Icons,
                            startColor = Color(0xFFFFCB5C),
                            endColor = Color(0xFFFF941A)
                        )
                    }
                )
                SettingsNavRow(
                    title = "通知偏好",
                    summary = null,
                    value = null,
                    onClick = onOpenNotifications,
                    leading = {
                        SettingsEntryIcon(
                            glyph = SettingsEntryGlyph.Notifications,
                            startColor = Color(0xFF5FB3FF),
                            endColor = Color(0xFF2E7AF7)
                        )
                    }
                )
                SettingsNavRow(
                    title = "后台保活",
                    summary = null,
                    value = null,
                    onClick = onOpenConnectivity,
                    leading = {
                        SettingsEntryIcon(
                            glyph = SettingsEntryGlyph.KeepAlive,
                            startColor = Color(0xFF55DD7A),
                            endColor = Color(0xFF21B84B)
                        )
                    }
                )
                SettingsNavRow(
                    title = "通话扩展",
                    summary = null,
                    value = null,
                    onClick = onOpenCall,
                    leading = {
                        SettingsEntryIcon(
                            glyph = SettingsEntryGlyph.Call,
                            startColor = Color(0xFF3ED68A),
                            endColor = Color(0xFF1EAA64)
                        )
                    }
                )
                SettingsNavRow(
                    title = "短信扩展",
                    summary = null,
                    value = null,
                    onClick = onOpenSms,
                    leading = {
                        SettingsEntryIcon(
                            glyph = SettingsEntryGlyph.Sms,
                            startColor = Color(0xFF51D6EC),
                            endColor = Color(0xFF1F9FD0)
                        )
                    }
                )
                SettingsNavRow(
                    title = "模块界面",
                    summary = null,
                    value = null,
                    onClick = onOpenInterface,
                    leading = {
                        SettingsEntryIcon(
                            glyph = SettingsEntryGlyph.Interface,
                            startColor = Color(0xFFAD97FF),
                            endColor = Color(0xFF765CF0)
                        )
                    }
                )
            }
        }
        SettingsSectionHeader("更多功能")
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingSwitchRow(
                    title = "MIX Flip 系列合盖时强制使用内屏妙享桌面",
                    summary = "仅限 MIX Flip 系列可用，普通设备及 Fold 请谨慎开启",
                    extra = "需勾选「妙享桌面」作用域",
                    checked = flipAutoInner,
                    onCheckedChange = onFlipAutoInnerChange
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingSwitchRow(
                    title = "Pad解锁互联",
                    summary = "将平板设备伪装成手机，让iPhone端「小米互联服务」出现通知同步入口",
                    extra = "需勾选「小米互联通讯」作用域",
                    checked = tabletSpoof,
                    onCheckedChange = onTabletSpoofChange
                )
            }
        }
        if (showDebugModeSwitch) {
            GlassCardBox(backdrop) {
                SettingSwitchRow(
                    title = "调试模式",
                    summary = "重连后重新显示 iPhone 当前全部通知，并跳过去重",
                    extra = "仅用于排查通知问题",
                    checked = debugRepush,
                    onCheckedChange = onDebugRepushChange
                )
            }
        }
        GlassCardBox(backdrop) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !updateChecking) { onCheckUpdate() }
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
                            text = "当前版本 v$versionLabel",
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
                    summary = "打包连接守护、通知投递与去重日志到目录:下载/MiLinkBridge 方便直接分享给开发者",
                    value = if (diagnosticExporting) "正在导出…" else null,
                    enabled = !diagnosticExporting,
                    onClick = onExportDiagnostics
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "GitHub",
                    summary = "查看项目源码、提交问题与下载最新版本",
                    value = null,
                    onClick = onOpenGithub
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "检查更新来源",
                    summary = null,
                    value = updateSourceLabel,
                    onClick = onOpenUpdateSource
                )
                if (showCoolapk) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                    SettingsNavRow(
                        title = "酷安主页",
                        summary = "模块制作：酷安 @倾城渐无色",
                        value = null,
                        onClick = onOpenCoolapk
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                SettingsNavRow(
                    title = "欢迎加入反馈Q群1132756664",
                    summary = null,
                    value = null,
                    onClick = onOpenQqGroup
                )
            }
        }
        FooterNote()
    }
}

@Composable
internal fun GlassCardBox(backdrop: LayerBackdrop, content: @Composable ColumnScope.() -> Unit) {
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

@Composable
internal fun GlassActionButton(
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
internal fun FooterNote() {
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
internal fun SelectorChip(text: String) {
    val accent = if (MiuixTheme.colorScheme.background.luminance() < 0.5f) {
        Color(0xFF7EA9FF)
    } else {
        Color(0xFF3482FF)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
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
internal fun SettingSwitchRow(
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
internal fun SettingsNavRow(
    title: String,
    summary: String?,
    value: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    onDisabledClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null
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
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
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

private enum class SettingsEntryGlyph {
    Notifications,
    KeepAlive,
    Call,
    Sms,
    Interface,
    Icons
}

@Composable
private fun SettingsEntryIcon(
    glyph: SettingsEntryGlyph,
    startColor: Color,
    endColor: Color
) {
    val tileShape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(tileShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        lerp(startColor, Color.White, 0.20f),
                        startColor,
                        endColor
                    )
                )
            )
            .border(0.5.dp, Color.White.copy(alpha = 0.24f), tileShape),
        contentAlignment = Alignment.Center
    ) {
        // 顶部柔和高光，模拟澎湃 OS 圆角图标更轻盈的质感
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.20f), Color.Transparent)
                    )
                )
        )
        Canvas(modifier = Modifier.size(21.dp)) {
            drawSettingsEntryGlyph(glyph)
        }
    }
}

private fun DrawScope.drawSettingsEntryGlyph(glyph: SettingsEntryGlyph) {
    val u = size.minDimension / 24f
    val ink = Color.White.copy(alpha = 0.97f)
    val stroke = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (glyph) {
        SettingsEntryGlyph.Notifications -> {
            val bell = Path().apply {
                moveTo(7f * u, 16.8f * u)
                lineTo(7f * u, 10.8f * u)
                cubicTo(7f * u, 8f * u, 9.2f * u, 5.8f * u, 12f * u, 5.8f * u)
                cubicTo(14.8f * u, 5.8f * u, 17f * u, 8f * u, 17f * u, 10.8f * u)
                lineTo(17f * u, 16.8f * u)
            }
            drawPath(bell, ink, style = stroke)
            drawLine(
                color = ink,
                start = Offset(5.8f * u, 16.8f * u),
                end = Offset(18.2f * u, 16.8f * u),
                strokeWidth = 1.8f * u,
                cap = StrokeCap.Round
            )
            val clapper = Path().apply {
                moveTo(10.2f * u, 19.2f * u)
                cubicTo(
                    10.8f * u, 20.1f * u,
                    11.4f * u, 20.4f * u,
                    12f * u, 20.4f * u
                )
                cubicTo(
                    12.6f * u, 20.4f * u,
                    13.2f * u, 20.1f * u,
                    13.8f * u, 19.2f * u
                )
            }
            drawPath(clapper, ink, style = stroke)
        }

        SettingsEntryGlyph.KeepAlive -> {
            drawRoundRect(
                color = ink,
                topLeft = Offset(4.6f * u, 7.2f * u),
                size = Size(14.8f * u, 9.6f * u),
                cornerRadius = CornerRadius(2.8f * u, 2.8f * u),
                style = stroke
            )
            drawLine(
                color = ink,
                start = Offset(21.2f * u, 10.5f * u),
                end = Offset(21.2f * u, 13.5f * u),
                strokeWidth = 2.2f * u,
                cap = StrokeCap.Round
            )
            val bolt = Path().apply {
                moveTo(12.8f * u, 8.9f * u)
                lineTo(9.5f * u, 12.9f * u)
                lineTo(11.7f * u, 12.9f * u)
                lineTo(11.1f * u, 15.5f * u)
                lineTo(14.5f * u, 11.4f * u)
                lineTo(12.3f * u, 11.4f * u)
                close()
            }
            drawPath(bolt, ink)
        }

        SettingsEntryGlyph.Call -> {
            val handset = Path().apply {
                moveTo(7.1f * u, 4.2f * u)
                cubicTo(5.7f * u, 4.2f * u, 4.6f * u, 5.4f * u, 4.8f * u, 6.8f * u)
                cubicTo(5.7f * u, 12.8f * u, 10f * u, 17.7f * u, 16.4f * u, 19.2f * u)
                cubicTo(17.9f * u, 19.5f * u, 19.3f * u, 18.4f * u, 19.3f * u, 16.8f * u)
                lineTo(19.3f * u, 15f * u)
                cubicTo(19.3f * u, 14.2f * u, 18.7f * u, 13.6f * u, 17.9f * u, 13.5f * u)
                lineTo(15f * u, 13.1f * u)
                cubicTo(14.2f * u, 13f * u, 13.5f * u, 13.4f * u, 13.1f * u, 14f * u)
                lineTo(12.5f * u, 14.9f * u)
                cubicTo(10.7f * u, 13.8f * u, 9.2f * u, 12.1f * u, 8.2f * u, 10.3f * u)
                lineTo(9.1f * u, 9.7f * u)
                cubicTo(9.7f * u, 9.3f * u, 10f * u, 8.6f * u, 9.9f * u, 7.8f * u)
                lineTo(9.5f * u, 5.6f * u)
                cubicTo(9.3f * u, 4.7f * u, 8.3f * u, 4.2f * u, 7.1f * u, 4.2f * u)
                close()
            }
            drawPath(handset, ink)
        }

        SettingsEntryGlyph.Sms -> {
            val bubble = Path().apply {
                moveTo(8.2f * u, 4.8f * u)
                lineTo(15.8f * u, 4.8f * u)
                cubicTo(18.4f * u, 4.8f * u, 20.4f * u, 6.8f * u, 20.4f * u, 9.4f * u)
                lineTo(20.4f * u, 12.4f * u)
                cubicTo(20.4f * u, 15f * u, 18.4f * u, 17f * u, 15.8f * u, 17f * u)
                lineTo(11.8f * u, 17f * u)
                lineTo(7.4f * u, 20.1f * u)
                cubicTo(6.8f * u, 20.5f * u, 6f * u, 20.1f * u, 6f * u, 19.4f * u)
                lineTo(6f * u, 16.8f * u)
                cubicTo(4.5f * u, 16.1f * u, 3.6f * u, 14.7f * u, 3.6f * u, 12.9f * u)
                lineTo(3.6f * u, 9.4f * u)
                cubicTo(3.6f * u, 6.8f * u, 5.6f * u, 4.8f * u, 8.2f * u, 4.8f * u)
                close()
            }
            drawPath(bubble, ink, style = stroke)
            listOf(8.6f, 12f, 15.4f).forEach { x ->
                drawCircle(ink, radius = 1.05f * u, center = Offset(x * u, 10.9f * u))
            }
        }

        SettingsEntryGlyph.Interface -> {
            val track = ink.copy(alpha = 0.78f)
            drawLine(
                color = track,
                start = Offset(4.5f * u, 8.4f * u),
                end = Offset(19.5f * u, 8.4f * u),
                strokeWidth = 1.7f * u,
                cap = StrokeCap.Round
            )
            drawLine(
                color = track,
                start = Offset(4.5f * u, 15.6f * u),
                end = Offset(19.5f * u, 15.6f * u),
                strokeWidth = 1.7f * u,
                cap = StrokeCap.Round
            )
            drawCircle(ink, radius = 2.2f * u, center = Offset(15.2f * u, 8.4f * u))
            drawCircle(ink, radius = 2.2f * u, center = Offset(8.8f * u, 15.6f * u))
        }

        SettingsEntryGlyph.Icons -> {
            val tile = 6.4f * u
            val corners = CornerRadius(2f * u, 2f * u)
            drawRoundRect(
                color = ink,
                topLeft = Offset(4.4f * u, 4.4f * u),
                size = Size(tile, tile),
                cornerRadius = corners,
                style = stroke
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(13.2f * u, 4.4f * u),
                size = Size(tile, tile),
                cornerRadius = corners
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(4.4f * u, 13.2f * u),
                size = Size(tile, tile),
                cornerRadius = corners,
                style = stroke
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(13.2f * u, 13.2f * u),
                size = Size(tile, tile),
                cornerRadius = corners,
                style = stroke
            )
        }
    }
}

@Composable
internal fun ChevronRightGlyph(color: Color) {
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