# iOS 更新日志

- 全面优化全应用网络连接与下载性能：新增 `SharedStreamSessionPool` 共享流会话池（复用 TCP/TLS 会话与 HTTP/2 多路复用，单主机最大连接数提升至 `24~32`、启用 `httpShouldUsePipelining` 与 `.responsiveData` 服务等级），磁盘写入缓冲提升至 `256KB`，影视默认下载线程数提升至 `8` 线程。
- 保留此前影视右上角下载按钮、剧集文件夹长按批量删除、GitHub 加速优化及 iPad 下载引擎修复。
