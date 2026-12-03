# Android 更新日志

- **修复 Android 编译错误**：调整 `userPaused` 声明顺序并将 `BrowserDownloadManager` 实例正确传入 `TvBoxSettingsDialog`。
- **支持跨片源及本地视频自动续播**：按标准化片名与集数记录每集观看进度；无论同一片源、切换不同片源还是本地已下载视频，再次进入同一集时都会自动从上次观看进度继续播放。
