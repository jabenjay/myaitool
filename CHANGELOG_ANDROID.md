# Android 更新日志

- 修复影视本地播放 MP4 视频出现默认三倍速播放与无声音的问题：在加载新视频时强制重置 `playbackSpeed = 1.0f`、`longPressSeekMode = 0` 与 `volume = 1.0f`，并为长按倍速手势增加 `finally` 释放保护防止倍速状态残留，同时统一使用 Media3 ExoPlayer 播放本地 MP4/TS 视频。
- 保留全能下载器“同时最大下载数量”设置（1~8，默认 3）及并发队列调度修复。
