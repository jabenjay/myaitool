# iOS 更新日志 (v156)

### 优化与核查
- **核查本地播放与弹幕防回退同步**：确认 iOS 使用系统 `AVPlayer` + `LocalTsHlsServer` 不存在安卓 Media3 的缓冲分配器卡死问题；同时为 `TvBoxDanmakuCanvasView` 同步加上 `!isBuffering` 与播放进度停滞超过 0.5 秒暂停弹幕插值的保护，彻底杜绝卡顿时弹幕刚冒头又退回的现象。
