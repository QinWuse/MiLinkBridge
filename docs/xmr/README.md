# MiLink Bridge

解除小米澎湃互联的 iPhone 通知应用白名单限制，让 iPhone 上任意应用的通知都能镜像到小米手机，面向 HyperOS 4 / Android 14+。

- 模块类型：LSPosed 模块（libxposed API 101，target API 102）
- 作用域：小米互联服务 `com.milink.service`
- 当前版本：v0.12.0（versionCode 16）
- 包名：`io.github.qinwuse.milinkbridge`

## 功能

- **全应用通知镜像**：解除 ANCS 通知类别限制与 iOS 应用白名单限制
- **图标同步**：本机已安装应用直接读取本地图标；未安装应用按 iOS 包名从 App Store 公开接口查询并缓存，支持手动拉取、自动拉取与自定义 ZIP 图标包
- **通知去重**：与小米本机近期通知做文本相似度比对，并对重推通知按时间与内容指纹去重
- **通知历史与按应用开关**：记录镜像通知，可按应用单独开关
- **防刷屏**：服务重启或蓝牙重连时按 iPhone 原始通知时间过滤超过 2 分钟的旧通知；可开启调试模式查看全部重推
- **后台保活**：可选 Root 自动保活或手动设置（无需 Root），将互联服务加入电池优化白名单并降低其进程回收优先级
- **HyperOS 风格界面**：深色模式跟随系统/手动切换，状态卡片与在线检查更新

## 使用要求

1. 解锁 Bootloader，安装 KernelSU 或 Magisk。
2. 安装支持 libxposed API 101 的 LSPosed。
3. 在 LSPosed 中启用「MiLink Bridge」，作用域勾选「小米互联服务（`com.milink.service`）」。
4. 重启小米互联服务或重启手机后，通过澎湃互联连接 iPhone。

## 已知限制

- 小米 → iPhone 方向仍受小米云端订阅校验限制（`90300 need subscribe Info`），无法覆盖全部应用。
- ANCS 协议不包含图片字段，无法同步通知中的好友头像，也无法读取 iPhone 已安装应用列表。
- 仅在小米 MIX Flip 2（HyperOS 4 / Android 17，互联服务 18.2.5.0）上实测，其他 HyperOS 4 机型未验证。

## 链接

- 源码与 Release：https://github.com/QinWuse/MiLinkBridge
- 架构与逆向说明：https://github.com/QinWuse/MiLinkBridge/blob/main/docs/ARCHITECTURE.md

> 本项目仅供学习、研究与个人设备使用，请遵守当地法律法规及相关服务条款。保留所有权利。
