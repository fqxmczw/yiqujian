# 易取件

[![Build Android APK](https://github.com/fqxmczw/yiqujian/actions/workflows/build-android.yml/badge.svg)](https://github.com/fqxmczw/yiqujian/actions/workflows/build-android.yml)
[![Latest Release](https://img.shields.io/github/v/release/fqxmczw/yiqujian?label=Release)](https://github.com/fqxmczw/yiqujian/releases/latest)

一款以**线下取件效率**为中心的纯离线原生 Android 快递取件工具，基于 **Kotlin + Jetpack Compose + [Miuix](https://github.com/compose-miuix-ui/miuix)**（HyperOS 风格组件库）重构。底栏仅保留 **「专属码」** 与 **「取件码」** 两项核心功能；零联网权限、无需登录、无广告追踪，所有数据均保存在本机。

> **安装包下载**：直接前往 [Releases](https://github.com/fqxmczw/yiqujian/releases) 下载最新 `yiqujian-v*.apk`（Android 8.0+）。

---

## 功能介绍

### 1. 专属码（高拍仪自助签收 / 地址附码）

- **自动生成高清条码**：输入微信「易递通」等平台的专属码后，本地即时编码生成标准 **Code 128B** 矢量条形码，自动规整大小写与空白字符。
- **原图截图导入与裁剪**：支持直接导入微信「易递通」专属码截图，自动识别并裁出条码区域展示，兼容仅认微信原图的设备。
- **多人多码管理**：支持添加本人、家人或朋友的多个专属码（最多 20 个），顶部快速切换，支持卡片左右滑动切换及顺序调整。
- **顶部自定义插图**：支持显示/隐藏顶部插图、从相册选择图片并自动居中裁剪或一键恢复默认。
- **全屏扫描与自动增亮**：点击条码进入全屏放大扫描模式，支持竖屏/横屏一键切换；自动拉高屏幕亮度并保持常亮，退出时恢复原亮度。
- **平台身份码入口**：点击专属码页左上角图标展开 Miuix 底部面板，提供 **淘宝、拼多多、菜鸟** 动态身份码入口，按目标包名锁定唤起对应官方 App 身份码页，支持自动回退与排序。

### 2. 取件码（多渠道汇总与自动核销）

- **多种录入方式**：
  - 手动添加（提供「快递驿站」「智能柜」「门卫处」等快捷备注）。
  - **批量粘贴识别**：一次性粘贴多条快递通知/短信，自动拆分并提取全部待取码与备注，支持勾选与逐条改备注。
  - **剪贴板快捷识别**：复制取件短信后打开应用自动提示一键导入。
  - **系统文本分享导入**：在其他应用中选中快递消息分享到「易取件」即可直接进入导入面板。
- **平台实时取件入口**：点击取件码页左上角图标展开，提供 **淘宝、拼多多、菜鸟、京东、抖音（含极速版）、快手（含极速版）、小红书、得物** 共 8 个常用平台快捷入口，支持顺序调整。
- **分组叠卡与已取记录**：同一驿站/备注的多个取件码自动归类为可展开/折叠分组卡片；支持单个标记已取、全部标为已取、展开查看已取记录及一键恢复。
- **本地离线自动抓取**：
  - **通知栏自动识别**：基于系统 `NotificationListenerService`，自动捕获微信、支付宝、主流手机系统短信以及菜鸟、淘宝、拼多多、京东、顺丰、丰巢、兔喜、快递100 等应用的到件通知。
  - **短信增量扫描**：按需授予 `READ_SMS` 权限后，支持按 `1 / 3 / 7 / 14` 天窗口增量扫描取件短信，并支持「只认此后新短信」时间截断线。
- **离线解析与智能降噪（`PickupParser`）**：
  - 自动识别常见格式取件码（如 `8-2-3065`、`A 9036`、`S3-6-1849`、纯数字开箱码/货架号等）并提取快递公司与驿站备注。
  - 自动排除登录/支付验证码、银行动账提醒、广告短信及未到站物流推送。
  - **签收自动核销与旧码防复活**：收到「已签收 / 已取件 / 已取出 / 已出库」等通知时自动核销对应待取记录；手动标为已取或删除的旧码会自动记录防复活，不会被重复扫入。

### 3. 纯离线与隐私保护

- **零联网权限**：`AndroidManifest.xml` 未声明 `android.permission.INTERNET`，应用物理上无法发起网络请求或上传任何个人数据。
- **覆盖升级兼容**：沿用包名 `com.express.pickup` 与 `PickupNotificationService` 组件路径，同签名覆盖升级后可保留通知使用权与自动导入配置。

---

## 本地开发与构建

需要 JDK 17 与 Android SDK（Gradle 会在构建时按需拉取依赖与编译 SDK）。

```bash
# 运行离线解析、条码编码与状态引擎单元测试
./gradlew :app:testDebugUnitTest

# 构建 Debug APK
./gradlew :app:assembleDebug

# 构建并输出 Release APK 及 SHA-256 校验文件
bash build-android.sh
```

Windows PowerShell：

```powershell
powershell -ExecutionPolicy Bypass -File build-android.ps1
```

---

## 项目结构

- `app/src/main/kotlin/com/express/pickup/core/`：纯 Kotlin 离线核心层
  - `Code128Encoder.kt`：ISO/IEC 15417 Code 128B 编码与校验
  - `PickupParser.kt`：离线快递短信/通知解析、去噪与签收核销识别引擎
  - `PickupStateEngine.kt`：去重、自动核销、已取历史与 35 天旧码防复活逻辑
  - `PlatformCatalog.kt`：淘宝/拼多多/菜鸟等平台身份码与待取跳转路由目录
- `app/src/main/kotlin/com/express/pickup/data/`：Android 本地数据与系统能力层
  - `AppRepository.kt`：本地持久化存储（`SharedPreferences` + 应用私有目录）
  - `BarcodeImageCropper.kt`：微信条码截图自动裁切与顶部插图居中裁剪
  - `SmsScanner.kt`：本地短信收件箱增量扫描
  - `PlatformLauncher.kt`：外部 App 路由回退链、剪贴板与系统设置跳转
- `app/src/main/kotlin/com/express/pickup/`：`MainActivity.kt`、`PickupNotificationService.kt`、`PickupMessageStore.kt`
- `app/src/main/kotlin/com/express/pickup/ui/`：基于 **Miuix** 的原生 Compose 界面、弹层、全屏扫码与状态管理
- `app/src/test/kotlin/com/express/pickup/`：JVM 单元测试套件（`Code128EncoderTest`、`PickupParserTest`、`PickupStateEngineTest`）
- `.github/workflows/build-android.yml`：GitHub Actions 自动测试、构建与发版流水线
