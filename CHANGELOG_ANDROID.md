# Android 更新日志

- 修复影视本地已下载视频部分无声音的问题：将本地视频播放统一切换至 Media3 ExoPlayer 并配置媒体音频焦点与 AudioAttributes，避免系统原生 MediaPlayer 丢弃部分音频编码或 TS 音轨。
- 修复 HLS 音视频分离片源（`#EXT-X-MEDIA:TYPE=AUDIO`）下载时仅下载视频轨导致本地无声的问题，自动同步下载音频流并与视频混流封装为完整 MP4。
