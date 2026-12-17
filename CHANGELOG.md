# Changelog

所有重要变更记录在此文件。版本格式遵循 [Semantic Versioning](https://semver.org/)。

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
