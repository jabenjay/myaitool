# iOS 更新日志

- 修复 `BrowserDownloadManager.swift` 中 `withThrowingTaskGroup` 表达式复杂度过高导致 Xcode Swift 编译器类型检查超时报错的问题（拆分为独立的 `downloadOneHlsSegment` 并发分片下载方法）。
- 保留对 HLS 音视频分离片源同步下载混流、TS 转 MP4 音轨完整性校验及 `AVAudioSession` 媒体播放模式配置的修复。
