# Changelog

所有重要变更记录在此文件。版本格式遵循 [Semantic Versioning](https://semver.org/)。

## [Unreleased]

### Changed
- 界面按钮重新布局：移除玻璃顶栏右上角的「外观 / 更新 / 刷新」三个按钮；「外观模式」与「检查更新」移到「通用」开关区最底部，合并为可点选的两行卡片；「刷新」移到「按应用控制同步」列表开头的「刷新」行
- 状态卡片已连接时的详情文案由「刚刚前更新」修正为「刚刚更新」
- 设置页与通知历史页迁移到 Jetpack Compose：使用 Miuix（`miuix-ui` / `miuix-glass` / `miuix-material` / `miuix-blur` / `miuix-squircle` 0.9.5-rc06）重写界面，包含玻璃顶栏、`glassPanel` 玻璃状态卡、`GlassSegmentedTabRow` 分段标签、Miuix Card 与 Switch，以及 Miuix `OverlayDialog` 弹窗；移除旧 `activity_main.xml`、列表项布局与自绘 `HyperSwitch`
- 构建工具链升级：Gradle 9.9.4、Android Gradle Plugin 9.5.3、Kotlin 2.5.0、Compose 编译器插件 2.5.0、compileSdk 37.2（Android 17）；APK 体积由约 237 KB 增至约 25 MB

## [0.12.0] - 2026-12-18

### Changed
- 应用包名由 `com.qinwuse.milinkbridge` 变更为 `io.github.qinwuse.milinkbridge`，以满足 LSPosed 官方模块仓库（Xposed-Modules-Repo）对 `io.github.<username>` 前缀的要求；源码目录、布局控件引用、ContentProvider authority、MIME 类型与模块入口同步更新。升级需先卸载旧版 `com.qinwuse.milinkbridge`，再安装新版并在 LSPosed 中重新启用模块、勾选作用域；旧版应用开关与通知历史不会迁移
- Release 构建改用正式签名（RSA 4096，独立 release keystore，`keystore.properties` 与密钥均不入库），替代此前的 debug 签名
- 移除 APK 内置的第三方应用图标包（`assets/icons/`），避免公开分发第三方图标；图标改由「图标资源 › 手动拉取图标」按钮按当前 App Store 地区拉取，或在自动拉取开启时按中国大陆 → 美国顺序补全，也可导入自定义图标包
- 界面调整：图标资源与自定义图标包区域上移到「通用」三个开关（通知去重、调试模式、后台保活）之前；手动拉取按钮文案改为「手动拉取图标」
- 后台保活改为三种状态可选：关闭 / Root 自动保活 / 手动设置（无需 Root）；手动方式弹出系统设置指引并可一键打开互联服务与本应用的应用信息页，不再强制要求 Root

## [0.11.0] - 2026-12-17

### Added
- 自定义图标包：在「图标资源 › 自定义图标包」导入 ZIP 图标包（图片文件名即 iOS 包名，支持 PNG/JPG/WEBP），自动裁剪圆角并保存到私有目录；优先级最高（自定义 → 缓存 → 内置 → App Store），支持一键清除；Hook 进程通过 ContentProvider 读取自定义图标
- 在线检查更新：标题栏新增「更新」按钮，请求 GitHub Releases API 对比版本号，展示更新说明并可前往下载 APK 或打开 Release 页面

### Changed
- 服务重启/蓝牙重连防刷屏改用通知原始时间戳：解析 ANCS Date，超过 2 分钟的旧通知按历史重推静默跳过（日志 `skipped(old-repush)`），不再依赖进程启动后的固定时间窗
- 去重指纹移除通知 UID（重启后会重新分配），改用设备、应用、原始时间与内容字段，重推去重更稳定
- 调试模式同时停用旧通知过滤与两层去重；界面说明同步更新

## [0.10.0] - 2026-12-17

### Added
- APK 内置图标包（`assets/icons/`，15 个常见应用），未安装应用开箱即有图标，无需每次手动拉取；Hook 进程通过 ContentProvider 读取内置图标
- 「图标资源 › 自动拉取图标」开关（默认开启）：新应用按中国大陆 → 美国 App Store 顺序自动补全图标；已有或内置图标不会重复下载
- 「通用 › 调试模式」开关（默认关闭）：开启后服务重启时重新展示 iPhone 当前全部通知并跳过去重，仅用于调试
- 「通用 › 后台保活（Root）」开关：请求 Root 权限，将互联服务加入电池优化白名单、允许后台运行、设为活跃待机桶，并由 Root 守护脚本持续降低 MiLink 进程 `oom_score_adj`；新增开机广播恢复保活

### Changed
- 修复切换 App Store 地区后已拉取图标消失的问题：显示图标时按当前地区缓存 → 任意地区缓存 → 内置图标包顺序回退读取
- 手动「拉取图标资源」会跳过已有/内置图标，不再重复下载，并在结果中显示新增/跳过/失败数量
- 互联服务重启后的 20 秒内默认静默跳过 MiLink 重推的旧通知，避免刷屏（通知去重开启且调试模式关闭时生效）

## [0.9.2] - 2026-12-17

### Changed
- 「通用 › 通知去重」卡片下方新增原理说明：说明本机文本相似度比对与重推指纹识别两层去重逻辑

## [0.9.1] - 2026-12-17

### Added
- 应用首页新增「通用 › 通知去重」开关（默认开启），可随时开启或关闭本机重复检测与镜像重推去重；配置写入 `config` JSON 的 `dedup` 字段，Hook 侧 2 秒内热生效

## [0.9.0] - 2026-12-17

### Added
- 本机重复通知去重：`OUT-post` Hook 记录小米本机近期通知（包名、标题、正文，保留 30 分钟、最多 80 条），iPhone 镜像到达 `IN-present` 时按 iOS→Android 包名映射比对，经归一化（去标点空白、去掉“新消息”等前缀）和字符 bigram 相似度判定为同一条时直接跳过，不重复展示也不写入历史
- 镜像重推去重：对通知的稳定字段（来源设备、iOS 包名、通知 UID、日期、标题、副标题、正文、类型、验证码、动作标签）生成 SHA-256 指纹，已展示过的相同通知再次到达时直接跳过；指纹持久化在互联服务进程的私有 SharedPreferences 中，服务重启、蓝牙重连后依然有效，最多保留 500 条并自动淘汰最旧记录
- 新增本地通知共享表 `local_notes`（`bridge.db` 升级到 v2，自动迁移）

## [0.8.0] - 2026-12-17

### Changed
- README 按作者项目风格重写：徽章、目录、功能特性表、工作原理图、验证环境、安装与使用、常见问题、项目结构
- 许可证改为「保留所有权利」（Copyright (c) 2026 QinWuse），与作者其他项目一致
- 移除误提交的旧源码包，`.gitignore` 增加 `*.zip`

## [0.7.0] - 2026-12-17

### Added
- 深色模式支持：右上角「外观」按钮提供「跟随系统 / 浅色模式 / 深色模式」三种选择，偏好持久保存
- 新增 `values-night` 深色配色资源，界面在深色模式下完整适配
- 运行状态提示：蓝色状态卡片整合连接状态（圆点+文案）、模块激活检测、iPhone 连接检测，点击弹出完整状态详情
- 模块心跳机制：hook 进程每 30 秒写入心跳、Hook 装载摘要与互联服务版本，UI 据此判断模块是否激活
- 泛用性增强：进程名改用模糊匹配（`persistent` / `crossdevice`），iPhone 识别改用设备类型集合 + 设备名关键词，兼容不同 HyperOS 4 机型/版本

### Fixed
- 修复深色模式下分段选中标签白底浅字看不清的问题
- 修复主题切换时 `applyOverrideConfiguration` 在 `onCreate` 前调用导致 App 崩溃的问题（改用 `createConfigurationContext`）
- 状态卡片与设备卡片重复显示的问题：合并为单一蓝色卡片

## [0.6.2] - 2026-12-17

### Fixed
- 修复 App Store 图标拉取后无圆角的问题：下载的是白底方形 JPEG，此前缓存时写入了原始字节而非圆角处理后的位图，现已改为压缩圆角位图为 PNG 再写入缓存（四角透明，圆角半径 22%）

## [0.6.1] - 2026-12-17

### Added
- 应用页新增「图标资源」卡片：手动「拉取图标资源」按钮，可一键为所有已记录应用下载图标
- App Store 地区选择器：支持中国大陆 / 中国香港 / 中国台湾 / 美国 / 日本 / 韩国 / 新加坡 / 英国 / 德国 / 法国，选择后写入配置并即时生效
- 图标缓存按地区区分（`<bundleId>.<地区>.img`），切换地区后重新拉取不会覆盖其他地区的缓存

### Fixed
- 应用缺失 `INTERNET` 权限导致手动拉取失败的问题

## [0.6.0] - 2026-12-17

### Added
- 全新 HyperOS 风格管理界面：渐变状态卡片、同步统计、分段标签、圆角卡片列表
- 自绘胶囊开关 `HyperSwitch`
- 按应用控制通知同步：关闭某个应用的开关后，该应用后续来自 iPhone 的通知会被拦截
- 通知历史记录：记录每条 iPhone 通知的应用、时间、标题、摘要与同步/拦截状态，最多保留 300 条，支持清空
- 本地 ContentProvider（`com.qinwuse.milinkbridge.bridge`）用于界面与 Hook 进程之间共享开关配置与历史数据
- 新增 `IN-present` Hook（`NotificationPresenter#handleNotification`）在展示前执行开关判定并写入历史
- 应用自适应图标（渐变 + 双通知卡片 + 双向箭头徽标）
- 界面复用图标解析逻辑，支持在应用列表中显示真实应用图标

### Changed
- 图标解析与 App Store 图标库迁移到共享包 `com.qinwuse.milinkbridge.icon`
- 应用声明启动器应用可见性 `<queries>`，界面可正常读取本机已安装应用图标

## [0.5.0] - 2026-12-17

首个公开整理版本。

### Added
- iPhone → 小米全应用通知放行：`isValidNotification` 与 `isAppSubscribed` 强制通过
- 应用图标同步：本机已安装应用直接读取本地图标；未安装应用通过 App Store 公开接口按 iOS 包名查询并缓存官方图标
- iOS → Android 包名别名表与归一化匹配（淘宝、闲鱼、抖音、QQ、有道词典、邮件、电话等）
- 品牌色文字徽标兜底，用于首次遇到新应用或图标下载失败时
- 小米 → iPhone 方向 iPhone 目标的客户端放行（`isDeviceSupported`）
- 防止小米互联服务自身通知被再次外发的回环保护
- 应用内状态与使用说明页
- 独立项目文档：README、架构分析、许可证、变更日志

### Changed
- 图标 Hook 从仅支持本地应用扩展为「本地图标 → App Store 图标 → 文字徽标」三级解析

### Known Issues
- 小米 → iPhone 方向仍受云端订阅校验限制（`90300 need subscribe Info`）
- 新应用首次通知会先显示文字徽标，需下一条通知或重推后显示真实图标

## [0.4.0-p2] - 2026-12-17

- 新增基于 iTunes lookup API 的 App Store 图标按需下载与缓存
- 扩充包名别名表并加入品牌色文字徽标兜底
- 实测沃尔玛、麦当劳、彩云天气等未安装应用图标下载成功

## [0.3.1-p2] - 2026-12-17

- 修正闲鱼（`com.taobao.fleamarket`）与有道词典（`youdaoPro`）的包名映射
- 未安装应用的图标兜底由通用占位图改为文字徽标

## [0.3.0-p2] - 2026-12-17

- 新增图标同步 Hook：`createNotificationBuilder` 线程上下文 + `getBitmap` 位图替换
- 已安装应用使用本地启动器图标

## [0.2.0-p1] - 2026-12-17

- 实现 iPhone → 小米方向强制放行（类别限制、订阅名单）
- 实测 iPhone 邮件通知在小米通知栏显示
- 修复镜像通知被再次外发导致的日志回环
- 实现小米 → iPhone 方向 iPhone 目标客户端放行

## [0.1.0-p0] - 2026-12-17

- 初始观测模块与 Hook 骨架（IN/OUT 各 3 个观测点）
- 确认 iPhone → 小米链路运行在 `com.milink.service.persistent`，小米 → iPhone 运行在 `com.milink.crossdeviceservice`
