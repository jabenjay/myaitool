# iOS 更新日志

- 修复 iOS 编译报错问题：
  - 移除 `BrowserDownloadManager.swift` 中重复声明的 `pendingTvBoxPlayRequest` 属性；
  - 将 `DownloaderView.swift` 中视频剧集文件夹的子集行拆分为独立的 `browserVideoEpisodeRow` 辅助视图并改用 `ForEach(sorted.indices, id: \.self)`，消除 SwiftUI 类型推断歧义报错。
