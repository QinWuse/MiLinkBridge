# MiLink Bridge

把 iPhone 的通知映射到小米手机通知栏的 LSPosed 模块，解除小米澎湃互联官方的应用白名单限制，并提供 iPhone 通话接力、通话自动录音、iPhone 短信同步、iPhone / Apple Watch 独立连接守护与 HyperOS 风格管理界面，面向 HyperOS 4 / Android 14+。

![Android](https://img.shields.io/badge/Android-14%2B-3DDC84)
![LSPosed](https://img.shields.io/badge/LSPosed-API%20101%2B-3482FF)
![Version](https://img.shields.io/badge/version-1.1.6-blue)
![License](https://img.shields.io/badge/license-All%20Rights%20Reserved-lightgrey)

<img src="docs/assets/icon.png" width="96" alt="MiLink Bridge 图标" />

手机通过小米澎湃互联连接 iPhone 后，iPhone 的通知默认只能同步电话、短信等少数几个应用。本模块 Hook 互联服务内部的过滤逻辑，让**所有应用**的 iPhone 通知都能出现在小米通知栏，并按 iOS 包名自动补上对应的应用图标和名称。同时提供 HyperOS 风格的管理界面：四栏柔光玻璃 Dock、独立手表连接页、按应用开关同步、可筛选的通知历史，以及 iPhone 通话接力与拨号线路切换、通话自动录音、iPhone 短信同步和全套连接守护设置。

## 说明

- 模块按作用域分别 Hook `com.milink.service`（通知、图标与名称同步）、`com.xiaomi.mi_connect_service`（小米平板伪装成手机以解锁通知同步）、`com.xiaomi.mirror`（折叠内屏）、`com.android.bluetooth`（iPhone HFP 通话接力与录音）、`com.android.contacts`（拨号页线路选择器）与 `com.android.mms`（信息列表「来自iPhone的消息」入口），修改的是展示层、通话与短信入口逻辑，不修改、不分发这些系统应用与互联服务本身的代码或资源。
- **iPhone → 小米**方向已在真机验证可用，全应用通知放行与图标同步均正常。
- **小米 → iPhone**方向的客户端限制已放行，但小米云端仍会以 `90300 need subscribe Info` 拒绝白名单外的包名，因此该方向目前**无法覆盖全部应用**，属于已知限制。
- 蓝牙 ANCS 协议不提供头像/图片字段，也无法读取 iPhone 已安装应用列表；模块只能在通知到达时按 iOS bundle id 解析图标与名称。
- 本项目仅供学习、研究与个人设备使用，请遵守当地法律法规及相关服务条款。

---

## 界面预览

**浅色模式**

| 模块设置 | 手表连接 | 应用开关 | 通知历史 |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screenshots/home_light.png" width="170" /> | <img src="docs/assets/screenshots/watch_light.png" width="170" /> | <img src="docs/assets/screenshots/apps_light.png" width="170" /> | <img src="docs/assets/screenshots/history_light.png" width="170" /> |

**连接状态常驻通知**

| 通知栏常驻通知 |
| :---: |
| <img src="docs/assets/screenshots/status_notification.png" width="235" /> |

> 截图中的通知历史、连接状态与设备型号均为演示用的模拟数据，不含任何真实通知或设备隐私信息；深色、浅色模式均随系统外观自动切换。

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
| iPhone → 小米全应用放行 | 解除 ANCS 通知类别限制（`isValidNotification`）与 iOS 应用白名单限制（`isAppSubscribed`），邮件、抖音、淘宝、闲鱼、菜鸟等任意应用均可显示 |
| 应用图标同步 | 本机已安装的应用直接读取本地图标；未安装的应用优先使用本地缓存，缺失时按 iOS 包名查询 App Store 公开接口并缓存；新应用首次通知前会提前预下载并短暂等待，首次推送即可显示真实图标 |
| 应用名称同步 | 通知与应用列表里的名称优先取 App Store 的官方名称，其次为内置核对表、已安装应用名；不再出现「APP」「Rider」「Discover」这类包名末段误判 |
| App Store 图标库 | 默认仅启用中国大陆(App Store CN)，其余 172 个地区默认不添加；可在「App Store地区优先级」中手动勾选添加，再按顺序依次尝试，前一个地区未上架或拉取失败时自动回退下一个；「手动拉取图标」可一次为历史里的应用补齐图标（已有或已导入自定义图标的会跳过）；图标按地区分文件缓存并支持跨地区回退 |
| 自定义图标包 | 导入 ZIP 图标包，图片文件名即 iOS 包名（如 `com.tencent.xin.png`，支持 PNG/JPG/WEBP），自动居中裁剪、圆角并保存到私有目录；自定义图标优先级最高 |
| 自动拉取图标 | 新应用出现时按已添加的「App Store地区优先级」依次尝试补全图标，已有图标不会重复下载；首次通知最多等待 5 秒以优先显示真实图标 |
| 按应用开关同步 | 为每个出现过的 iPhone 应用提供独立开关，关闭后该应用的新通知在展示前被拦截，历史仍会记录并标记「已拦截」；「小米互联服务」固定显示并默认关闭，避免通知在两台设备间反复横跳，可按需手动开启 |
| 通知历史记录 | 记录应用、时间、标题、正文摘要与同步/拦截状态；支持按时间（全部 / 今天 / 近 3 天 / 近 7 天 / 近 15 天 / 自定义分钟或小时）与按应用名称筛选，可一键清空 |
| 本地保存策略 | 「本地保存通知记录」可设置 1–30 天或永久保存（默认 30 天），超期记录在读写时自动清理，总量上限 300 条 |
| 通知标题设备名称 | 自定义通知标题竖线后显示的设备名（如统一改成「iPhone」），留空则跟随真实设备名；修改后新到达的通知立即生效 |
| 发送测试通知 | 在互联服务进程内直接模拟一条 iPhone 入站通知，不经过 iPhone 即可预览通知样式、图标与标题中的设备名称 |
| 连接守护与状态常驻通知 | iPhone 与 Apple Watch 拥有独立连接守护和检测间隔；通知栏常驻显示连接状态，可自定义通知标题及设备显示名称，并支持状态改变通知与测试通知；Apple Watch 拥有独立页面和总开关，关闭后状态卡、通知栏与相关选项不再显示 Apple Watch |
| iPhone 通话接力与拨号线路 | 小米手机作为蓝牙免提设备连接 iPhone，iPhone 来电时亮屏显示通话界面；小米拨号页左上角提供当前拨号线路按钮，澎湃OS风格弹窗可在本机 SIM 卡与 iPhone 之间切换；双卡时 iPhone 动态作为额外线路加入，不占用卡槽 |
| iPhone 通话自动录音 | 经 iPhone 线路通话并切到小米接听后自动录音，保存到「音乐/MiLinkBridge通话录音」；需在模块设置中开启并授予 Root，全程使用 iPhone 听筒时无法录制双方声音 |
| iPhone 短信同步 | iPhone 收到的短信同步写入系统短信；「信息」列表新增带苹果图标的「来自iPhone的消息」入口，与「通知类消息」并列，点开为完整的 iPhone 短信列表 |
| 悬浮 Dock 栏 | 柔光玻璃悬浮导航：模块设置 / 手表连接 / 应用开关 / 通知历史，图标在上、文字在下，可拖动滑块切换；图标下方文字可一键隐藏；手机竖屏停靠底部，横屏与平板停靠左侧；内外统一 28dp 圆角 |
| 状态卡片 | 顶部卡片显示模块运行状态、更新时间、当前 iPhone 型号与同步状态、Apple Watch 型号与连接状态，以及今日同步 / 记录应用 / 已拦截统计；应用开关与通知历史使用小米互联服务内置 iPhone 图标的独立同步卡片 |
| 模块界面与通知图标 | 「模块界面」管理外观模式、显示导航栏文字、锁定竖屏与 APP 背景；「通知图标」管理自动拉取图标、App Store 地区优先级、自定义图标包与「手动拉取图标」按钮 |
| 更多功能 | 归类放置「折叠屏桌面」与「平板解锁互联」；调试模式开关默认隐藏，连续点击首页标题栏 5 次后显示 |
| 反馈 QQ 群 | 在「酷安主页」下方点击「欢迎加入反馈Q群1132756664」，可直接跳转至 QQ 群资料与申请加群页面 |
| Root 权限适配 | 需要 Root 的功能在无权限时自动置灰，点击提示“需要Root权限”；获取权限后自动恢复可用 |
| 防止回环 | 小米互联服务自身展示的镜像通知不会被再次外发 |
| 重复通知去重 | 展示前做两层比对：① 与小米本机近期通知比对（同应用、标题/正文归一化 + 字符 bigram 相似度）；② 对已展示过的通知按设备、应用、通知 UID、日期与正文生成 SHA-256 指纹并持久化。命中任一层即跳过 |
| 重启重推静默 / 调试模式 | MiLink 在服务重启或蓝牙重连后会重推旧通知，原始时间超过 2 分钟的默认静默跳过；打开「调试模式」后全部展示并跳过去重 |
| 后台保活 | 关闭 / 自动保活（Root模式）/ 手动设置（无需 Root）三选一：Root 模式会加电池白名单、活跃待机桶并持续降低 `oom_score_adj`；手动方式提供一键跳转系统设置的引导 |
| 在线检查更新 | 启动时自动检查版本并支持手动检查；发现新版本时展示更新说明并可直接在应用内下载安装，支持 GitHub 主站、镜像仓库与国内镜像 |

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

Hook 按作用域与进程拆分：

1. **iPhone → 小米**（`com.milink.service.persistent`，ANCS 蓝牙通道）：iPhone 通过 ANCS 把通知全量推到手机，互联服务原本只放行 `EventID==0` 且 `categoryID ∈ {0,1,4}`、且 bundle id 在订阅名单内的通知。模块把 `NotificationHandler#isValidNotification` 与 `#isAppSubscribed` 强制返回 `true`，实现全应用放行。
2. **图标与名称同步**（`com.milink.service.persistent`）：Hook `NotificationController#createNotificationBuilder` 记录当前处理的 iOS bundle id，在 `#getBitmap(Context,int)` 返回前替换为真实图标。图标优先级为「自定义图标 → App Store 缓存 → 本机已安装应用图标 → 在线拉取 → 品牌色文字徽标」；名称优先级为「App Store 名称缓存 → 内置核对名 → 已安装应用名 → 包名启发」。
3. **应用开关、历史与测试通知**（`com.milink.service.persistent`）：Hook `NotificationPresenter#handleNotification(NotificationData)`，展示前通过本地 ContentProvider 查询该应用的开关，决定放行或拦截，并把每条通知写入私有 SQLite；同一进程内注册广播接收器，接收应用发来的「发送测试通知」请求并直接构造一条 iPhone 通知展示。
4. **小米 → iPhone 外发**（`com.milink.crossdeviceservice`）：Hook `listener.handle.NotificationHandler#isDeviceSupported`，对 iPhone 目标强制放行并排除自身通知防止回环；云端订阅校验仍会拒绝白名单外包名，属于已知限制。
5. **折叠内屏互通**（`com.xiaomi.mirror`，需手动勾选作用域）：仅在开启开关且命中 MIX Flip 设备时生效，其余情况下不装载任何逻辑。
6. **iPhone 通话接力与自动录音**（`com.android.bluetooth`，需手动勾选作用域）：启用 HFP Client（Hands-Free）角色连接 iPhone，支持 iPhone 来电亮屏、通话音频切到小米，并在通话经小米音频时由 Root 侧录音守护录制双方声音；通话守护始终运行以协助 HFP 音频路由，未开启自动录音时仅不写入录音文件。
7. **拨号线路选择**（`com.android.contacts`，需手动勾选作用域）：在系统拨号页左上角注入当前拨号线路按钮，动态列出本机 SIM 卡与 iPhone 线路，通过澎湃OS风格弹窗切换拨出方式。
8. **iPhone 短信列表入口**（`com.android.mms`，需手动勾选作用域）：在系统「信息」会话列表注入「来自iPhone的消息」入口，与「通知类消息」并列，集中展示已写入系统短信的 iPhone 短信。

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
| 应用版本 | v1.1.6（versionCode 44） |

**其它设备**

- 理论上适用于 HyperOS 4 各机型，进程名与 iPhone 识别采用模糊匹配（`persistent` / `crossdevice` / `connectivity`），以兼容不同版本的互联服务。
- 最低 `minSdk 34`（Android 14），`compileSdk 37.2`。
- 互联服务的类名/混淆名随版本变化，若 Hook 未生效需按实际版本重新定位，方法见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 安装

1. **准备环境**：解锁 Bootloader，刷入 KernelSU 或 Magisk，安装适配当前 Android 版本的 LSPosed（支持 libxposed API 101，测试使用 2.2.2）。
2. **安装 APK**：从本仓库 Releases 下载 `MiLinkBridge-v<版本>.apk`，或按[构建](#构建)自行编译后安装。

> **从 v0.12.0 起**包名由 `com.qinwuse.milinkbridge` 变更为 `io.github.qinwuse.milinkbridge`（为提交到 LSPosed 官方模块仓库），并改用正式签名。若设备装过旧版，请先卸载旧版，再安装新版，并在 LSPosed 中重新启用模块、勾选作用域；旧版的应用开关与通知历史不会迁移。
3. **启用模块**：打开 LSPosed 管理器 → 模块 → 启用「MiLink Bridge」→ 作用域勾选 **小米互联服务（`com.milink.service`）**、**妙享桌面（`com.xiaomi.mirror`）**、**蓝牙（`com.android.bluetooth`）**、**联系人/拨号（`com.android.contacts`）** 与 **信息（`com.android.mms`）**（模块清单已声明 `scope.list`，通常会自动勾选；从旧版本覆盖升级后请确认新增的蓝牙、联系人与信息作用域已勾选）。
4. **重启互联服务**：`adb shell am force-stop com.milink.service`，或重启手机。
5. **连接 iPhone**：手机通过澎湃互联连接 iPhone，确认状态卡片显示「正在同步通知」。

---

## 使用说明

### 主界面

- **顶部栏与状态卡片**：Miuix 玻璃顶栏只保留标题与版本号（`v1.1.6 (0044)`），滚动时渐进模糊下方内容；连续点击顶栏标题 5 次会显示隐藏的调试模式开关并提示「调试模式开关已显示」。状态卡片依次显示「模块运行中」（绿色指示灯）、更新时间、「iPhone 型号 · 正在同步通知」（未连接时显示「iPhone未连接」并整行标红）、「Apple Watch 型号 · 正在同步通知 / 未连接」；关闭 Apple Watch 功能后不再显示手表行。
- **悬浮 Dock 栏**：柔光玻璃材质的悬浮导航，分为「模块设置」「手表连接」「应用开关」「通知历史」四个等宽标签，图标在上、文字在下；滑块可按住左右拖动切换，也可直接点按。打开应用默认停在「模块设置」。手机竖屏时悬浮在屏幕底部，横屏与平板自动停靠到屏幕左侧并变为竖排。
- **模块设置**：分为「通知图标」「通知偏好」「后台保活」「通话扩展」「短信扩展」「模块界面」六项入口，采用统一的渐变圆角线形图标；「手动拉取图标」整合在「通知图标」页面内；「更多功能」归类集中放置「折叠屏桌面」与「平板解锁互联」，高级与关于项保持独立。调试模式卡片默认隐藏，连续点击首页标题栏 5 次后显示并提示「调试模式开关已显示」。「通话扩展」提供「电话应用左上角选择呼叫方」开关、可直接选择的「当前默认拨号线路」（自动优先iPhone、iPhone、本机SIM卡或指定SIM卡）与「iPhone通话自动录音」；「短信扩展」提供「同步iPhone短信到系统短信」与「测试iPhone短信入库」。
- **应用开关与通知历史**：顶部使用小米互联服务内置 iPhone 图标的同步卡片，显示同步状态、当前 iPhone 型号以及今日同步 / 记录应用 / 已拦截统计。

### 图标资源

- **App Store 图标库**：按 iOS 包名从 App Store 下载官方图标并保存在本机；提供「自动拉取图标」开关与「手动拉取图标」按钮，以及可自定义顺序的「App Store地区优先级」。
- **自定义图标包**：导入 ZIP 图标包，图片文件名即 iOS 包名（如 `com.tencent.xin.png`），支持 PNG/JPG/WEBP；导入后自动居中裁剪、圆角并保存到 `files/custom_icons/`，优先于已安装应用图标与在线图标，可一键清除。

### App Store 地区优先级

默认仅启用中国大陆(CN)，其余 172 个 App Store 地区默认不添加。进入「模块设置 › 通知图标 › App Store地区优先级」后，可点击「选择App Store地区」手动勾选需要的地区；取消勾选会从优先级列表移除，至少保留一个地区。已添加的地区可用上下箭头调整顺序，或点击「恢复默认（仅中国大陆）」一键重置。

拉取图标时只按当前已添加地区的顺序逐个查询，前一个地区未上架或拉取失败时自动尝试下一个。同一份优先级同时用于自动拉取图标、手动拉取图标和历史应用名称查询；图标缓存按地区分文件保存（`cacheDir/mb_icons/<bundleId>.<地区>.img`），读取时按「自定义图标 → 优先地区缓存 → 任意地区缓存」回退，调整顺序不会让已拉取的图标消失。新应用首次通知到达前会先在互联服务进程内预下载图标，并最多等待 5 秒，避免首次推送没有图标。

### 通知与记录

- **通知去重**：跳过本机已有的相同通知与重复推送的通知，默认开启。
- **本地保存通知记录**：设置通知记录在本机保存的天数（1–30 天），也可改为永久保存；默认 30 天。
- **通知标题中的设备名称**：自定义通知标题竖线后显示的设备名，例如统一显示为「iPhone」；留空则跟随真实设备名。弹窗内提供预览。
- **连接状态常驻通知**：在通知栏常驻显示 iPhone 与 Apple Watch 的连接状态，两行分别展示手机与手表；支持自定义常驻通知标题以及 iPhone、Apple Watch 显示名称，手表优先显示完整型号（含蜂窝版）。关闭 Apple Watch 总开关后，常驻通知只保留 iPhone 状态。
- **发送测试通知**：不经过 iPhone，直接在互联服务进程内模拟一条入站通知，用于预览通知样式、图标与标题中的设备名称。
- **通知历史**：左侧时间筛选支持全部 / 今天 / 近 3 天 / 近 7 天 / 近 15 天与「自定义…」（按分钟或小时填写，最长 15 天），右侧输入框按应用名称筛选；标题右侧「清空记录」可一键清空。

### 手表连接

- **Apple Watch 功能总开关**：位于页面顶部；关闭后状态卡与通知栏不再显示 Apple Watch，Apple Watch 相关选项统一置灰并停用。
- **Apple Watch 连接守护（需 Root）**：通过 L2CAP_LE 检测 Apple Watch 断连并自动尝试恢复，支持独立的「检测间隔」与「Apple Watch 连接状态改变通知」（四种通知模式）。
- **型号与图标**：卡片使用小米互联服务内置的 Series / SE / Ultra 手表图标，显示当前手表完整型号、尺寸与连接状态；支持自定义 Apple Watch 设备名称（仅影响常驻通知显示）和测试 Apple Watch 通知。

### 通话

- **iPhone 通话接力**：小米手机作为蓝牙免提设备连接 iPhone，iPhone 来电时小米亮屏显示通话界面；通话时可把音频切到小米接听。
- **拨号线路切换**：系统拨号页左上角常驻显示当前拨号线路按钮，点开为澎湃OS风格弹窗，可切换本机 SIM 卡或 iPhone 拨出；插有两张 SIM 卡时 iPhone 作为额外线路动态加入，不占用卡槽。
- **iPhone 通话自动录音（需 Root）**：开启后，经 iPhone 线路拨出或接通并切到小米音频时自动录音，挂断后保存到「音乐/MiLinkBridge通话录音」；全程使用 iPhone 听筒时无法录制双方声音。

### 短信

- **同步 iPhone 短信到系统短信（需 Root）**：将 iPhone 收到的短信写入系统「信息」收件箱；系统「信息」列表新增带苹果图标的「来自iPhone的消息」入口，与「通知类消息」并列，点开为完整的 iPhone 短信列表。
- **测试iPhone短信入库**：模拟一条来自 iPhone 的短信，验证系统「信息」收件箱同步与入口是否正常。

### 模块界面

- **外观模式**：跟随系统 / 浅色模式 / 深色模式，偏好持久保存。
- **显示导航栏文字**：控制 Dock 图标下方是否显示文字，关闭后只显示图标。
- **锁定竖屏**：默认开启，使用本应用时禁止自动旋转；关闭后跟随系统旋转，横屏时 Dock 停靠左侧。
- **APP背景**：支持默认、自选图片、纯白（浅色界面）与纯黑（深色界面）四种背景策略。
- **检查更新**：请求 GitHub Releases 接口对比版本，有新版本时展示更新说明并可直接下载 APK。

### 折叠屏桌面

单独位于模块设置页的卡片：与 iPhone 互通桌面时，合盖后自动切到内屏桌面继续显示，展开或断开后恢复。仅限 MIX Flip 系列可用，普通设备及 Fold 请谨慎开启；需在 LSPosed 中为模块勾选「妙享桌面」作用域。

### 后台保活

「后台保活」点右侧选项可选择三种状态：

- **关闭**：不做任何保活处理。
- **自动保活（Root模式）**：需要 Root 权限；授权后写入并启动轻量 Root 守护脚本，周期性执行电池白名单、`RUN_IN_BACKGROUND`、活跃待机桶与 `oom_score_adj = -900`，开机后自动重新应用。设置页的当前状态显示为「Root模式」。
- **手动设置（无需 Root）**：弹出系统设置指引，可一键打开「小米互联服务」或本应用的系统应用信息页，手动将省电策略设为无限制、允许自启动并加入电池优化白名单。

### 实验性功能

- **iPhone 蓝牙自动重连（连接守护，需 Root）**：检测断开时自动唤醒互联服务并尝试恢复。可分别开关「重启互联服务」「关开蓝牙」（前两步无效时关闭再打开蓝牙，会短暂断开其他蓝牙设备）与「通话时暂停」；「检测间隔」可选实时监测 / 1 / 2 / 5 分钟；「iPhone 连接状态通知」可选不通知 / 断开时通知 / 恢复时通知 / 断开和恢复时都通知。关闭时持续检测到断开、恢复仍失败后才会发出「连接断开，自动恢复未成功」；若期间已重新连上则不再提醒。
- **调试模式**：开关默认隐藏，连续点击首页标题栏 5 次后显示并提示「调试模式开关已显示」；开启后重连时重新显示 iPhone 当前全部通知并跳过去重，仅用于排查通知问题，日常使用建议关闭。
- 无 Root 权限时，连接守护、通话自动录音、短信同步等依赖 Root 的开关会自动置灰，点击提示“需要Root权限”。

### 刷新图标

互联服务重启时会把 iPhone 的通知重新推送一遍。如需刷新全部图标，可开关一次蓝牙：

```bash
adb shell svc bluetooth disable && sleep 3 && adb shell svc bluetooth enable
```

---

## 隐私与安全

- 模块按作用域分别作用于 `com.milink.service`、`com.xiaomi.mirror`、`com.android.bluetooth`、`com.android.contacts` 与 `com.android.mms`，不读取、不上传任何通知正文；通话录音文件仅保存在本机「音乐/MiLinkBridge通话录音」。
- 通知历史与应用开关只保存在 MiLink Bridge 应用自己的私有数据库 `bridge.db` 中；本地 ContentProvider 只服务于同机模块进程，不联网、不含账号信息。
- 图标与名称同步只把**收到通知的 iOS 包名**发送给 Apple 公开查询接口 `itunes.apple.com`，不含通知正文、设备标识或个人信息。
- 在线检查更新只向 GitHub Releases API 发送匿名请求获取版本信息，不包含任何设备或通知数据。
- 所有 Hook 异常都会被捕获并回退到原始逻辑，避免影响系统服务稳定性。
- 关掉某个应用的同步只影响之后新到达的通知，已在通知栏里的历史通知不会被撤回。

---

## 数据接口

模块与应用通过本地 ContentProvider 共享配置与数据，URI 前缀为 `content://io.github.qinwuse.milinkbridge.bridge`：

| 路径 | 说明 |
| --- | --- |
| `/config` | 功能开关、每个 iOS 应用的同步开关、App Store 地区优先级、通知标题设备名称 |
| `/history` | 通知历史记录（默认保留 30 天、最多 300 条；永久保存时不限条数） |
| `/status` | 模块心跳、Hook 装载情况、互联服务版本、最近通知与设备 |
| `/sms_pending` | iPhone 短信待写入系统收件箱的记录 |
| `/iphone_sms` | 已写入系统短信并用于「来自iPhone的消息」列表展示的记录 |

界面偏好（外观模式、Dock 文字、锁定竖屏等）与保留策略保存在应用私有 `SharedPreferences`（`milinkbridge_ui`）中，App Store 名称缓存保存在 `milinkbridge_app_names` 中。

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
1. 确认 LSPosed 中模块已启用，作用域勾选「小米互联服务（com.milink.service）」；如需通话接力、拨号线路或 iPhone 短信入口，还需勾选「蓝牙（com.android.bluetooth）」「联系人/拨号（com.android.contacts）」「信息（com.android.mms）」，然后重启手机。
2. 重启互联服务或手机，确认状态卡片显示模块已激活、iPhone 通知正在同步。
3. 查看日志：`adb logcat -s MiLinkBridge`，正常会出现 `[IN-valid] ... -> forced=true`、`[IN-subscribed] ... -> forced=true`。

**Q：通知来了但没有图标 / 图标是文字徽标？**
- 开启「自动拉取图标」后，互联服务在收到应用订阅信息时会提前预下载图标；首次通知构建时会最多等待 5 秒，网络正常时首次推送即可显示真实图标。
- 若等待超时（网络较慢或 App Store 没有收录该应用），会先显示文字徽标并在后台继续拉取，下一次通知或刷新后自动替换为真实图标。
- 也可点击「手动拉取图标」按当前已添加的地区优先级依次尝试；默认只有中国大陆(CN)，其他地区需在「App Store地区优先级」中手动勾选添加。图标缓存会跨地区回退读取，不会因为调整地区顺序而消失。

**Q：应用名称显示成「APP」「Rider」「Discover」之类？**
- 这些是包名末段的兜底结果。v1.0.0 起名称会按 App Store 官方名称、内置核对表、已安装应用名依次解析，并在后台自动补全；若个别应用仍不准，可在「应用开关」页刷新一次。

**Q：每次重启互联服务或重连蓝牙都会刷出一堆旧通知？**
- 日常模式默认按 iPhone 原始通知时间过滤：超过 2 分钟的旧通知不会展示，日志会显示 `skipped(old-repush)`。
- 如需查看重推的全量通知用于调试，先连续点击首页标题栏 5 次显示「调试模式」开关，再打开。
- 想减少互联服务被系统杀后台，可在「后台保活」选择「自动保活（Root模式）」或「手动设置」（无需 Root）。

**Q：怎么在 iPhone 不在身边时预览通知样式？**
- 打开「模块设置 › 通知偏好 › 发送测试通知」，会直接在互联服务进程内模拟一条入站通知；配合「通知标题中的设备名称」可预览竖线后的文案。

**Q：为什么「小米互联服务」的开关默认是关闭的？**
- iPhone 上的小米互联服务会镜像本机通知，如果把它同步回小米手机，会在两台设备间反复横跳，因此默认关闭；确实需要时可在「应用开关」中手动开启。

**Q：拨号页左上角没有出现线路选择按钮？**
- 确认 LSPosed 中已为 MiLink Bridge 勾选「联系人/拨号（com.android.contacts）」作用域并重启手机；按钮位于拨号页左上方，显示当前默认拨号线路，点开为澎湃OS风格选择弹窗。

**Q：通话结束后没有录音文件？**
- 确认已开启「iPhone通话自动录音」、授予 Root，并在 LSPosed 中勾选「蓝牙（com.android.bluetooth）」作用域后重启手机；同时确认通话音频已切到小米手机（全程使用 iPhone 听筒时无法录制双方声音）。录音保存在「音乐/MiLinkBridge通话录音」。
- 1.1.2（构建 0040）起通话守护会自动避开 iPhone 来电/去电期间并协助把 HFP 音频请求到小米手机；如果 iPhone 端没有自动切换音频，可在 iPhone 通话界面的「音频」列表里手动选择小米手机。
- 如果通话后小米互联服务断开、消息不同步，模块会在通话结束后自动等待并尝试通过 BLE 辅助回连恢复；仍无法恢复时可导出诊断日志排查。

**Q：状态卡片显示已连接，但通知栏常驻通知显示 iPhone 未连接？**
- 1.1.2（构建 0040）起 App 首页与常驻通知使用同一套带防抖的连接检测：蓝牙 GATT 短暂重注册不会立刻被判为未连接，单次查询失败也会沿用上次稳定状态，两者不会再出现长期不一致。

**Q：iPhone 来电或去电时，小米互联服务断开后无法自动恢复、必须去 iPhone 上手动重连？**
- 1.1.2（构建 0040）起通话期间暂停连接守护，通话结束后保留 120 秒宽限期，避免在通话中误杀互联服务；检测到断开后会先通过辅助 BLE 连接唤醒 iPhone 回连，未恢复才重启互联服务。若仍偶发，请导出诊断日志。

**Q：系统「信息」里没有「来自iPhone的消息」入口？**
- 确认 LSPosed 中已勾选「信息（com.android.mms）」作用域并重启手机，并在「模块设置 › 短信」中开启「同步iPhone短信到系统短信」；也可以点击「测试iPhone短信入库」验证入口是否正常。

**Q：如何自己提供图标？**
- 在「自定义图标包」导入 ZIP，文件名用 iOS 包名（如 `com.tencent.xin.png`），导入后即时生效；点击「清除」可恢复。
- 不使用自定义图标包时，可点击「手动拉取图标」按设定的地区优先级依次尝试拉取并缓存，或开启「自动拉取图标」。

**Q：检查更新按钮提示失败？**
- 需要设备能访问 GitHub API（`api.github.com`）；网络受限时会提示对应错误，也可直接访问 Release 页面下载新版 APK。

**Q：后台保活提示 Root 授权失败？**
- 确认设备已安装 KernelSU 或 Magisk 且本应用未被拒绝授权。
- 没有 Root 也没关系：改选「手动设置（无需 Root）」，按弹窗指引在系统设置里允许两个应用后台运行。

**Q：小米通知能发到 iPhone 吗？**
- 客户端限制已放行，但小米云端会以 `90300 need subscribe Info` 拒绝白名单外的包名，该方向目前无法覆盖全部应用。

**Q：能看到抖音消息里对方的头像吗？**
- 不能。ANCS 协议的通知属性只有应用标识、标题、副标题、正文、日期与动作标签等文本字段，不含图片/头像。

**Q：能读取 iPhone 上装了哪些应用吗？**
- 不能。ANCS 不暴露应用列表，模块只能在通知到达时拿到对应 bundle id。

**Q：连接或断开时没有通知、常驻通知会消失，或通知去重没有效果？**
- v1.1.2 已修复 HyperOS Greezer 冻结应用时丢弃连接状态改变通知的问题；如仍遇到，可在「模块设置 › 反馈诊断日志」点击导出，把生成的 zip 发给作者排查。
- 日志会同时保存到「下载/MiLinkBridge/MiLinkBridge-log-日期时间.zip」，可直接通过系统分享面板发送到 GitHub、微信或邮箱；也可以在 [GitHub Issues](https://github.com/QinWuse/MiLinkBridge/issues) 新建问题并上传附件。
- 建议在问题复现后 5 分钟内导出；压缩包包含连接守护日志、通话守护与录音日志（`callrec_log.txt`）、模块相关 logcat、通知渠道与常驻服务状态、去重指纹库大小等，不含通知正文、短信正文或联系人。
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
│       │   │   ├── MainActivity.kt              Compose + Miuix 主界面（四栏 Dock / 设置 / 手表 / 历史 / 弹窗）
│       │   │   ├── IphoneSmsActivity.kt         「来自iPhone的消息」短信列表
│       │   │   ├── RootKeepAlive.java           后台保活模式、Root 守护脚本
│       │   │   ├── LinkGuard.java               iPhone / Apple Watch 连接守护与通话录音守护
│       │   │   ├── HfpRelayMain.java            iPhone HFP 通话接力守护
│       │   │   ├── BleRelayMain.java            BLE 辅助回连助手（通话或断连后唤醒 iPhone 回连）
│       │   │   ├── CallRecorderMain.java        Root 侧通话录音进程
│       │   │   ├── CallRecordReceiver.java      录音完成后的保存与广播
│       │   │   ├── SmsInboxWriter.java          iPhone 短信写入系统短信
│       │   │   ├── BootReceiver.java            开机后恢复保活
│       │   │   └── UpdateChecker.java           GitHub Release 更新检查
│       │   ├── data/
│       │   │   ├── BridgeContract.java          Provider URI、列定义、保留策略常量
│       │   │   └── BridgeProvider.java          配置 + 历史 + 自定义图标 + iPhone 短信 Provider
│       │   ├── icon/
│       │   │   ├── AppIconResolver.java         iOS → Android 映射、内置名称、徽标兜底
│       │   │   ├── AppNameStore.java            App Store 名称查询与缓存
│       │   │   ├── IconPackImporter.java        ZIP 自定义图标包导入与存储
│       │   │   └── IconStore.java               自定义图标、缓存与 App Store 查询
│       │   └── xposed/
│       │       ├── BridgeModule.java            模块入口，按作用域与进程装载 Hook
│       │       ├── BridgeConfig.java            功能开关
│       │       ├── BridgeClient.java            读取开关、写入历史的进程间客户端
│       │       ├── NotificationDedup.java       去重指纹与相似度比对
│       │       ├── ObserveHooks.java            IN/OUT 放行、应用开关、历史与通知标题 Hook
│       │       ├── IconHooks.java               图标替换 Hook
│       │       ├── TestNotifyInjector.java      测试通知注入（宿主进程内模拟入站通知）
│       │       ├── FlipMirrorHooks.java         折叠内屏互通
│       │       ├── HfpClientHooks.java          蓝牙 HFP Client 通话接力与录音开关 Hook
│       │       ├── DialerHooks.java             拨号页线路选择器
│       │       └── MessagingHooks.java          「来自iPhone的消息」入口注入
│       ├── res/                                 图标与配色资源（含深色模式配色）
│       └── resources/META-INF/xposed/           module.prop / scope.list / java_init.list
├── docs/
│   ├── ARCHITECTURE.md                         逆向分析与 Hook 设计
│   └── assets/                                 应用图标与界面截图
├── CHANGELOG.md
├── LICENSE
└── README.md
```

---

## 版权与许可

Copyright (c) 2026 **QinWuse**. All rights reserved.

本仓库采用「保留所有权利」许可：欢迎阅读与学习，官方 APK 可自由下载安装在自己的设备上；**未经作者书面许可，不得复制、修改、再分发源代码或编译产物，不得改名后冒名发布，不得用于商业用途**。详见 [LICENSE](LICENSE)。

本项目按“现状”提供，不附带任何担保；使用产生的一切后果由使用者自行承担。