# Android 更新日志

- 修复全能下载器点击本地视频报错 `ERROR_CODE_IO_UNSPECIFIED` 的问题：
  - 为 `VideoPlaybackService` 补齐 `DefaultDataSource.Factory` 包装，支持 `file://` 与 `content://` 本地视频播放。
- 修复 M3U8 下载只有几十秒广告及文件大小异常截断的问题：
  - 下载解析 M3U8 时自动识别并过滤 `#EXT-X-DISCONTINUITY` 短时插播广告分片；
  - 增加 `remuxTsToMp4` 输出体积完整性校验（若封装后体积不足原始 TS 的 35%，自动回退保留完整 TS），防止流参数变化导致正片被截断。
- 修复部分片源 DNS 被拦截解析到 `0.0.0.0` 导致无法播放的问题：
  - 播放器 `OkHttpClient` 内置 DoH（阿里 DNS）兜底解析，当系统 DNS 返回 `0.0.0.0` 或回环地址时自动切换 DoH 获取真实节点 IP。
