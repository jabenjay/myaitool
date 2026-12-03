# Android 更新日志

- 全面优化全应用网络连接与下载性能：启动时设置全局 `http.keepAlive=true` 与 `http.maxConnections=64`（突破系统默认 5 连接限制），下载引擎读写缓冲区提升至 `128KB`/`256KB` 并显式启用 `keep-alive` 与 `Accept-Encoding: identity`，影视默认下载线程数提升至 `8` 线程，在线播放器起播缓冲阈值缩减为 `800ms` 加快起播。
- 保留此前影视右上角下载按钮、剧集文件夹长按批量删除、GitHub 加速优化及本地 TS/MP4 播放修复。
