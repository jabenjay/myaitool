# Android 更新日志

- 格式工厂视频转换新增 MKV、AVI、FLV、TS、3GP 等常用视频格式封装支持（支持原画 / 1080P / 720P / 480P 分辨率选择）
- 优化格式工厂视频转 GIF 画质并新增成品规格选项：改用精确帧采样（`OPTION_CLOSEST`）与 Median-Cut 自适应调色板 + Floyd-Steinberg 抖动算法，支持输出尺寸、画面比例、画质、帧率、截取时长、起始时间与播放倍速调节
- 修复 `IncomingShareManager`、`Base64Screen`、`FileCompressorScreen`、`FormatFactoryScreen` 与 `PushGitScreen` 中的 Kotlin 编译错误
