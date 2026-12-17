# Changelog

所有重要变更记录在此文件。版本格式遵循 [Semantic Versioning](https://semver.org/)。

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
