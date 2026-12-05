# iOS 更新日志

- 修复 iOS 端下载自动换源相关的编译报错：
  - 修正 `BrowserDownloadManager.swift` 中本地文件名字段为 `localFileName` / `customSavedPath`；
  - 移除 `TvBoxView.swift` 重复传参并将网络探测会话与直连地址解析替换为对应实现。
