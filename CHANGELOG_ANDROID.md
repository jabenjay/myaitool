# Android 更新日志

- **修复本地与全屏视频长宽比截断与刷新问题**：移除本地视频宽高比 `0.4..2.6` 截断限制，在 `AspectRatioFrameLayout` 与 `PlayerView` 更新时同步触发 `requestLayout()`，确保所有分辨率视频严格按原像素长宽比最大化完整显示、不被压缩或拉伸。
