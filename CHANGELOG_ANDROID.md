# Android 更新日志

- 修复安卓端播放本地视频中途卡住转圈的问题：
  - 修复 `BrowserDownloadManager.remuxTsToMp4` 在 HLS 分片出现 PTS 时间戳归零或大跨度跳变时直接落回 `prevPts + 1L` 导致后续帧时间戳全部挤在一起、播放器缓冲卡死的问题，改为按轨道维护 `ptsOffset` 连续递增时间戳。
  - 为 `localExoPlayer` 配置本地低缓冲策略与 `FLAG_ALLOW_NON_IDR_KEYFRAMES | FLAG_DETECT_ACCESS_UNITS` 解析参数，并新增本地播放缓冲卡死看门狗（卡顿约 4 秒自动前移 1.5 秒跳过坏帧，约 8 秒仍无恢复则自动切换在线兜底）。
