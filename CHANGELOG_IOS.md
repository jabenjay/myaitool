# iOS 更新日志

- 修复 `BrowserDownloadManager.swift` 中 `downloadSingleHlsMediaPlaylist` 参数 `updateProgress: Bool` 与同名实例方法 `updateProgress(...)` 命名冲突导致的编译报错（重命名为 `reportProgress: Bool`）。
