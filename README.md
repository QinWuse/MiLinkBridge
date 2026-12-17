# MiLink Bridge

把 iPhone 的通知映射到小米手机通知栏的 LSPosed 模块，解除小米澎湃互联官方的应用白名单限制，面向 HyperOS 4 / Android 14+。

![Android](https://img.shields.io/badge/Android-14%2B-3DDC84)
![LSPosed](https://img.shields.io/badge/LSPosed-API%20101%2B-3482FF)
![Version](https://img.shields.io/badge/version-0.9.1-blue)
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
| 应用图标同步 | 本机已安装的应用直接读取本地图标；未安装的应用按 iOS 包名查询 App Store 公开接口并缓存官方图标；首次遇到时先显示文字徽标 |
| 应用图标库 | 内置 iOS → Android 包名别名表与归一化规则，支持中/港/台/美/日/韩/新/英/德/法十个 App Store 地区，可一键手动重新拉取 |
| 按应用开关同步 | 为每个出现过的 iPhone 应用提供独立开关，关闭后该应用的新通知在展示前被拦截，历史仍会记录并标记「已拦截」 |
| 通知历史记录 | 记录每条 iPhone 通知的应用、时间、标题、正文摘要与同步/拦截状态，最多保留最近 300 条，支持清空 |
| 运行状态提示 | 蓝色状态卡片显示模块激活、iPhone 连接、Hook 装载情况，点击弹出完整状态详情与操作建议 |
| 深色模式 | 跟随系统 / 浅色 / 深色三档切换，偏好持久保存，完整适配深色配色 |
| HyperOS 风格界面 | 纯 Java 自绘、渐变卡片、圆角列表与胶囊开关，无第三方 UI 依赖 |
| 防止回环 | 小米互联服务自身展示的镜像通知不会被再次外发 |
| 重复通知去重 | 展示前做两层比对：① 与小米本机近期通知比对（同应用、标题/正文归一化 + 字符 bigram 相似度，兼容“新消息：”前缀差异）；② 对已展示过的通知按设备、应用、通知 UID、日期与正文等字段生成 SHA-256 指纹并持久化保存。命中任一层就跳过，不重复展示也不写入历史。应用首页「通用 › 通知去重」开关可随时开启或关闭该功能（默认开启） |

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
2. **图标同步**（`com.milink.service.persistent`）：Hook `NotificationController#createNotificationBuilder` 记录当前处理的 iOS bundle id，在 `#getBitmap(Context,int)` 返回前替换为真实图标。解析优先级为：本机已安装应用图标 → App Store 官方图标（按地区缓存）→ 品牌色文字徽标兜底。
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
3. **启用模块**：打开 LSPosed 管理器 → 模块 → 启用「MiLink Bridge」→ 作用域勾选 **小米互联服务（`com.milink.service`）**（模块清单已声明 `scope.list`，通常会自动勾选）。
4. **重启互联服务**：`adb shell am force-stop com.milink.service`，或重启手机。
5. **连接 iPhone**：手机通过澎湃互联连接 iPhone，确认状态卡片显示「已连接」。

---

## 使用说明

### 主界面

- **顶部状态卡片**：模块激活状态、iPhone 连接状态、Hook 装载情况、同步统计；点击弹出完整状态详情。
- **外观**：右上角切换「跟随系统 / 浅色模式 / 深色模式」，偏好持久保存。
- **应用**：列出所有出现过的 iPhone 应用，可单独开关是否同步到小米；关闭后新通知会被拦截，历史仍记录并标记「已拦截」。
- **历史**：每条 iPhone 通知的应用、时间、标题、正文摘要与同步/拦截状态，最多 300 条，可清空。
- **图标资源**：一键为所有已记录应用拉取图标，并显示 App Store 地区选择器。

### App Store 地区

中国大陆 / 中国香港 / 中国台湾 / 美国 / 日本 / 韩国 / 新加坡 / 英国 / 德国 / 法国。切换地区后即时生效，图标缓存按地区分文件保存（`cacheDir/mb_icons/<bundleId>.<地区>.img`），不会互相覆盖。

> 部分应用仅在特定地区上架，例如菜鸟、抖音、闲鱼、淘宝主要在中国大陆区可查，切换到其它地区后可能拉不到图标，属正常现象。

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
- 所有 Hook 异常都会被捕获并回退到原始逻辑，避免影响系统服务稳定性。
- 关掉某个应用的同步只影响之后新到达的通知，已在通知栏里的历史通知不会被撤回。

---

## 配置文件

模块与应用通过本地 ContentProvider 共享配置与数据，URI 前缀为 `content://com.qinwuse.milinkbridge.bridge`：

| 路径 | 说明 |
| --- | --- |
| `/config` | 功能开关与每个 iOS 应用的同步开关、App Store 地区 |
| `/history` | 通知历史记录（最多 300 条） |
| `/status` | 模块心跳、Hook 装载情况、互联服务版本、最近通知与设备 |

界面偏好（深色模式等）保存在应用私有 `SharedPreferences`（`milinkbridge_ui`）中，不写入上述 Provider。

---

## 构建

环境：JDK 17、Android SDK Platform 36、Build-Tools 36。

```bash
# 在项目根目录创建 local.properties，指向本机 Android SDK
echo 'sdk.dir=/path/to/Android/Sdk' > local.properties

./gradlew --no-daemon :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

Windows 下路径示例：`sdk.dir=F\:\\Sdk`。

---

## 常见问题

**Q：iPhone 的通知没有同步过来？**
1. 确认 LSPosed 中模块已启用，作用域勾选「小米互联服务（com.milink.service）」。
2. 重启互联服务或手机，确认状态卡片显示模块已激活、iPhone 已连接。
3. 查看日志：`adb logcat -s MiLinkBridge`，正常会出现 `[IN-valid] ... -> forced=true`、`[IN-subscribed] ... -> forced=true`。

**Q：通知来了但没有图标 / 图标是文字徽标？**
- 首次遇到新应用时先显示文字徽标，后台查询 App Store 后，下一条通知或重推后自动替换为真实图标。
- 部分应用仅在特定地区上架，在「图标资源」里切换到中国大陆区后重新拉取。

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
│   ├── build.gradle.kts                        AGP / compileSdk 36 / 版本配置
│   └── src/main/
│       ├── AndroidManifest.xml                 Provider 声明 + 界面
│       ├── java/com/qinwuse/milinkbridge/
│       │   ├── app/
│       │   │   ├── MainActivity.java            HyperOS 风格主界面
│       │   │   └── HyperSwitch.java             自绘胶囊开关
│       │   ├── data/
│       │   │   ├── BridgeContract.java          Provider URI 与列定义
│       │   │   └── BridgeProvider.java          配置 + 历史 SQLite Provider
│       │   ├── icon/
│       │   │   ├── AppIconResolver.java         iOS → Android 映射、徽标兜底
│       │   │   └── IconStore.java               App Store 图标查询与缓存
│       │   └── xposed/
│       │       ├── BridgeModule.java            模块入口，按进程装载 Hook
│       │       ├── BridgeConfig.java            功能开关
│       │       ├── BridgeClient.java            读取开关、写入历史的进程间客户端
│       │       ├── ObserveHooks.java            IN/OUT 放行、应用开关与历史 Hook
│       │       └── IconHooks.java               图标替换 Hook
│       ├── res/                                 图标、布局、配色（含深色模式）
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
