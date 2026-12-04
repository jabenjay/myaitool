# Android 更新日志

- 彻底解决安卓端播放本地已下载视频打开转圈及拖动进度条卡死问题：
  - 在 `TvBoxPlayerSection` 中为本地视频增加系统原生 `android.media.MediaPlayer`（`TextureView`）无缝接管兜底：当 `localExoPlayer` 播放本地文件出现解码错误或持续缓冲卡顿超过 2.4 秒时，自动在原播放器画面内无缝切换为系统原生 `MediaPlayer` 从当前进度继续播放，后续拖动进度条（`SEEK_CLOSEST_SYNC`）、倍速、弹幕、适应/填充比例及全屏均保持完整一致，兼容已下载的旧缓存文件。
