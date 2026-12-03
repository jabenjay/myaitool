# iOS 更新日志 (v164)

### 修复
- **修复 iOS 播放本地视频偶发一直转圈的问题**：`LocalTsHlsServer` 在发送完 `index.m3u8` 与 `video.ts` 响应后改用 `.finalMessage` + `isComplete: true` 发送标准 TCP FIN 优雅关闭连接（不再直接 `conn.cancel()` 触发 TCP RST 导致 `AVPlayer` 偶发中断卡死）。
