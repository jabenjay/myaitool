# iOS 更新日志

- 修复 `FormatFactoryView.swift` 中调用 `IosVideoContainerMuxer` 异步封装方法缺少 `await` 导致的 Swift 编译失败问题
- 格式工厂音视频转码新增 MKV、AVI、FLV、TS、MOV、M4V 等常用视频格式与 GIF 动图转换，支持相册视频直选及输出分辨率选择
- 视频转 GIF 新增成品规格选项：支持输出尺寸、画面比例、画面质量、帧率、截取时长、起始时间与播放倍速调节
