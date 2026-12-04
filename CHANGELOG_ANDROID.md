# Android 更新日志

- 修复安卓端播放本地已下载影片打开及拖动进度条卡在单帧转圈的问题：
  - 在 `BrowserDownloadManager.remuxTsToMp4` 中增加 H.264 IDR 关键帧（NAL type 5）扫描，自动补全 `BUFFER_FLAG_KEY_FRAME` 标记，解决部分 TS 流转封装 MP4 后缺少 `stss` 关键帧索引、打开续播或拖动进度条时被迫从头解码导致一直转圈的问题（需删除旧缓存后重新下载生效）。
  - 为 `localExoPlayer` 的自定义 `DataSource` 增加按 URI 缓存 `skipOffset`，避免播放器重建数据源拖动进度条时偏移丢失；移除可能影响无 AUD 流播放的 `FLAG_DETECT_ACCESS_UNITS` 标志。
  - 将本地缓冲卡死看门狗收紧为 3 秒尝试前跳、6 秒触发在线兜底，并在无在线线路时明确提示本地文件索引异常。
