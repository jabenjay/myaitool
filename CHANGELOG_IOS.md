# iOS 更新日志

- 格式工厂音视频转码新增 MKV、AVI、FLV、TS、MOV、M4V 等常用视频格式与 GIF 动图转换，支持相册视频直选及输出分辨率选择
- 视频转 GIF 新增成品规格选项：支持输出尺寸（320px~原尺寸）、画面比例（原比例/1:1/16:9/9:16/4:3/3:4）、画面质量、帧率（8~20帧）、截取时长、起始时间与播放倍速（0.5x~2.0x）
- 修复 `SshView.swift` 编译器类型推断超时错误，并清理 `SettingsView` Swift 6 并发警告及 `BrowserView` / `FileCompressorView` / `FormatFactoryView` / `QrScannerView` 的 iOS 17 `onChange` 弃用警告
