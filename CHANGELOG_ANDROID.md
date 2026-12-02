# Android 更新日志 (v155)

### 修复
- **修复安卓本地视频播放卡在单帧截图不动的问题**：移除强制 `setConstantBitrateSeekingAlwaysEnabled(true)`（保留 `setConstantBitrateSeekingEnabled(true)`），并将 `DefaultLoadControl` 调整为 `45s ~ 90s` 与 `64MB` 内存上限，防止超长内存缓冲耗尽分配器导致画面与进度停滞。
- **修复进度停滞时弹幕刚冒头又退回消失的问题**：`TvBoxDanmakuOverlay` 联动 `!isBuffering` 并检测播放器实际进度是否推进，进度冻结时暂停弹幕插值不再来回回弹。
