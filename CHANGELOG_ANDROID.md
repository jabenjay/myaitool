# Android 更新日志 (v163)

### 修复
- **修复横向滑动屏幕调节进度弹回的问题**：手势滑动与长按倍速全部改用统一播放器接口（`currentPlaybackPosMs` / `doSeekTo` / `doSetSpeed` / `doPlay` / `doPause`），本地 `MediaPlayer` 滑屏调节进度与在线视频完全一致。
- **修复退出软件再进入后播放进度清零的问题**：在 `ON_PAUSE` / `ON_STOP` 与组件销毁时立即持久化当前播放进度；从「下载管理 -> 已下载」重新点开剧集时自动读取观看历史并续播。
