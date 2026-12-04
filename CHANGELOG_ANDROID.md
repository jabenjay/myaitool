# Android 更新日志

- 修复安卓端播放本地已下载视频掉帧卡顿的问题：
  - 针对含 B 帧（解码顺序与显示顺序不一致）的 HLS 流，由于 Android `MediaMuxer` 无 `dts` 字段、强行将 B 帧时间戳钳位为 `prevPts + 1L` 会导致多帧挤在 1 微秒内造成 8–10 FPS 严重掉帧卡顿，现于 `BrowserDownloadManager.remuxTsToMp4` 中自动检测 B 帧重排并直接保留完整原始 `.ts` 流（配合 `ExoPlayer` `TsExtractor` 即可满帧流畅播放与秒拖进度条；已下载掉帧的旧文件删除后重新下载即可满帧）。
  - 将 `TvBoxPlayerSection` 的原生 `MediaPlayer` 兜底渲染视图由 `TextureView` 升级为硬件直出 `SurfaceView`，消除额外 GPU 拷贝开销。
