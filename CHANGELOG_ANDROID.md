# Android 更新日志

- **修复退出软件后本地视频仍在后台播放的问题**：在 `ON_PAUSE` / `ON_STOP` 生命周期中同步置 `userPaused = true` 并暂停 `MediaPlayer` 与 `ExoPlayer`，同时在 `OnPreparedListener` 与 `OnSeekCompleteListener` 中校验前台状态，确保退到后台后不再继续播放。
