# MiLink Bridge

**让 iPhone 的通知不受应用白名单限制地出现在小米 HyperOS 手机上，并同步对应的应用图标。**

一个面向小米澎湃互联（`com.milink.service`）的 LSPosed 模块。它通过 Hook 小米互联服务内部的过滤逻辑，解除「iPhone → 小米」方向上的通知类别限制和 4 应用订阅名单限制，同时按 iOS 包名自动匹配/下载应用图标，让镜像通知在小米通知栏里看起来和原生通知一样。

> 当前版本：**v0.5.0**。仅建议在本人名下的设备上自用，详见 [免责声明](#免责声明)。

---

## 功能特性

| 功能 | 状态 | 说明 |
|------|------|------|
| iPhone → 小米：全应用通知放行 | ✅ 已完成 | 解除 ANCS 通知的类别限制（`isValidNotification`）和 iOS 应用订阅名单（`isAppSubscribed`），邮件、抖音、淘宝、闲鱼、WorkBuddy、菜鸟等非四类应用均可显示 |
| 应用图标同步 | ✅ 已完成 | 小米本机已安装的应用直接读取本地图标；未安装的应用按 iOS 包名查询 App Store 公开接口并缓存官方图标；首次遇到时临时显示文字徽标 |
| 防止自转发回环 | ✅ 已完成 | 小米互联服务自己展示的镜像通知不会被再次外发 |
| 小米 → iPhone：解除客户端限制 | ⚠️ 部分可用 | 客户端已放行 iPhone 目标的订阅名单与锁屏限制，但小米云端仍会以 `90300 need subscribe Info` 拒绝白名单外包名，需后续云端订阅注册或推送旁路 |
| 读取 iOS 已安装应用列表 | ❌ 不支持 | 蓝牙 ANCS 协议不会暴露 iPhone 应用列表，只会在通知到达时提供对应应用的 bundle id |

## 已实测的应用

iPhone → 小米方向已在真机验证可正常显示并同步图标：

- 系统应用：邮件、电话
- 第三方应用：WorkBuddy、抖音、淘宝、闲鱼、QQ、网易有道词典、彩云天气、麦当劳、肯德基、沃尔玛、菜鸟等

## 兼容性

- **测试环境**：Xiaomi MIX Flip 2，HyperOS 4.0.5.0（Android 17），小米互联服务 `18.2.5.0`
- **运行条件**：已解锁 BL 并安装 KernelSU / Magisk + LSPosed（支持 libxposed API 101 的版本，测试使用 LSPosed 2.2.2）
- **要求**：`compileSdk 36`、`minSdk 34`（Android 14+）
- 小米互联服务的类名/混淆名随版本变化，其他 ROM 版本可能需要重新定位 Hook 点（见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)）

## 工作原理

所有 Hook 只作用于 `com.milink.service`，按进程拆分：

### 1. iPhone → 小米（`com.milink.service.persistent`，ANCS 蓝牙通道）

iPhone 通过 ANCS 协议把系统通知全量推到手机，小米互联服务在本地过滤：

| Hook 目标 | 原始行为 | 模块处理 |
|-----------|----------|----------|
| `com.xiaomi.dist.xntc.core.handler.NotificationHandler#isValidNotification` | 仅放行 `EventID==0` 且 `categoryID ∈ {0,1,4}` | 强制返回 `true` |
| `com.xiaomi.dist.xntc.core.handler.NotificationHandler#isAppSubscribed` | 仅放行订阅名单内的 iOS bundle id | 强制返回 `true` |

### 2. 图标同步（`com.milink.service.persistent`）

| Hook 目标 | 作用 |
|-----------|------|
| `NotificationController#createNotificationBuilder` | 记录当前线程正在处理的 iOS bundle id |
| `NotificationController#getBitmap(Context, int)` | 替换返回的图标位图 |

图标解析优先级：

1. **小米本机已安装的应用** → `PackageManager.getApplicationIcon` 读取本地图标。内置 iOS → Android 包名别名表与归一化规则（`iphone → android`、去除 `4iphone` 后缀等）。
2. **未安装的应用** → 用 iOS bundle id 查询 `itunes.apple.com/lookup?bundleId=<id>&country=cn`，下载 `artworkUrl512` 官方图标并缓存到 MiLink 的私有缓存目录 `cacheDir/mb_icons/<bundleId>.img`。
3. **首次遇到（下载中）或下载失败** → 本地绘制品牌色文字徽标兜底，下一次通知或重推后自动替换为真实图标。

### 3. 小米 → iPhone 外发（`com.milink.crossdeviceservice`）

- `listener.handle.NotificationHandler#isDeviceSupported`：仅对 `deviceType=11`（iPhone）强制返回 `true`，绕过订阅名单与锁屏限制；排除 `com.milink.service` / `com.qinwuse.milinkbridge` 自身通知。
- 云端回包 `90300` 仍会退订白名单外的包名，因此该方向的原生通道目前无法覆盖全部应用。

更详细的逆向分析见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 构建

环境要求：JDK 17、Android SDK Platform 36 与 Build-Tools 36。

```bash
# 在仓库根目录创建 local.properties，指向本机 Android SDK
echo 'sdk.dir=/path/to/Android/Sdk' > local.properties

./gradlew --no-daemon :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

Windows 下路径示例：`sdk.dir=F\:\\Sdk`。

## 安装与使用

1. `adb install -r app/build/outputs/apk/debug/app-debug.apk`
2. 在 LSPosed 管理器中启用 **MiLink Bridge**，确认作用域包含 `com.milink.service`
3. 重启小米互联服务或重启手机：`adb shell am force-stop com.milink.service`
4. 如需让 iPhone 重发全部已有通知来刷新图标，可开关一次蓝牙：
   ```bash
   adb shell svc bluetooth disable && sleep 3 && adb shell svc bluetooth enable
   ```
5. 查看日志：
   ```bash
   adb logcat -s MiLinkBridge
   ```

### 日志字段

| 前缀 | 含义 |
|------|------|
| `[IN-valid]` | iPhone 通知类别/事件校验结果，`-> forced=true` 表示被模块放行 |
| `[IN-subscribed]` | iOS 应用是否在订阅名单，`-> forced=true` 表示被模块放行 |
| `[icon]` | 图标解析结果：`<iOS包名> -> <Android包名>` / `-> appstore` / `-> badge(应用名)` |
| `OUT-post` / `OUT-valid` / `OUT-device` | 小米 → iPhone 外发链路的观测日志 |
| `fetch failed` | App Store 图标查询或下载失败（会继续使用文字徽标） |

## 隐私与安全

- 模块仅作用于 `com.milink.service`，不读取、不上传任何通知内容。
- 图标同步只会把**收到通知的 iOS 包名**发送给 Apple 的公开查询接口 `itunes.apple.com`，不包含通知正文、设备标识或任何个人信息。
- 下载的图标缓存位于小米互联服务自己的私有缓存目录中。
- 所有 Hook 异常都会被捕获并回退到原始逻辑，避免影响系统服务稳定性。

## 项目结构

```
MiLinkBridge/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/qinwuse/milinkbridge/
│       │   ├── app/MainActivity.java             # 模块状态与使用说明页
│       │   └── xposed/
│       │       ├── BridgeModule.java             # 模块入口，按进程装载 Hook
│       │       ├── BridgeConfig.java             # 功能开关
│       │       ├── ObserveHooks.java             # IN/OUT 方向放行与观测 Hook
│       │       ├── IconHooks.java                # 图标替换 Hook
│       │       ├── AppIconResolver.java          # iOS → Android 应用映射与徽标兜底
│       │       └── IconStore.java                # App Store 图标查询与缓存
│       └── resources/META-INF/xposed/            # module.prop / scope.list / java_init.list
├── docs/ARCHITECTURE.md                          # 逆向分析与 Hook 设计
├── CHANGELOG.md
├── LICENSE
└── README.md
```

## 更新日志

见 [CHANGELOG.md](CHANGELOG.md)。

## 致谢

- [libxposed](https://github.com/libxposed/api)（Apache-2.0）：模块使用的 Xposed API
- [LSPosed](https://github.com/LSPosed/LSPosed)：模块运行框架
- 社区中公开讨论并探索小米互联通知流转限制的项目（HyperFlow、HyperConnectToolkit 等）提供了问题背景与思路参考；**MiLink Bridge 为独立实现，不包含、不依赖上述项目的任何代码**。

## 免责声明

- 本项目仅用于设备所有者在自己名下的手机之间同步通知，提升跨生态使用体验。
- 本项目通过逆向分析实现互操作性，未修改、未分发小米互联服务的任何代码或资源。
- 解除官方限制可能违反小米互联服务的用户条款，系统更新后可能失效或产生兼容性问题，请自行评估风险。
- 项目按「现状」提供，不附带任何明示或暗示的担保；因使用本模块造成的设备问题、数据丢失或账号风险由使用者自行承担。
- 请勿将本模块用于监控他人设备或任何侵犯隐私的用途。

## 许可证

[MIT](LICENSE)
