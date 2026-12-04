# Android 更新日志

- 修复安卓端拖动进度条回弹及横屏切换半屏时进度回退的问题：
  - 为 `doSeekTo` 增加 1.2 秒异步定位保护期（`seekHoldUntilMs`），防止 `seekTo` 尚未完成前 200ms 轮询读取到旧进度将进度条拉回原位；原生 `MediaPlayer` 定位方式升级为精确 `SEEK_CLOSEST`。
  - 在 `doSeekTo`、`doPause` 及原生 `MediaPlayer` 释放前立即同步最新播放位置至 `initialSeekMs`，并将 `useNativeForUrl` 状态提升至详情页层级，彻底消除全屏/半屏切换时进度回退或重新等待缓冲的问题。
