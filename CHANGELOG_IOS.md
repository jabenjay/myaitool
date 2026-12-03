# iOS 更新日志

- 修复影视播放（含本地已下载影片）部分无声音的问题：在播放器加载时显式配置 `AVAudioSession` 为 `.playback` / `.moviePlayback` 并确保非静音输出。
- 修复 HLS 音视频分离片源（`#EXT-X-MEDIA:TYPE=AUDIO`）下载时仅下载视频轨导致本地无声的问题，自动同步下载音频流并通过 `AVMutableComposition` 混流为完整 MP4；同时在 TS 转 MP4 封装后校验音频轨道完整性，防止导出过程中丢失音轨。
