# iOS 更新日志

- 修复 iPad 端（含检查更新内置下载更新包与全能下载器）显示文件总大小但速度为 0 或无法下载的问题：将 `UniversalDownloaderEngine` 与 `BrowserDownloadManager` 的探测请求及单/多线程数据流下载统一切换至后台分块流 `BackgroundChunkStream` 与高并发独立 `URLSession`（`httpMaximumConnectionsPerHost = 16`、`waitsForConnectivity = true` 并支持代理配置），彻底移出 `@MainActor` 主线程阻塞。
