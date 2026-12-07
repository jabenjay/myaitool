# Jools 项目交接与开发指南（AI 协作说明）

> 本文档随最新完整源码一同打包，旨在帮助新接手的 AI 助手快速理解 **Jools** 项目的架构、开发规范、关键文件分布及当前最新进度，无需历史对话即可直接继续开发。

---

## 1. 项目概览

- **项目名称**：Jools（GitHub 仓库：`jabenjay/myaitool`）
- **定位**：双端多功能个人工具箱 App（影视聚合播放、轻量浏览器、全能下载器、PushGit 客户端、二维码工具、小说阅读器、SSH 终端、格式工厂、文件压缩、Base64 等）。
- **Android 端**：
  - 语言/框架：Kotlin + Jetpack Compose + Material 3 + Media3 (ExoPlayer)
  - 包名 / `applicationId`：`com.jaben.tools`
  - 源码目录：`app/src/main/java/com/jaben/tools/`
- **iOS 端**：
  - 语言/框架：Swift + SwiftUI + WidgetKit（Live Activity）
  - 工程目录：`ios/Jools/`、`ios/JoolsWidgets/`、`ios/Jools.xcodeproj`
- **CI/CD 自动构建**：
  - 工作流文件：`.github/workflows/build-all.yml`
  - 支持通过 GitHub Actions（或 App 内 PushGit 工具）触发构建，同时产出 Android Release APK（`app/ci-release.jks` 签名）与 iOS Unsigned IPA，并自动读取 `CHANGELOG_ANDROID.md` 与 `CHANGELOG_IOS.md` 发布 GitHub Release。

---

## 2. 必须严格遵守的协作与开发规范

1. **双端对称开发**：
   - 除非用户明确只改单端，否则所有新功能、UI 调整和 Bug 修复都必须**同步在 Android 和 iOS 双端实现**。
2. **按钮与标签尽量单行显示**：
   - 所有按钮、Tab、标签文本尽量保持单行（Android 使用 `maxLines = 1`，iOS 使用 `.lineLimit(1)`）；若文案过长可能导致换行，需先与用户沟通确认。
3. **更新日志独立且仅保留当前版本**：
   - `CHANGELOG_ANDROID.md` 与 `CHANGELOG_IOS.md` 必须分开维护。
   - 每次发布/打包新改动时，**清空旧的累积条目**，只写入当前这一次更新的变更内容。
4. **交付方式**：
   - 不要在聊天回复中输出大段源码；修改后需校验语法/括号平衡，将**完整最新源码**打包为 ZIP（排除 `.git`、`.gradle`、`build`、`app/build`、`.idea`、`ios_build`、`DerivedData`）发送给用户，并用简洁中文总结改动点。
5. **常见技术注意事项**：
   - **Android Compose 间距坑**：Material 3 的 `IconButton` 与 `Surface(onClick = ...)` 会强制注入 `48.dp` 最小点击热区导致间距过宽，紧凑图标按钮或列表行请使用 `Box` + `clip` + `clickable` 替代。
   - **Android 构建日志排查**：若 GitHub Actions 构建失败，用户会上传 `logs_*.zip` 日志包，解压查看 `Build Android APK/*.txt` 与 `Build iOS IPA/*.txt` 中的报错行即可快速定位并修复。
   - **Android 硬件解码兼容**：部分联发科设备（如 `c2.mtk.avc.decoder`）对特定 AVC 视频流报错，ExoPlayer 已配置 `DefaultRenderersFactory.setEnableDecoderFallback(true)` 及失败后自动降级软件解码器（`c2.android.*` / `OMX.google.*`）。

---

## 3. 核心模块与文件索引

| 模块 | Android 关键文件 | iOS 关键文件 |
| --- | --- | --- |
| **应用入口 / 导航** | `MainActivity.kt`、`JoolsApplication.kt` | `JoolsApp.swift`、`MainTabView.swift` |
| **主页 / 图标排序 / 天气** | `ui/screens/ToolboxHomeScreen.kt` | `Views/ToolboxHomeView.swift` |
| **影视（TVBox）** | `data/TvBoxRepository.kt`、`data/TvBoxDanmakuManager.kt`、`ui/screens/TvBoxScreen.kt`、`service/VideoPlaybackService.kt` | `Data/TvBoxRepository.swift`、`Data/TvBoxDanmakuManager.swift`、`Tools/TvBoxView.swift` |
| **轻量浏览器** | `ui/screens/BrowserScreen.kt`、`data/BookmarkManager.kt`、`data/AdBlockManager.kt` | `Tools/BrowserView.swift`、`Data/BookmarkManager.swift` |
| **全能下载器 / 下载管理** | `data/BrowserDownloadManager.kt`（全局单例 `getInstance`）、`tools/downloader/UniversalDownloaderEngine.kt`、`ui/screens/DownloaderScreen.kt` | `Data/BrowserDownloadManager.swift`（`shared`）、`Data/UniversalDownloaderEngine.swift`、`Tools/DownloaderView.swift` |
| **PushGit（GitHub 客户端）** | `tools/git/PushGitEngine.kt`、`tools/git/BuildMonitorManager.kt`、`ui/screens/PushGitScreen.kt` | `Tools/PushGitEngine.swift`、`Tools/PushGitView.swift`、`Data/JoolsBuildActivityAttributes.swift` |
| **二维码生成与扫码** | `tools/qr/QrCodeHelper.kt`、`tools/qr/QrRouter.kt`、`ui/screens/QrToolScreen.kt`、`ui/screens/QrScannerScreen.kt` | `Views/Components/NoticeConfirmSheet.swift`（`JoolsQRGenerator`）、`Tools/QrToolView.swift`、`Tools/QrScannerView.swift` |
| **小说阅读 / 书源** | `data/NovelReaderManager.kt`、`data/LegadoBookSourceManager.kt`、`ui/screens/LegadoReaderScreen.kt` | `Data/NovelReaderManager.swift`、`Data/LegadoBookSourceManager.swift`、`Tools/LegadoReaderView.swift`、`Tools/NovelReaderView.swift` |
| **SSH / 格式工厂 / 压缩 / Base64** | `tools/ssh/*`、`tools/format/*`、`tools/compress/*`、`tools/base64/*` 及对应 `ui/screens/*` | `Data/SshRepository.swift`、`Tools/SshView.swift`、`Tools/FormatFactoryView.swift`、`Tools/FileCompressorView.swift`、`Tools/Base64ToolView.swift` |
| **代理与 GitHub 加速** | `data/ProxyManager.kt`、`data/GitHubMirrorHelper.kt`、`data/GfwRuleManager.kt` | `Data/ProxyManager.swift`、`Data/GitHubMirrorHelper.swift` |
| **公告 / 弹窗 / 更新** | `data/RemoteNoticeManager.kt`、`data/AppUpdateChecker.kt`、`ui/components/UpdateBottomSheet.kt` | `Data/RemoteNoticeManager.swift`、`Data/AppUpdateChecker.swift`、`Views/Components/UpdateSheet.swift` |

---

## 4. 当前最新进度（截至最新打包源码）

以下近期重点需求均已在当前源码中完成双端实现与验证：

1. **主页天气弹窗升级**：
   - 在「今日实况卡片」与「最近 15 天预报」之间新增可左右滑动的 **「24 小时预报」横向卡片**（带显式圆角底框与描边，展示逐小时时间、天气图标、全时段降水概率百分比与温度）。
   - 修复了 1 小时内旧缓存缺少逐小时数据时未自动刷新的问题。
2. **轻量浏览器 & 全能下载器联动修复**：
   - 修复 Android `BrowserDownloadManager` 未共享单例、以及双端下载器此前仅过滤视频文件导致 APK/IPA/压缩包/文档等浏览器下载记录不可见的问题；现已完整展示在「进行中 / 已下载」中并支持打开/分享/删除。
   - 双端浏览器点击「开始下载」后，底部弹出带 **「点击查看」** 按钮的浮动提示横幅，点击直接跳转下载器查看进度。
3. **二维码工具完善**：
   - 默认码点样式统一为最标准的**经典方块**（`SQUARE`）。
   - 中心区域采用网格对齐安全挖空（避免边缘圆点/方块被切半），支持 1–9 字居中文字，内置支持双指缩放、1:1 框内自由定位与纯色（白底/黑底）填充的 Logo 裁剪器，底部支持保存、复制与分享。
4. **PushGit 功能增强**：
   - 仓库选择下拉底部新增「新建仓库」弹窗；构建历史中「取消」按钮增加二次确认弹窗。
   - 「编辑」仓库文件浏览器顶部（`+` 号左侧）新增多文件上传至当前目录按钮，并收紧了右上角操作按钮间距。
5. **影视模块（TVBox）优化**：
   - 批量下载支持选集防重复、6 轮失败自动换源与 `.m3u8` 探测修复；打开下载弹窗自动暂停播放并在关闭后恢复。
   - 聚合搜索支持边测速边按相关性/速度/延迟实时重排。
   - Android 端修复 `c2.mtk.avc.decoder` 硬解失败问题，支持自动回退软解。
