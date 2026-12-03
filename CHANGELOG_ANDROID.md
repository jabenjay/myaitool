# Android 更新日志 (v160)

### 修复与重构
- **本地视频改用 Android 系统原生 `MediaPlayer` + `SurfaceView` 播放**：完全脱离 `ExoPlayer` 与网络组件，直接调用系统底层本地媒体引擎播放 `file://` 与 `content://` 文件，彻底解决本地视频转圈、拖进度条卡帧问题，同时完整保留弹幕、选集、倍速与全屏交互。
- **修复搜索影片与点击主页海报墙闪退的问题**：默认关闭高风险外部 `spider.jar` 动态字节码加载（防止第三方 jar 缺少宿主依赖或子线程异常导致进程崩溃），保留零崩溃的纯 Kotlin `XBPQ / XYQHiker / AppYsV2 / HTTP CMS` 站点支持。
