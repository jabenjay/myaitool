# Android Changelog

## v381
- **修复听书功能编译错误**：在 `NovelReaderOverlay.kt` 补齐 `rememberUpdatedState`、`DisposableEffect`、`Icons.Rounded.Close` 与 `Button` 导入，并将底部悬浮听书迷你播放条移入根 `Box` 作用域内。
