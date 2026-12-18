# MiLink Bridge

把 iPhone 的通知映射到小米手机通知栏的 LSPosed 模块，解除小米澎湃互联官方的应用白名单限制，面向 HyperOS 4 / Android 14+。

![Android](https://img.shields.io/badge/Android-14%2B-3DDC84)
![LSPosed](https://img.shields.io/badge/LSPosed-API%20101%2B-3482FF)
![Version](https://img.shields.io/badge/version-0.12.0-blue)
![License](https://img.shields.io/badge/license-All%20Rights%20Reserved-lightgrey)

<img src="docs/assets/icon.png" width="96" alt="MiLink Bridge 图标" />

手机通过小米澎湃互联连接 iPhone 后，iPhone 的通知默认只能同步电话、短信等少数几个应用。本模块 Hook 互联服务内部的过滤逻辑，让**所有应用**的 iPhone 通知都能出现在小米通知栏，并按 iOS 包名自动补上对应的应用图标。同时提供 HyperOS 风格的管理界面：深色模式、运行状态、按应用开关同步、通知历史记录。

## 说明

- 本模块仅作用于小米互联服务 `com.milink.service`，修改的是**通知显示层的过滤判断**，不修改、不分发互联服务本身的代码或资源。
- **iPhone → 小米**方向已在真机验证可用，全应用通知放行与图标同步均正常。
- **小米 → iPhone**方向的客户端限制已放行，但小米云端仍会以 `90300 need subscribe Info` 拒绝白名单外的包名，因此该方向目前**无法覆盖全部应用**，属于已知限制。
- 蓝牙 ANCS 协议不提供头像/图片字段，也无法读取 iPhone 已安装应用列表；模块只能在通知到达时按 iOS bundle id 解析图标。
- 本项目仅供学习、研究与个人设备使用，请遵守当地法律法规及相关服务条款。

---

## 目录

- [功能特性](#功能特性)
- [工作原理](#工作原理)
- [兼容性](#兼容性)
- [安装](#安装)
- [使用说明](#使用说明)
- [隐私与安全](#隐私与安全)
- [构建](#构建)
- [常见问题](#常见问题)
- [项目结构](#项目结构)
- [版权与许可](#版权与许可)

---

## 功能特性

| 能力 | 说明 |
| --- | --- |
| iPhone → 小米全应用放行 | 解除 ANCS 通知类别限制（`isValidNotification`）与 iOS 应用白名单限制（`isAppSubscribed`），邮件、抖音、淘宝、闲鱼、WorkBuddy、菜鸟等任意应用均可显示 |
| 应用图标同步 | 本机已安装的应用直接读取本地图标；未安装的应用优先使用本地缓存，缺失时按 iOS 包名查询 App Store 公开接口并缓存；首次遇到时先显示文字徽标 |
| 应用图标库 | 支持中/港/台/美/日/韩/新/英/德/法十个 App Store 地区；「手动拉取图标」按钮可一次为通知历史里的应用拉取图标（已有或已导入自定义图标的会跳过）；图标按地区分文件缓存并支持跨地区回退，切换地区不会让已拉取的图标消失 |
| 自定义图标包 | 在「图标资源 › 自定义图标包」导入 ZIP 图标包：图片文件名即 iOS 包名（如 `com.tencent.xin.png`，支持 PNG/JPG/WEBP），导入后自动居中裁剪、圆角并保存到私有目录。自定义图标优先级最高，可一键清除恢复已安装应用图标/在线图标 |
| 自动拉取图标 | 「图标资源 › 自动拉取图标」开关（默认开启）：新应用出现时自动补全图标，先查询中国大陆区、再回退美国区；已有图标不会重复下载 |
| 按应用开关同步 | 为每个出现过的 iPhone 应用提供独立开关，关闭后该应用的新通知在展示前被拦截，历史仍会记录并标记「已拦截」 |
| 通知历史记录 | 记录每条 iPhone 通知的应用、时间、标题、正文摘要与同步/拦截状态，最多保留最近 300 条，支持清空 |
| 运行状态提示 | 蓝色状态卡片显示模块激活、iPhone 连接、Hook 装载情况，点击弹出完整状态详情与操作建议 |
| 深色模式 | 跟随系统 / 浅色 / 深色三档切换，偏好持久保存，完整适配深色配色 |
| HyperOS 风格界面 | 基于 Jetpack Compose 与 Miuix 组件库重建：玻璃顶栏、`miuix-glass` OS4 玻璃材质状态卡与分段标签、圆角卡片与原生胶囊开关，设置页和通知历史页均为 Compose |
| 防止回环 | 小米互联服务自身展示的镜像通知不会被再次外发 |
| 重复通知去重 | 展示前做两层比对：① 与小米本机近期通知比对（同应用、标题/正文归一化 + 字符 bigram 相似度，兼容“新消息：”前缀差异）；② 对已展示过的通知按设备、应用、通知 UID、日期与正文等字段生成 SHA-256 指纹并持久化保存。命中任一层就跳过，不重复展示也不写入历史。应用首页「通用 › 通知去重」开关可随时开启或关闭该功能（默认开启） |
| 重启重推静默 / 调试模式 | 按 iPhone 通知的原始时间戳过滤历史旧通知：MiLink 在服务重启或蓝牙重连后重推的旧通知（原始时间超过 2 分钟）默认被静默跳过，不再成批刷屏；打开「通用 › 调试模式」后则可重新展示全部通知并跳过去重，仅用于调试 |
| 后台保活 | 「通用 › 后台保活」提供 **关闭 / Root 自动保活 / 手动设置（无需 Root）** 三种选择，不强制 Root。Root 方式会请求权限，将互联服务加入电池优化白名单、允许后台运行、设为活跃待机桶，并通过 Root 守护脚本持续降低 MiLink 进程的 `oom_score_adj`，开机后自动重新应用；手动方式会弹出设置指引，并可一键打开两个应用的系统应用信息页 |
| 在线检查更新 | 「通用」开关区最底部的「检查更新」行请求 GitHub Releases API（`api.github.com/repos/QinWuse/MiLinkBridge/releases/latest`），对比版本号后弹出更新说明，可直接前往下载 APK 或打开 Release 页面 |

**不支持的范围**

- 小米 → iPhone 方向的全应用外发：云端订阅校验 `90300 need subscribe Info` 无法通过客户端 Hook 绕过。
- 同步 iPhone 通知中的好友头像：ANCS 协议无图片字段，协议层面无法获取。
- 读取 iPhone 已安装应用列表：ANCS 不暴露应用列表，仅在通知到达时提供 bundle id。
- 非 HyperOS 4 / 未安装小米澎湃互联的设备。

---

## 工作原理

```
┌────────────────────────── 小米手机 ──────────────────────────┐
│                                                              │
│  ┌────────────────────────┐      ┌────────────────────────┐  │
│  │ MiLink Bridge App      │      │ LSPosed 模块           │  │
│  │ HyperOS 管理界面       │─配置─▶│ com.milink.service     │  │
│  │ 开关 / 历史 / 地区     │Provider│ persistent 进程      │  │
│  └───────────┬────────────┘      └───────────┬────────────┘  │
│              │ 本地 SQLite / Provider          │ Hook 过滤放行 │
│              ▼                                 ▼               │
│  ┌────────────────────────┐      ┌────────────────────────┐  │
│  │ 小米通知栏             │◀─────│ 通知展示 + 图标替换    │  │
│  │ 全应用 iPhone 通知     │ 放行  │ 本地图标/App Store/徽标│  │
│  └────────────────────────┘      └───────────┬────────────┘  │
└──────────────────────────────────────────────┼───────────────┘
                                               │ 蓝牙 ANCS
                                               ▼
                              ┌────────────────────────────────┐
                              │ iPhone                         │
                              │ 系统通知 → bundle id / 标题 / 正文│
                              └────────────────────────────────┘
```

所有 Hook 只作用于 `com.milink.service`，按进程拆分：

1. **iPhone → 小米**（`com.milink.service.persistent`，ANCS 蓝牙通道）：iPhone 通过 ANCS 把通知全量推到手机，互联服务原本只放行 `EventID==0` 且 `categoryID ∈ {0,1,4}`、且 bundle id 在订阅名单内的通知。模块把 `NotificationHandler#isValidNotification` 与 `#isAppSubscribed` 强制返回 `true`，实现全应用放行。
2. **图标同步**（`com.milink.service.persistent`）：Hook `NotificationController#createNotificationBuilder` 记录当前处理的 iOS bundle id，在 `#getBitmap(Context,int)` 返回前替换为真实图标。解析优先级为：自定义图标 → 本机已安装应用图标 → App Store 官方图标（按地区缓存）→ 品牌色文字徽标兜底。
3. **应用开关与历史**（`com.milink.service.persistent`）：Hook `NotificationPresenter#handleNotification(NotificationData)`，展示前通过本地 ContentProvider 查询该应用的开关，决定放行或拦截，并把每条通知写入私有 SQLite。界面用 `ContentObserver` 实时刷新。
4. **小米 → iPhone 外发**（`com.milink.crossdeviceservice`）：Hook `listener.handle.NotificationHandler#isDeviceSupported`，对 iPhone 目标强制放行并排除自身通知防止回环；云端订阅校验仍会拒绝白名单外包名，属于已知限制。

更详细的逆向分析见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 兼容性

**验证环境**

| 项目 | 版本 |
| --- | --- |
| 手机 | 小米 MIX Flip 2（`bixi` / 2505APX7BC） |
| 系统 | HyperOS OS4.0.5.0.XOHCNXM（Android 17） |
| Root | KernelSU + LSPosed 2.2.2（libxposed API 101） |
| 小米互联服务 | `com.milink.service` 18.2.5.0 |

**其它设备**

- 理论上适用于 HyperOS 4 各机型，进程名与 iPhone 识别采用模糊匹配（`persistent` / `crossdevice` / `connectivity`），以兼容不同版本的互联服务。
- 最低 `minSdk 34`（Android 14），`compileSdk 36`。
- 互联服务的类名/混淆名随版本变化，若 Hook 未生效需按实际版本重新定位，方法见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 安装

1. **准备环境**：解锁 Bootloader，刷入 KernelSU 或 Magisk，安装适配当前 Android 版本的 LSPosed（支持 libxposed API 101，测试使用 2.2.2）。
2. **安装 APK**：从本仓库 Releases 下载 `MiLinkBridge-v<版本>.apk`，或按[构建](#构建)自行编译后安装。

> **从 v0.12.0 起**包名由 `com.qinwuse.milinkbridge` 变更为 `io.github.qinwuse.milinkbridge`（为提交到 LSPosed 官方模块仓库），并改用正式签名。若设备装过旧版，请先卸载旧版，再安装新版，并在 LSPosed 中重新启用模块、勾选作用域；旧版的应用开关与通知历史不会迁移。
3. **启用模块**：打开 LSPosed 管理器 → 模块 → 启用「MiLink Bridge」→ 作用域勾选 **小米互联服务（`com.milink.service`）**（模块清单已声明 `scope.list`，通常会自动勾选）。
4. **重启互联服务**：`adb shell am force-stop com.milink.service`，或重启手机。
5. **连接 iPhone**：手机通过澎湃互联连接 iPhone，确认状态卡片显示「已连接」。

---

## 使用说明

### 主界面

- **顶部栏与状态卡片**：Miuix 玻璃顶栏只保留标题与版本号，滚动时以渐进模糊（iOS 26 式）虚化下方内容、无硬切横线；下方玻璃状态卡片显示模块激活、iPhone 连接、Hook 装载与同步统计，点击弹出完整状态详情。
- **悬浮 Dock 栏**：柔光玻璃材质的悬浮导航栏，分为「设置（左）/ 应用开关（中）/ 通知历史（右）」三个标签，图标在上、文字在下；滑块跟随手指左右拖动切换标签（吸入最近项并回弹），也可点按切换。竖屏时悬浮在屏幕底部，横屏时自动停靠到屏幕左侧并变为竖排。
- **图标资源**（位于页面上方，通用开关之前）：自动拉取图标开关、手动拉取图标按钮（跳过已有图标）、App Store 地区选择器、自定义图标包导入/清除。
- **通用**：通知去重、调试模式两个开关，后台保活方式选择（关闭 / Root 自动 / 手动设置），「显示导航栏文字」开关（关闭后 Dock 只显示图标）、「锁定竖屏」开关（默认开启，使用本应用时禁止自动旋转；关闭后跟随系统旋转，横屏时 Dock 停靠左侧），以及最底部的「外观模式」与「检查更新」两行；通知去重开关下方附原理说明。
- **外观模式**：位于「通用」开关区最底部，点按切换「跟随系统 / 浅色模式 / 深色模式」，偏好持久保存。
- **按应用控制同步**：标题右侧是「刷新」小胶囊按钮（重新读取通知历史、应用开关与运行状态），下方列出所有出现过的 iPhone 应用，可单独开关是否同步到小米；关闭后新通知会被拦截，历史仍记录并标记「已拦截」。
- **历史**：标题右侧是「清空记录」小胶囊按钮；每条 iPhone 通知的应用、时间、标题、正文摘要与同步/拦截状态，最多展示最近 100 条（数据库保留 300 条）。
- **检查更新**：位于「通用」开关区最底部，检查 GitHub Release 并提示新版本。

界面使用 [Miuix](https://github.com/compose-miuix-ui/miuix)（Apache-2.0）的 `miuix-ui`、`miuix-glass`、`miuix-material`、`miuix-blur`、`miuix-squircle` 模块；顶部玻璃栏、状态卡片、所有设置/列表卡片、Dock 栏与弹窗均采样页面背景，呈现 HyperOS 4 柔光玻璃材质。

### App Store 地区

中国大陆 / 中国香港 / 中国台湾 / 美国 / 日本 / 韩国 / 新加坡 / 英国 / 德国 / 法国。切换地区后即时生效，图标缓存按地区分文件保存（`cacheDir/mb_icons/<bundleId>.<地区>.img`），不会互相覆盖。

显示图标时按「自定义图标 → 当前地区缓存 → 任意地区缓存」的顺序读取，因此切换地区不会让之前拉取过的菜鸟等图标消失。部分应用仅在特定地区上架（如美区独占应用），手动拉取时选对应地区即可；已有任何图标的应用不会被重复下载。

### 手动拉取与自动拉取图标

APK 不再内置第三方应用图标。点击「图标资源 › 手动拉取图标」会按当前所选的 App Store 地区，为通知历史里出现过的应用逐个拉取图标（已有缓存或已导入自定义图标的会跳过），按钮会显示进度，完成后提示新增、跳过和失败数量。也可以打开「自动拉取图标」：新出现且没有图标的应用会按 **中国大陆区 → 美国区** 的顺序自动尝试拉取；已缓存的应用直接跳过，不会产生重复请求。

### 自定义图标包

在「图标资源 › 自定义图标包」点击「导入 ZIP 图标包」，通过系统文件选择器选择 ZIP 即可。包内图片文件名（去掉扩展名）就是 iOS 包名，例如：

```
com.tencent.xin.png           → 微信
com.taobao.fleamarket.webp    → 闲鱼
icons/com.taobao.taobao4iphone.jpg
```

- 支持任意目录层级，只取文件名；支持 PNG / JPG / JPEG / WEBP。
- 导入时自动居中裁剪为正方形、缩放至不超过 512px 并做圆角处理，保存到应用私有目录 `files/custom_icons/`。
- 图标显示优先级：**自定义图标包 → 已安装应用图标 → 已下载缓存（App Store 拉取）**；Hook 进程通过 ContentProvider 读取自定义图标，导入后无需重启即可生效。
- 导入完成后会显示已导入数量，可随时点击「清除」删除全部自定义图标并恢复已安装应用图标/在线图标。

### 调试模式与重启静默

- **日常模式**（调试模式关闭、通知去重开启）：MiLink 在服务重启或蓝牙重连后会重推 iPhone 通知中心里的旧通知。模块解析 ANCS 通知的原始时间戳，超过 2 分钟的历史通知会直接跳过（日志标记 `skipped(old-repush)`，包含 `date` 与 `ageMs`），不会成批刷屏；去重指纹也不再包含重启后会变化的通知 UID，仅使用设备、应用、原始时间与内容，重连后的重复通知识别更稳定。
- **调试模式**：打开「通用 › 调试模式」后，旧通知过滤与去重都会停用，重推的全部通知都会展示，便于调试与截图。

### 检查更新

「通用」开关区最底部的「检查更新」行会连接 GitHub Releases 接口检查最新版本：有新版本时弹出更新说明，提供「前往下载」（直接打开 APK 资源链接）与「Release 页面」；已是最新版本会提示当前版本号。网络不可用时会提示失败原因。

### 后台保活

「通用 › 后台保活」点击右侧选项可选择三种状态：

- **关闭**：不做任何保活处理。
- **Root 自动保活**：会弹出 root 授权请求。授权后应用写入并启动一个轻量 Root 守护脚本，周期性地执行：
  - `cmd deviceidle whitelist +com.milink.service`（以及本应用）
  - `cmd appops set com.milink.service RUN_IN_BACKGROUND / RUN_ANY_IN_BACKGROUND allow`
  - `am set-standby-bucket com.milink.service active`
  - 将 MiLink 各进程的 `/proc/<pid>/oom_score_adj` 设为 `-900`
  关闭或切换为手动设置时会停止守护脚本并移除白名单；重启手机后若仍为 Root 模式，开机广播会自动重新应用。
- **手动设置（无需 Root）**：不需要 Root 权限，会弹出系统设置指引，并可一键打开「小米互联服务」或本应用的系统应用信息页，手动将省电策略设为无限制、允许自启动、加入电池优化白名单并在最近任务加锁。

### 刷新图标

互联服务重启时会把 iPhone 的通知重新推送一遍。如需刷新全部图标，可开关一次蓝牙：

```bash
adb shell svc bluetooth disable && sleep 3 && adb shell svc bluetooth enable
```

---

## 隐私与安全

- 模块仅作用于 `com.milink.service`，不读取、不上传任何通知正文。
- 通知历史与应用开关只保存在 MiLink Bridge 应用自己的私有数据库 `bridge.db` 中；本地导出型 ContentProvider 只服务于同机模块进程，不联网、不含账号信息。
- 图标同步只把**收到通知的 iOS 包名**发送给 Apple 公开查询接口 `itunes.apple.com`，不含通知正文、设备标识或个人信息。
- 在线检查更新只向 GitHub Releases API 发送匿名请求获取版本信息，不包含任何设备或通知数据。
- 所有 Hook 异常都会被捕获并回退到原始逻辑，避免影响系统服务稳定性。
- 关掉某个应用的同步只影响之后新到达的通知，已在通知栏里的历史通知不会被撤回。

---

## 配置文件

模块与应用通过本地 ContentProvider 共享配置与数据，URI 前缀为 `content://io.github.qinwuse.milinkbridge.bridge`：

| 路径 | 说明 |
| --- | --- |
| `/config` | 功能开关与每个 iOS 应用的同步开关、App Store 地区 |
| `/history` | 通知历史记录（最多 300 条） |
| `/status` | 模块心跳、Hook 装载情况、互联服务版本、最近通知与设备 |

界面偏好（深色模式等）保存在应用私有 `SharedPreferences`（`milinkbridge_ui`）中，不写入上述 Provider。

---

## 构建

环境：JDK 17、Android SDK Platform 37.2、Build-Tools 36.0.0；构建工具链为 Gradle 9.9.4、Android Gradle Plugin 9.5.3、Kotlin 2.5.0 与 Compose 编译器插件 2.5.0（首次构建需联网下载 Gradle 与 Maven 依赖，包括 Miuix `0.9.5-rc06`）。

```bash
# 在项目根目录创建 local.properties，指向本机 Android SDK
echo 'sdk.dir=/path/to/Android/Sdk' > local.properties

./gradlew --no-daemon :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

正式构建需要项目根目录的 `keystore.properties`（已在 `.gitignore` 中忽略），指向 release keystore 并填写别名与密码；未提供该文件时 release 产物不签名：

```properties
storeFile=../.keys/MiLinkBridge/milinkbridge-release.p12
storePassword=<your-password>
keyAlias=milinkbridge
keyPassword=<your-password>
```

Windows 下路径示例：`sdk.dir=F\:\\Sdk`。

---

## 常见问题

**Q：iPhone 的通知没有同步过来？**
1. 确认 LSPosed 中模块已启用，作用域勾选「小米互联服务（com.milink.service）」。
2. 重启互联服务或手机，确认状态卡片显示模块已激活、iPhone 已连接。
3. 查看日志：`adb logcat -s MiLinkBridge`，正常会出现 `[IN-valid] ... -> forced=true`、`[IN-subscribed] ... -> forced=true`。

**Q：通知来了但没有图标 / 图标是文字徽标？**
- 新应用首次遇到时会先显示文字徽标；点击「图标资源 › 手动拉取图标」后，或在开启自动拉取时按中国大陆 → 美国顺序查询 App Store，下一条通知或刷新后自动替换为真实图标。
- 若自动拉取已关闭，可打开「图标资源 › 自动拉取图标」，或手动点击「手动拉取图标」。
- 图标在不同 App Store 地区间会互相回退读取，不会因为切换地区而消失。

**Q：每次重启互联服务或重连蓝牙都会刷出一堆旧通知？**
- 日常模式默认按 iPhone 原始通知时间过滤：超过 2 分钟的旧通知不会展示，日志会显示 `skipped(old-repush)`。
- 如需查看重推的全量通知用于调试，打开「通用 › 调试模式」。
- 想要减少互联服务被系统杀后台，可打开「通用 › 后台保活」选择 Root 自动保活或手动设置（无需 Root）。

**Q：如何自己提供图标？**
- 在「图标资源 › 自定义图标包」导入 ZIP，文件名用 iOS 包名（如 `com.tencent.xin.png`）。自定义图标优先级最高，导入后即时生效；点击「清除」可恢复。
- 不用于自定义图标包时，未安装的应用可点击「手动拉取图标」按所选 App Store 地区拉取并缓存，或开启「自动拉取图标」（中国大陆 → 美国顺序）。

**Q：检查更新按钮提示失败？**
- 需要设备能访问 GitHub API（`api.github.com`）；网络受限时会提示对应错误。也可以直接访问项目 Release 页面下载新版 APK。

**Q：后台保活提示 Root 授权失败？**
- 确认设备已安装 KernelSU 或 Magisk 且本应用没有被拒绝授权；授权弹窗出现时需要在手机上点击允许。
- 没有 Root 也没关系：在「通用 › 后台保活」里改选「手动设置（无需 Root）」，按弹窗指引在系统设置里允许两个应用后台运行即可。
- 保活设置只影响系统对互联服务的后台限制，不修改互联服务本身。

**Q：小米通知能发到 iPhone 吗？**
- 客户端限制已放行，但小米云端会以 `90300 need subscribe Info` 拒绝白名单外的包名，该方向目前无法覆盖全部应用。

**Q：能看到抖音消息里对方的头像吗？**
- 不能。ANCS 协议的通知属性只有应用标识、标题、副标题、正文、日期与动作标签等文本字段，不含图片/头像，协议层面无法获取。

**Q：能读取 iPhone 上装了哪些应用吗？**
- 不能。ANCS 不暴露应用列表，模块只能在通知到达时拿到对应 bundle id。

**Q：状态卡片显示模块未激活？**
- 模块心跳由 Hook 进程每 30 秒写入一次，刚启用或刚重启后需等待片刻；若一直未激活，检查 LSPosed 作用域与模块是否真正加载到 `com.milink.service`。

**Q：系统更新后模块失效了？**
- 互联服务的类名/混淆名可能随版本变化，需按新版本重新定位 Hook 点，参见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 项目结构

```
MiLinkBridge/
├── app/
│   ├── build.gradle.kts                        AGP 9.5.3 / compileSdk 37.2 / Miuix 依赖 / 版本配置
│   └── src/main/
│       ├── AndroidManifest.xml                 Provider 声明 + 界面
│       ├── java/io/github/qinwuse/milinkbridge/
│       │   ├── app/
│       │   │   ├── MainActivity.kt              Compose + Miuix 主界面（设置页 / 历史页 / 弹窗）
│       │   │   ├── RootKeepAlive.java           后台保活模式、Root 守护脚本
│       │   │   ├── BootReceiver.java            开机后恢复保活
│       │   │   └── UpdateChecker.java           GitHub Release 更新检查
│       │   ├── data/
│       │   │   ├── BridgeContract.java          Provider URI 与列定义
│       │   │   └── BridgeProvider.java          配置 + 历史 + 自定义图标 Provider
│       │   ├── icon/
│       │   │   ├── AppIconResolver.java         iOS → Android 映射、徽标兜底
│       │   │   ├── IconPackImporter.java        ZIP 自定义图标包导入与存储
│       │   │   └── IconStore.java               自定义图标、缓存与 App Store 查询
│       │   └── xposed/
│       │       ├── BridgeModule.java            模块入口，按进程装载 Hook
│       │       ├── BridgeConfig.java            功能开关
│       │       ├── BridgeClient.java            读取开关、写入历史的进程间客户端
│       │       ├── NotificationDedup.java       去重指纹与相似度比对
│       │       ├── ObserveHooks.java            IN/OUT 放行、应用开关与历史 Hook
│       │       └── IconHooks.java               图标替换 Hook
│       ├── res/                                 图标与配色资源（含深色模式配色）
│       └── resources/META-INF/xposed/           module.prop / scope.list / java_init.list
├── docs/
│   ├── ARCHITECTURE.md                         逆向分析与 Hook 设计
│   └── assets/icon.png                         应用图标
├── CHANGELOG.md
├── LICENSE
└── README.md
```

---

## 版权与许可

Copyright (c) 2026 **QinWuse**. All rights reserved.

本仓库采用「保留所有权利」许可：欢迎阅读与学习，官方 APK 可自由下载安装在自己的设备上；**未经作者书面许可，不得复制、修改、再分发源代码或编译产物，不得改名后冒名发布，不得用于商业用途**。详见 [LICENSE](LICENSE)。

本项目按“现状”提供，不附带任何担保；使用产生的一切后果由使用者自行承担。
