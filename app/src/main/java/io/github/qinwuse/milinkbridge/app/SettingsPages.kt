package io.github.qinwuse.milinkbridge.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

import io.github.qinwuse.milinkbridge.icon.IconStore

/** 二级设置页的单个选项，正式页面与 Compose Preview 共用。 */
internal data class SettingsOption(
    val title: String,
    val summary: String?,
    val selected: Boolean,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val onDisabledClick: (() -> Unit)? = null
)

@Composable
internal fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
        modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 1.dp)
    )
}

@Preview(name = "通知偏好", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun NotificationSettingsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    dedupEnabled: Boolean = true,
    historyRetentionForever: Boolean = false,
    historyRetentionDays: Int = 7,
    fromName: String = "",
    watchFeatureEnabled: Boolean = true,
    statusNotifEnabled: Boolean = true,
    statusNotifTitle: String = "",
    statusNotifNameIphone: String = "",
    onDedupChange: (Boolean) -> Unit = {},
    onHistoryRetentionClick: () -> Unit = {},
    onFromNameClick: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onStatusNotifChange: (Boolean) -> Unit = {},
    onStatusTitleClick: () -> Unit = {},
    onStatusIphoneNameClick: () -> Unit = {}
) {
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SettingSwitchRow(
                title = "通知去重",
                summary = "跳过本机已有的相同通知和重复推送的通知",
                checked = dedupEnabled,
                onCheckedChange = onDedupChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "本地保存通知记录",
                summary = null,
                value = if (historyRetentionForever) "永久保存" else "${historyRetentionDays} 天",
                onClick = onHistoryRetentionClick
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "通知标题中的设备名称",
                summary = null,
                value = if (fromName.isEmpty()) "跟随设备名称" else fromName,
                onClick = onFromNameClick
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSendTestNotification() }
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
                        text = "模拟发送一条来自iPhone的通知（不经过 iPhone）",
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
                title = "通知中心连接状态常驻",
                summary = if (watchFeatureEnabled) {
                    "在通知栏常驻显示iPhone与Apple Watch的连接状态（开启 Apple Watch 功能时）"
                } else {
                    "在通知栏常驻显示iPhone的连接状态（未开启 Apple Watch 功能时）"
                },
                checked = statusNotifEnabled,
                onCheckedChange = onStatusNotifChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "常驻通知标题",
                summary = null,
                value = statusNotifTitle.ifEmpty { StatusNotificationService.DEFAULT_TITLE },
                onClick = onStatusTitleClick
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "常驻通知设备名称",
                summary = null,
                value = if (statusNotifNameIphone.isEmpty()) "跟随设备名称" else statusNotifNameIphone,
                onClick = onStatusIphoneNameClick
            )
        }
    }
}

@Preview(name = "后台保活", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun ConnectivitySettingsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    keepAliveLabel: String = "Root 模式",
    guardEnabled: Boolean = true,
    guardRestart: Boolean = true,
    guardBtToggle: Boolean = false,
    guardPauseCall: Boolean = true,
    notifyModeLabel: String = "都通知",
    intervalLabel: String = "2分钟",
    hasRoot: Boolean = true,
    onKeepAliveClick: () -> Unit = {},
    onGuardEnabledChange: (Boolean) -> Unit = {},
    onGuardRestartChange: (Boolean) -> Unit = {},
    onGuardBtToggleChange: (Boolean) -> Unit = {},
    onGuardPauseCallChange: (Boolean) -> Unit = {},
    onNotifyModeClick: () -> Unit = {},
    onIntervalClick: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onRootHint: () -> Unit = {}
) {
    val rootHint: () -> Unit = onRootHint
    GlassCardBox(backdrop) {
        SettingsNavRow(
            title = "后台保活",
            summary = "设置后台保活模式",
            value = keepAliveLabel,
            onClick = onKeepAliveClick
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SettingSwitchRow(
                title = "iPhone 蓝牙自动重连",
                summary = "连接断开时自动唤醒并尝试恢复互联服务",
                checked = guardEnabled,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onCheckedChange = onGuardEnabledChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "自动重启互联服务",
                summary = "先尝试唤醒服务，连续失败后重启互联服务；执行时会短暂中断当前同步",
                checked = guardRestart,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onCheckedChange = onGuardRestartChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "自动关开蓝牙",
                summary = "前两步无效时关闭再打开蓝牙，会短暂断开其他蓝牙设备",
                checked = guardBtToggle,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onCheckedChange = onGuardBtToggleChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "通话时暂停自动恢复",
                summary = "通话期间不执行恢复动作",
                checked = guardPauseCall,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onCheckedChange = onGuardPauseCallChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "iPhone 连接状态改变通知",
                summary = null,
                value = notifyModeLabel,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onClick = onNotifyModeClick
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "检测间隔",
                summary = null,
                value = intervalLabel,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onClick = onIntervalClick
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SettingsSectionHeader("通知测试")
    GlassCardBox(backdrop) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSendTestNotification() }
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "模拟发送一条iPhone连接状态改变通知",
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(12.dp))
            SelectorChip("测试")
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Preview(name = "通话", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun CallSettingsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    iphoneCallRecord: Boolean = true,
    dialerIphoneSelector: Boolean = true,
    defaultDialRoute: String = "自动（iPhone优先）",
    hasRoot: Boolean = true,
    onIphoneCallRecordChange: (Boolean) -> Unit = {},
    onDialerIphoneSelectorChange: (Boolean) -> Unit = {},
    onDefaultDialRouteClick: () -> Unit = {},
    onRootHint: () -> Unit = {}
) {
    val rootHint: () -> Unit = onRootHint
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SettingSwitchRow(
                title = "电话应用左上角选择呼叫方",
                summary = "在电话应用左上角显示拨号方式按钮，可选择经iPhone或本机SIM卡拨出,需勾选 com.android.contacts作用域",
                checked = dialerIphoneSelector,
                onCheckedChange = onDialerIphoneSelectorChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "iPhone通话自动录音",
                summary = "iPhone通话连接建立后自动切到小米并录音，挂断后保存到本地目录「音乐/MiLinkBridge通话录音」，需勾选 com.android.bluetooth作用域",
                extra = "开发中的功能，如遇问题请在iPhone通话时音频手动选择为本机蓝牙；录音文件仅保存在本机",
                checked = iphoneCallRecord,
                enabled = hasRoot,
                onDisabledClick = if (!hasRoot) rootHint else null,
                onCheckedChange = onIphoneCallRecordChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "当前默认拨号线路",
                summary = "电话应用左上角按钮开启并连接到iPhone时，默认的拨号线路",
                value = defaultDialRoute,
                onClick = onDefaultDialRouteClick
            )
        }
    }
}

@Preview(name = "短信", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun SmsSettingsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    smsSync: Boolean = true,
    hasRoot: Boolean = true,
    onSmsSyncChange: (Boolean) -> Unit = {},
    onSendTestSms: () -> Unit = {},
    onRootHint: () -> Unit = {}
) {
    val rootHint: () -> Unit = onRootHint
    GlassCardBox(backdrop) {
        SettingSwitchRow(
            title = "同步 iPhone 短信到系统短信应用",
            summary = null,
            extra = "需 Root 权限；仅同步开启后新收到的短信",
            checked = smsSync,
            enabled = hasRoot,
            onDisabledClick = if (!hasRoot) rootHint else null,
            onCheckedChange = onSmsSyncChange
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCardBox(backdrop) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSendTestSms() }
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
                    text = "模拟一条来自iPhone的短信，验证系统信息APP收件箱同步",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
            }
            Spacer(Modifier.width(12.dp))
            SelectorChip("测试")
        }
    }
}

@Preview(name = "模块界面", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun InterfaceSettingsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    themeLabel: String = "跟随系统",
    dockShowLabels: Boolean = true,
    lockPortrait: Boolean = true,
    bgModeLabel: String = "默认",
    onThemeClick: () -> Unit = {},
    onDockShowLabelsChange: (Boolean) -> Unit = {},
    onLockPortraitChange: (Boolean) -> Unit = {},
    onBackgroundClick: () -> Unit = {}
) {
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SettingsNavRow(
                title = "外观模式",
                summary = null,
                value = themeLabel,
                onClick = onThemeClick
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "显示导航栏文字",
                summary = "在导航栏图标下方显示文字，关闭后只显示图标",
                checked = dockShowLabels,
                onCheckedChange = onDockShowLabelsChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "锁定竖屏",
                summary = "使用本应用时保持竖屏；关闭后跟随系统旋转，横屏时导航栏会靠在左侧",
                checked = lockPortrait,
                onCheckedChange = onLockPortraitChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "APP背景",
                summary = null,
                value = bgModeLabel,
                onClick = onBackgroundClick
            )
        }
    }
}

@Preview(name = "图标设置", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun IconSettingsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    autoIconEnabled: Boolean = true,
    regionLabel: String = "中国大陆(CN)",
    regionCountLabel: String = "1 个地区",
    pullingIcons: Boolean = false,
    pullProgress: Int = 0,
    pullTotal: Int = 0,
    importingPack: Boolean = false,
    customPackCount: Int = 0,
    onAutoIconChange: (Boolean) -> Unit = {},
    onRegionClick: () -> Unit = {},
    onPullIcons: () -> Unit = {},
    onImportIcons: () -> Unit = {},
    onClearCustomPack: () -> Unit = {}
) {
    SettingsSectionHeader("图标资源")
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
                    text = "按 iOS 包名从 App Store 下载官方图标并保存在本机",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingSwitchRow(
                title = "自动拉取图标",
                summary = "有新应用时自动补全图标，与本机已有应用直接使用本机图标",
                checked = autoIconEnabled,
                onCheckedChange = onAutoIconChange
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
            SettingsNavRow(
                title = "App Store 地区优先级",
                summary = "当前优先 $regionLabel；可手动添加地区并调整顺序",
                value = regionCountLabel,
                onClick = onRegionClick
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
                    onClick = onPullIcons
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "缺失图标时，请手动拉取，模块将按 App Store 地区优先级依次尝试补全本机缺失图标",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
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
                text = "导入 ZIP 图标包，图片文件名即 iOS 包名\n（如 com.tencent.xin.png）\n支持 PNG/JPG/WEBP，自定义图标优先使用",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassActionButton(
                    text = if (importingPack) "正在导入…" else "导入 ZIP 图标包",
                    backdrop = backdrop,
                    accent = MiuixTheme.colorScheme.primary,
                    enabled = !importingPack,
                    modifier = Modifier.weight(1f),
                    onClick = onImportIcons
                )
                if (customPackCount > 0) {
                    Spacer(Modifier.width(10.dp))
                    TextButton(
                        text = "清除",
                        onClick = onClearCustomPack
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (customPackCount > 0) {
                    "已导入 ${customPackCount} 个自定义图标（优先于已安装应用图标与在线图标）"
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
internal fun RegionPriorityHeaderContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    regionCount: Int = 1
) {
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = "拉取图标时的地区顺序",
                style = MiuixTheme.textStyles.headline2,
                color = MiuixTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "未添加的地区可在下方手动选择；点击箭头调整优先级",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "已选 ${regionCount} 个地区",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
internal fun RegionPriorityChunkContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    startIndex: Int = 0,
    regions: List<String> = listOf("cn"),
    totalCount: Int = 1,
    onMoveUp: (Int) -> Unit = {},
    onMoveDown: (Int) -> Unit = {}
) {
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            regions.forEachIndexed { offset, code ->
                val index = startIndex + offset
                if (offset > 0) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.48f),
                        modifier = Modifier.width(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = IconStore.regionDisplayName(code),
                            style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.SemiBold),
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "App Store ${code.uppercase()}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    RegionOrderButton(up = true, enabled = index > 0) { onMoveUp(index) }
                    Spacer(Modifier.width(6.dp))
                    RegionOrderButton(up = false, enabled = index < totalCount - 1) { onMoveDown(index) }
                }
            }
        }
    }
}

@Composable
internal fun RegionPriorityFooterContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    onAddRegions: () -> Unit = {},
    onReset: () -> Unit = {}
) {
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            GlassActionButton(
                text = "选择 App Store 地区",
                backdrop = backdrop,
                accent = MiuixTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
                onClick = onAddRegions
            )
            Spacer(Modifier.height(8.dp))
            GlassActionButton(
                text = "恢复默认（仅中国大陆）",
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                onClick = onReset
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "默认仅启用中国大陆 (CN)，其余地区需手动添加；未添加的地区不会参与图标拉取",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
internal fun RegionPickerHeaderContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    selectedCount: Int = 1,
    totalCount: Int = 173
) {
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = "手动选择参与图标拉取的地区",
                style = MiuixTheme.textStyles.headline2,
                color = MiuixTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "至少保留一个地区",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "已选 ${selectedCount} 个地区 / 共 ${totalCount} 个地区",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
internal fun RegionPickerChunkContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    startIndex: Int = 0,
    regions: List<String> = listOf("cn", "hk", "tw", "us"),
    selectedRegions: Set<String> = setOf("cn"),
    onToggle: (String) -> Unit = {}
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val accent = if (MiuixTheme.colorScheme.background.luminance() < 0.5f) {
        Color(0xFF7EA9FF)
    } else {
        Color(0xFF3482FF)
    }
    GlassCardBox(backdrop) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            regions.forEachIndexed { offset, code ->
                if (offset > 0) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                }
                val selected = code in selectedRegions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(code) }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${startIndex + offset + 1}",
                        style = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                        color = onSurface.copy(alpha = 0.42f),
                        modifier = Modifier.width(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = IconStore.regionDisplayName(code),
                            style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.SemiBold),
                            color = onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "App Store ${code.uppercase()}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = onSurface.copy(alpha = 0.55f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    if (selected) {
                        CheckGlyph(color = accent)
                    } else {
                        Spacer(Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun RegionPickerTopButtonContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    onDone: () -> Unit = {}
) {
    GlassActionButton(
        text = "完成",
        backdrop = backdrop,
        accent = MiuixTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth(),
        onClick = onDone
    )
}

@Composable
private fun RegionOrderButton(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .size(34.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(RoundedCornerShape(10.dp))
            .background(onSurface.copy(alpha = 0.06f))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val path = Path().apply {
                if (up) {
                    moveTo(size.width * 0.22f, size.height * 0.62f)
                    lineTo(size.width * 0.5f, size.height * 0.34f)
                    lineTo(size.width * 0.78f, size.height * 0.62f)
                } else {
                    moveTo(size.width * 0.22f, size.height * 0.38f)
                    lineTo(size.width * 0.5f, size.height * 0.66f)
                    lineTo(size.width * 0.78f, size.height * 0.38f)
                }
            }
            drawPath(
                path = path,
                color = onSurface.copy(alpha = 0.78f),
                style = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Preview(name = "App Store地区优先级", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun RegionPriorityPreviewContent(backdrop: LayerBackdrop = rememberLayerBackdrop()) {
    Column {
        RegionPriorityHeaderContent(backdrop, regionCount = 3)
        Spacer(Modifier.height(12.dp))
        RegionPriorityChunkContent(
            backdrop = backdrop,
            regions = listOf("cn", "hk", "us"),
            totalCount = 3
        )
        Spacer(Modifier.height(12.dp))
        RegionPriorityFooterContent(backdrop = backdrop)
    }
}

@Preview(name = "选择App Store地区", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun RegionPickerPreviewContent(backdrop: LayerBackdrop = rememberLayerBackdrop()) {
    Column {
        RegionPickerTopButtonContent(backdrop = backdrop)
        Spacer(Modifier.height(12.dp))
        RegionPickerHeaderContent(backdrop, selectedCount = 1, totalCount = 173)
        Spacer(Modifier.height(12.dp))
        RegionPickerChunkContent(backdrop = backdrop)
    }
}

private fun previewSettingsOptions(): List<SettingsOption> = listOf(
    SettingsOption("跟随系统", "跟随系统自动切换", true, {}),
    SettingsOption("浅色", "始终使用浅色", false, {}),
    SettingsOption("深色", "始终使用深色", false, {})
)

@Preview(name = "选项列表", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
internal fun SettingsOptionsContent(
    backdrop: LayerBackdrop = rememberLayerBackdrop(),
    options: List<SettingsOption> = previewSettingsOptions()
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val accent = if (MiuixTheme.colorScheme.background.luminance() < 0.5f) {
        Color(0xFF7EA9FF)
    } else {
        Color(0xFF3482FF)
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
private fun CheckGlyph(color: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.52f)
            lineTo(size.width * 0.42f, size.height * 0.76f)
            lineTo(size.width * 0.84f, size.height * 0.26f)
        }
        drawPath(
            path = path,
            color = color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.2.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
        )
    }
}