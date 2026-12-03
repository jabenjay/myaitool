# Android 更新日志

- **新增「同时最大下载数量」调度与设置（范围 1 ~ 8，默认 3）**：在影视、书城（小说）、下载工具的设置中均新增「同时最大下载数量」调节项；`BrowserDownloadManager` 与 `UniversalDownloaderEngine` 均支持按上限自动排队并发下载，超出数量的任务在前面任务完成/暂停/取消后自动补位启动。
