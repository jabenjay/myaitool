# Android 更新日志 (v386)

## 修复开启 GitHub 镜像加速后下载更新/重试闪退
- **修复前台服务竞态闪退（`ForegroundServiceDidNotStartInTimeException`）**：当下载任务启动后瞬间失败（如镜像域名 DNS 解析失败）时，原逻辑会在 `startForegroundService()` 尚未回调 `onStartCommand()` 前直接调用 `stopService()`，触发系统杀进程闪退。现增加 `pendingStartForeground` / `foregroundStarted` / `shouldStayRunning` 状态保护与 `startForeground()` 异常捕获，确保完成一次合法前台启动契约后再安全停止。
- **内置下载器支持 GitHub 镜像自动故障切换**：在 `UniversalDownloaderEngine` 中自动识别并解包 GitHub 镜像链接，当前节点失败（如 `ghfast.top` 无法解析）时自动依次切换其余镜像节点并最终回退 GitHub 直连；已保存在下载记录里的失败任务点击「重试」也能自动恢复切换节点。
- **调整镜像节点优先级**：将无法解析的 `ghfast.top` 移至末尾，优先使用 `gh-proxy.org`、`ghproxy.net`、`gh-proxy.com`、`github.akams.cn` 等节点。
