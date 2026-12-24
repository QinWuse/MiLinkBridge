# 架构与逆向分析

本文记录 MiLink Bridge 对小米互联服务（`com.milink.service`，实测版本 `18.2.5.0`，HyperOS 4 / Android 17）的分析结论与 Hook 设计。

## 1. 两个传输方向

| 方向 | 通道 | 处理进程 | 过滤位置 |
|------|------|----------|----------|
| iPhone → 小米 | BLE ANCS（Apple Notification Center Service） | `com.milink.service.persistent` | 手机侧本地判断，可 Hook |
| 小米 → iPhone | 小米云（APNs 推送） | `com.milink.crossdeviceservice` | 手机侧本地判断 + 云端校验 |

## 2. iPhone → 小米（ANCS）

iPhone 作为 BLE 外设把系统通知通过 ANCS 推送到手机，小米互联服务读取后自行过滤并展示：

```text
AncsGattClient / AncsServiceHandler
  └─ xntc.core.handler.NotificationHandler.onReceiveData(deviceInfo, type, data)
       ├─ type=1 NotificationSource
       │    ├─ EventID==2                         → 取消通知
       │    ├─ isValidNotification(source)        → 类别/事件过滤
       │    └─ 通过后向 iPhone 请求通知正文
       └─ type=2 NotificationData
            ├─ 解析 AncsNotificationData（appIdentifier / title / message / date）
            ├─ isAppSubscribed(deviceId, appId)   → 应用订阅名单过滤
            └─ NotificationPresenter.handleNotification(data)
                 ├─ 短信 / 电话 → 专用 Handler
                 └─ 其它 → NotificationController.showNotification(data)
                      └─ createNotificationBuilder(...) → getBitmap(ctx, getIconRes(appId, ctx))
```

### 过滤点

1. **类别过滤**（`isValidNotification`）：只允许 `EventID==0`、`(eventFlag & 4)==0` 且 `categoryID ∈ {0, 1, 4}`（Other / Social / News）。邮件（category 6）、娱乐、健康、金融等类别在请求正文之前就被丢弃。
2. **订阅名单**（`isAppSubscribed`）：要求 iOS bundle id 出现在该设备的 `subscribedAppList` 中，否则直接丢弃。实测 iPhone 的订阅名单只有 `com.android.incallui`、`com.android.mms`、`com.tencent.mm`、`com.tencent.mobileqq`，而其他设备（如手表）的名单可以包含更多应用。
3. **未知应用表现**：`AppPkgId` 只识别少数内置包名，其余应用在 `NotificationController.getIconRes` 返回占位图 `circulate_icon`，没有应用名与图标。

### 模块 Hook

| 目标方法 | 处理 |
|----------|------|
| `xntc.core.handler.NotificationHandler#isValidNotification(AncsNotificationSource)` | 强制返回 `true` |
| `xntc.core.handler.NotificationHandler#isAppSubscribed(String, String)` | 强制返回 `true` |
| `NotificationPresenter#handleNotification(NotificationData)` | 展示前查询应用开关：被用户关闭的应用直接拦截（返回 `null`），否则继续原逻辑；无论展示还是拦截都写入通知历史 |

结论：ANCS 原始通知已全量到达手机，只需放行上述两个判断即可让任意 iOS 应用的通知落到小米通知栏。

### 应用开关与历史记录的数据流

界面（`io.github.qinwuse.milinkbridge` 进程）与 Hook（`com.milink.service.persistent` 进程）分属不同 UID，通过应用导出的本地 ContentProvider 通信：

```text
[UI 开关切换] → ContentResolver.update(content://io.github.qinwuse.milinkbridge.bridge/config)
                       │  （JSON：{"apps":{"<ios bundle id>":false}}）
                       ▼
[Hook 进程] BridgeClient.isAppEnabled() 同步查询 + 2 秒缓存 → 决定放行 / 拦截
                       │
                       ▼
[Hook 进程] BridgeClient.recordHistory() 异步 insert(content://.../history)
                       │
                       ▼
[UI] ContentObserver → 实时刷新统计、应用列表与历史列表
```

历史记录字段：时间、iOS bundle id、标题、正文、来源设备名、通知 UID、状态（`1` 已同步 / `0` 已拦截）；数据库最多保留最近 300 条。

### 图标解析

`NotificationController.createNotificationBuilder()` 调用 `getBitmap(ctx, getIconRes(appId, ctx))`，得到的位图同时用于通知大图标与 HyperOS 扩展字段（`hyperOs.msgProfile` / `miui.appIcon`）。

模块的 `IconHooks`：

1. 包装 `createNotificationBuilder`，把第 2 个参数（iOS bundle id）放入当前线程的 `ThreadLocal`；
2. 拦截静态方法 `getBitmap(Context, int)`，在存在 iOS bundle id 时按以下顺序解析图标：
   - `AppIconResolver.resolvePackage`：别名表 + 包名归一化（`iphone → android`、去除 `4iphone`/`4ios` 后缀）匹配小米已安装应用 → 读取启动器图标；
   - `IconStore`：查询 `https://itunes.apple.com/lookup?bundleId=<id>&country=cn`，取 `artworkUrl512` 下载并缓存；
   - `AppIconResolver.fallbackBadge`：未命中或下载中时绘制品牌色文字徽标。

## 3. 小米 → iPhone（小米云）

```text
NotifTransListenerService.onNotificationPosted(sbn)
  └─ listener.handle.NotificationHandler.handleNotificationTrans(sbn)
       ├─ isNotificationValid(sbn)
       └─ isDeviceSupported(sbn, deviceSubInfo)
            └─ iPhone 走 NotificationToCloudClient.sendMessageToCloud(..., packageName, cb)
```

过滤点：

- `isNotificationValid`：过滤分身通知、Group summary、空标题/正文等；
- `isDeviceSupported`：检查设备开关、**包名必须在订阅名单内**、且仅锁屏/息屏时流转；
- **云端校验**：实测客户端放行 `com.android.shell` 通知后，云端返回 `code=90300, reason='need subscribe Info.'`，并触发退订。只靠客户端 Hook 无法绕过服务端校验。

模块目前只对 `deviceType=11`（iPhone）强制放行 `isDeviceSupported`，并排除 `com.milink.service`/`io.github.qinwuse.milinkbridge` 自身通知以防止镜像通知被再次回发。要覆盖全部应用，后续需要把包名注册进云端订阅（尚未验证云端是否接受）或改用推送旁路（例如 Bark）。

## 4. 界面

管理界面采用 Jetpack Compose + Miuix（`top.yukonga.miuix.kmp`）重建，目标为 HyperOS 4 风格与 `miuix-glass` OS4 玻璃材质：`GlassTopAppBar` 顶栏、柔光玻璃状态卡、四个标签的悬浮 Dock（模块设置 / 手表连接 / 应用开关 / 通知历史）、Miuix `Card` 圆角卡片列表与 `Switch` 胶囊开关，弹窗使用 `OverlayDialog`；页面底部以径向渐变作为 `layerBackdrop` 采样源。所有开关、历史与状态仍通过 `data` 包的本地 ContentProvider 读写。应用行与历史行复用 `icon` 包下的图标解析逻辑：已安装应用取本地图标，未安装应用取 App Store 缓存图标或文字徽标。

## 5. 扩展作用域

除 `com.milink.service` 与 `com.xiaomi.mirror` 外，v1.1.0 起按功能拆分以下 LSPosed 作用域：

- `com.android.bluetooth`（`HfpClientHooks`）：启用 HFP Client（Hands-Free）角色连接 iPhone，处理 iPhone 来电亮屏、通话音频切到小米，并驱动 Root 侧 `HfpRelayMain` / `CallRecorderMain` 完成通话录音。
- `com.android.contacts`（`DialerHooks`）：在拨号页左上角注入当前拨号线路按钮与澎湃OS风格选择弹窗，动态列出本机 SIM 卡与 iPhone 线路。
- `com.android.mms`（`MessagingHooks`）：在「信息」会话列表注入「来自iPhone的消息」入口，与「通知类消息」并列，打开模块的 `IphoneSmsActivity` 完整短信列表。

各作用域独立装载、独立异常处理，未勾选对应作用域时仅功能不生效，不影响核心通知同步。

## 6. 稳定性约定

- 所有 Hook 在装载时单独 try/catch，失败仅记录 `[hook-fail]` 并保持系统原逻辑；
- 拦截器内部异常一律回退到 `chain.proceed()`，不向系统服务抛出；
- 图标加载失败时依次回退到 App Store 缓存、文字徽标、原始占位图；
- 图标下载限制响应大小与超时，且在后台单线程执行，不阻塞通知构建。
