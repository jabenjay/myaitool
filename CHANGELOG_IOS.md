# iOS 更新日志

- **修复联网状态下播放本地视频概率一直转圈问题**：支持直接识别 `/` 开头本地路径为文件 URL，针对本地文件及本地 TS 回环流关闭 `automaticallyWaitsToMinimizeStalling` 与远程预缓冲，并在 `seek` 完成及就绪状态时直接起播，消除转圈卡顿。
