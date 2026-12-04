# iOS 更新日志

- 修复 PushGit 比对仓库差异可能长时间挂起的问题：
  - 为 `PushGitEngine` 请求配置独立的 25 秒请求超时与 45 秒资源超时，避免 `URLSession.shared` 连接挂起导致卡在「正在比对仓库文件...」。
  - 为 `runInspect` 增加 `defer { isInspecting = false }` 兜底复位，并在目标仓库为空时禁用比对按钮。
