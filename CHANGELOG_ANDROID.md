# Android 更新日志

- 修复 PushGit 导入源码包后点击「比对仓库差异」卡在「正在比对仓库文件...」的问题：
  - 移除按钮协程内与底部自动滚动 `LaunchedEffect` 冲突的 `animateScrollTo` 调用（此前大列表滚动时会被 Compose `MutatorMutex` 取消协程，导致 `inspectChanges` 未执行且 `isInspecting` 无法复位）。
  - 为比对与推送状态增加 `try / finally` 兜底复位，补充仓库为空时的按钮禁用校验，并将 API 读取超时收紧为 45 秒。
