# iOS 更新日志

- 修复 `UniversalDownloaderEngine.swift` 下载队列调度函数误递归调用自身的问题，修正为调用 `launchHttpTask` 正常启动下载任务。
